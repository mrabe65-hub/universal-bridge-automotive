package com.universalbridge.automotive.live

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Hands-free turn-by-turn voice speaker that keeps navigation voice at **100%**
 * while lowering only background music (YouTube Music, Spotify, etc.) to **20%**:
 *
 * Why in-process synthesis + [MediaPlayer] matters on Android:
 * - Calling `tts.speak()` directly plays audio from the external TTS engine's UID
 *   (`com.google.android.tts` / `com.samsung.SMT`), which Android's `PlaybackActivityMonitor`
 *   can duck alongside other external apps when our app holds `AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`.
 * - Instead, we synthesize each cue via [TextToSpeech.synthesizeToFile] into app cache and play
 *   it inside **our own app's UID** using [MediaPlayer] with
 *   [AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE] at `setVolume(1.0f, 1.0f)`.
 * - Because our app is the audio-focus winner, Android ducks ONLY external `USAGE_MEDIA` apps
 *   (music players) down to 20% via OS VolumeShaper and never lowers our navigation voice or
 *   alters the shared `STREAM_MUSIC` master volume bus.
 */
class VoiceGuidanceSpeaker(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val navAudioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private val focusRequest: AudioFocusRequest = AudioFocusRequest.Builder(
        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK,
    )
        .setAudioAttributes(navAudioAttributes)
        .setAcceptsDelayedFocusGain(false)
        .setWillPauseWhenDucked(false)
        .setOnAudioFocusChangeListener { /* Transient navigation prompt owner */ }
        .build()

    private val _isDuckingMusic = MutableStateFlow(false)
    val isDuckingMusic: StateFlow<Boolean> = _isDuckingMusic.asStateFlow()

    private val lock = Any()

    @Volatile
    private var ready = false

    private var tts: TextToSpeech? = null
    private var mediaPlayer: MediaPlayer? = null
    private var pendingMessage: String? = null
    private var activeUtteranceId: String? = null
    private var activeTempFile: File? = null
    private var activeFallbackMessage: String? = null
    private var focusHeld = false

    private val safetyRestoreRunnable = Runnable {
        releasePlaybackAndFocus(expectedUtteranceId = null)
    }

    init {
        cleanupStaleTempFiles()
        runCatching {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.apply {
                        language = Locale.getDefault()
                        setAudioAttributes(navAudioAttributes)
                        setOnUtteranceProgressListener(
                            object : UtteranceProgressListener() {
                                override fun onStart(utteranceId: String?) {
                                    // Synthesizing or fallback speaking started
                                }

                                override fun onDone(utteranceId: String?) {
                                    if (utteranceId == null) return
                                    if (utteranceId.startsWith(SYNTH_PREFIX)) {
                                        onSynthesisComplete(utteranceId)
                                    } else {
                                        releasePlaybackAndFocus(expectedUtteranceId = utteranceId)
                                    }
                                }

                                @Deprecated("Deprecated in Java")
                                override fun onError(utteranceId: String?) {
                                    handleUtteranceError(utteranceId)
                                }

                                override fun onError(utteranceId: String?, errorCode: Int) {
                                    handleUtteranceError(utteranceId)
                                }

                                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                                    if (!interrupted && utteranceId != null && !utteranceId.startsWith(SYNTH_PREFIX)) {
                                        releasePlaybackAndFocus(expectedUtteranceId = utteranceId)
                                    }
                                }
                            },
                        )
                    }
                    ready = true
                    val queued = synchronized(lock) {
                        val msg = pendingMessage
                        pendingMessage = null
                        msg
                    }
                    if (!queued.isNullOrBlank()) {
                        speak(queued)
                    }
                }
            }
        }
    }

    fun speak(message: String) {
        val cleaned = message.trim()
        if (cleaned.isBlank()) return
        if (!ready) {
            synchronized(lock) { pendingMessage = cleaned }
            return
        }

        val synthId = "$SYNTH_PREFIX${System.nanoTime()}"
        val outFile = File(appContext.cacheDir, "$synthId.wav")

        synchronized(lock) {
            // Stop any currently playing cue cleanly while keeping focus uninterrupted if already held
            releaseMediaPlayerLocked()
            cleanupTempFileLocked()
            activeUtteranceId = synthId
            activeTempFile = outFile
            activeFallbackMessage = cleaned
        }

        val synthParams = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, NAV_VOICE_VOLUME)
        }
        val synthStatus = runCatching {
            tts?.synthesizeToFile(cleaned, synthParams, outFile, synthId)
        }.getOrNull()

        if (synthStatus != TextToSpeech.SUCCESS) {
            speakDirectFallback(cleaned)
        }
    }

    fun stop() {
        synchronized(lock) {
            pendingMessage = null
            activeFallbackMessage = null
        }
        runCatching { tts?.stop() }
        releasePlaybackAndFocus(expectedUtteranceId = null)
    }

    fun shutdown() {
        ready = false
        synchronized(lock) {
            pendingMessage = null
            activeFallbackMessage = null
        }
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        releasePlaybackAndFocus(expectedUtteranceId = null)
        cleanupStaleTempFiles()
    }

    private fun onSynthesisComplete(synthId: String) {
        val fileToPlay = synchronized(lock) {
            if (activeUtteranceId != synthId) {
                return
            }
            activeTempFile
        }
        if (fileToPlay == null || !fileToPlay.exists() || fileToPlay.length() <= 44L) {
            val fallback = synchronized(lock) { activeFallbackMessage }
            if (!fallback.isNullOrBlank()) {
                speakDirectFallback(fallback)
            } else {
                releasePlaybackAndFocus(expectedUtteranceId = synthId)
            }
            return
        }

        // Duck only external music players (YouTube Music / Spotify) via transient focus
        engageMusicDuckingFocus(synthId)

        // Small lead-in lets Android smoothly ramp music down to 20% before the first syllable plays
        mainHandler.postDelayed({
            playSynthesizedFileAtFullVolume(synthId, fileToPlay)
        }, DUCK_LEAD_IN_MS)
    }

    private fun playSynthesizedFileAtFullVolume(utteranceId: String, wavFile: File) {
        synchronized(lock) {
            if (activeUtteranceId != utteranceId) {
                runCatching { wavFile.delete() }
                return
            }
            releaseMediaPlayerLocked()
            val player = MediaPlayer()
            val started = runCatching {
                player.setAudioAttributes(navAudioAttributes)
                player.setDataSource(wavFile.absolutePath)
                player.setVolume(NAV_VOICE_VOLUME, NAV_VOICE_VOLUME)
                player.setOnCompletionListener {
                    releasePlaybackAndFocus(expectedUtteranceId = utteranceId)
                }
                player.setOnErrorListener { _, _, _ ->
                    releasePlaybackAndFocus(expectedUtteranceId = utteranceId)
                    true
                }
                player.prepare()
                player.start()
                mediaPlayer = player
                true
            }.getOrDefault(false)

            if (!started) {
                runCatching { player.release() }
                val fallback = activeFallbackMessage
                if (!fallback.isNullOrBlank()) {
                    mainHandler.post { speakDirectFallback(fallback) }
                } else {
                    releasePlaybackAndFocus(expectedUtteranceId = utteranceId)
                }
            }
        }
    }

    private fun handleUtteranceError(utteranceId: String?) {
        if (utteranceId != null && utteranceId.startsWith(SYNTH_PREFIX)) {
            val fallback = synchronized(lock) {
                if (activeUtteranceId == utteranceId) activeFallbackMessage else null
            }
            if (!fallback.isNullOrBlank()) {
                speakDirectFallback(fallback)
                return
            }
        }
        releasePlaybackAndFocus(expectedUtteranceId = utteranceId)
    }

    /**
     * Fallback if the OEM TTS engine refuses `synthesizeToFile`: plays directly at 100%
     * without ever altering the shared `STREAM_MUSIC` master volume bus.
     */
    private fun speakDirectFallback(message: String) {
        val directId = "$DIRECT_PREFIX${System.nanoTime()}"
        synchronized(lock) {
            releaseMediaPlayerLocked()
            cleanupTempFileLocked()
            activeUtteranceId = directId
            activeFallbackMessage = null
        }
        engageMusicDuckingFocus(directId)

        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, NAV_VOICE_VOLUME)
        }
        val queued = runCatching {
            tts?.speak(message, TextToSpeech.QUEUE_FLUSH, params, directId)
        }.getOrNull()

        if (queued != TextToSpeech.SUCCESS) {
            releasePlaybackAndFocus(expectedUtteranceId = directId)
        }
    }

    private fun engageMusicDuckingFocus(utteranceId: String) {
        synchronized(lock) {
            activeUtteranceId = utteranceId
            val am = audioManager
            if (am != null && !focusHeld) {
                val result = runCatching { am.requestAudioFocus(focusRequest) }
                    .getOrDefault(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
                focusHeld = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }
            _isDuckingMusic.value = true
        }

        mainHandler.removeCallbacks(safetyRestoreRunnable)
        mainHandler.postDelayed(safetyRestoreRunnable, SAFETY_RESTORE_TIMEOUT_MS)
    }

    private fun releasePlaybackAndFocus(expectedUtteranceId: String?) {
        var shouldClearTimeout = false
        synchronized(lock) {
            if (expectedUtteranceId != null && activeUtteranceId != null && expectedUtteranceId != activeUtteranceId) {
                return
            }

            activeUtteranceId = null
            activeFallbackMessage = null
            shouldClearTimeout = true

            releaseMediaPlayerLocked()
            cleanupTempFileLocked()

            val am = audioManager
            if (am != null && focusHeld) {
                runCatching { am.abandonAudioFocusRequest(focusRequest) }
                focusHeld = false
            }

            _isDuckingMusic.value = false
        }

        if (shouldClearTimeout) {
            mainHandler.removeCallbacks(safetyRestoreRunnable)
        }
    }

    private fun releaseMediaPlayerLocked() {
        mediaPlayer?.let { player ->
            runCatching {
                if (player.isPlaying) player.stop()
            }
            runCatching { player.release() }
        }
        mediaPlayer = null
    }

    private fun cleanupTempFileLocked() {
        activeTempFile?.let { file ->
            runCatching { if (file.exists()) file.delete() }
        }
        activeTempFile = null
    }

    private fun cleanupStaleTempFiles() {
        runCatching {
            appContext.cacheDir
                ?.listFiles { file -> file.name.startsWith(SYNTH_PREFIX) && file.name.endsWith(".wav") }
                ?.forEach { stale -> runCatching { stale.delete() } }
        }
    }

    companion object {
        const val NAV_VOICE_VOLUME = 1.0f
        const val DUCK_VOLUME_RATIO = 0.20f
        private const val SYNTH_PREFIX = "nav_synth_"
        private const val DIRECT_PREFIX = "nav_direct_"
        private const val DUCK_LEAD_IN_MS = 120L
        private const val SAFETY_RESTORE_TIMEOUT_MS = 15_000L

        /**
         * Reference 20% music ducking ratio calculator used for verification and telemetry.
         */
        fun computeDuckedVolume(currentVolume: Int, targetFraction: Float = DUCK_VOLUME_RATIO): Int {
            if (currentVolume <= 0) return 0
            val fraction = targetFraction.coerceIn(0f, 1f)
            return (currentVolume * fraction).roundToInt().coerceIn(1, currentVolume)
        }
    }
}
