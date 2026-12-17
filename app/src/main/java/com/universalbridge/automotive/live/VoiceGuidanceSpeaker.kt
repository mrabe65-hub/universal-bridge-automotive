package com.universalbridge.automotive.live

import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Hands-free [TextToSpeech] speaker for turn-by-turn navigation cues with
 * automatic music ducking to 20% while a direction is actively being spoken:
 *
 * - Routes TTS with [AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE] +
 *   [AudioAttributes.CONTENT_TYPE_SPEECH] at full speech clarity (`KEY_PARAM_VOLUME = 1.0f`).
 * - Requests [AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK], which triggers Android's
 *   framework-enforced 20% (`0.20f`) VolumeShaper ducking on YouTube Music, Spotify,
 *   and other `USAGE_MEDIA` players while keeping navigation voice at 100%.
 * - On Android Automotive OS (where `STREAM_MUSIC` is isolated from navigation audio),
 *   also scales `STREAM_MUSIC` directly to 20% and restores the exact prior volume
 *   as soon as the utterance completes, errors, stops, or times out.
 */
class VoiceGuidanceSpeaker(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val isAutomotiveDevice = runCatching {
        appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE)
    }.getOrDefault(false)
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
        .setOnAudioFocusChangeListener { /* Transient navigation cue focus owner */ }
        .build()

    private val _isDuckingMusic = MutableStateFlow(false)
    val isDuckingMusic: StateFlow<Boolean> = _isDuckingMusic.asStateFlow()

    private val lock = Any()

    @Volatile
    private var ready = false

    private var tts: TextToSpeech? = null
    private var pendingMessage: String? = null
    private var activeUtteranceId: String? = null
    private var focusHeld = false
    private var savedMusicStreamVolume: Int? = null

    private val safetyRestoreRunnable = Runnable {
        releaseDuckingAndFocus(expectedUtteranceId = null)
    }

    init {
        runCatching {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.apply {
                        language = Locale.getDefault()
                        setAudioAttributes(navAudioAttributes)
                        setOnUtteranceProgressListener(
                            object : UtteranceProgressListener() {
                                override fun onStart(utteranceId: String?) {
                                    // Focus & ducking are already engaged prior to playback
                                }

                                override fun onDone(utteranceId: String?) {
                                    releaseDuckingAndFocus(expectedUtteranceId = utteranceId)
                                }

                                @Deprecated("Deprecated in Java")
                                override fun onError(utteranceId: String?) {
                                    releaseDuckingAndFocus(expectedUtteranceId = utteranceId)
                                }

                                override fun onError(utteranceId: String?, errorCode: Int) {
                                    releaseDuckingAndFocus(expectedUtteranceId = utteranceId)
                                }

                                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                                    // Only release if this utterance wasn't immediately superseded
                                    if (!interrupted) {
                                        releaseDuckingAndFocus(expectedUtteranceId = utteranceId)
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

        val utteranceId = "nav-${System.nanoTime()}"
        engageDuckingAndFocus(utteranceId)

        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
        }
        val queuedResult = runCatching {
            tts?.speak(cleaned, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        }.getOrNull()

        if (queuedResult != TextToSpeech.SUCCESS) {
            releaseDuckingAndFocus(expectedUtteranceId = utteranceId)
        }
    }

    fun stop() {
        synchronized(lock) { pendingMessage = null }
        runCatching { tts?.stop() }
        releaseDuckingAndFocus(expectedUtteranceId = null)
    }

    fun shutdown() {
        ready = false
        synchronized(lock) { pendingMessage = null }
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        releaseDuckingAndFocus(expectedUtteranceId = null)
    }

    private fun engageDuckingAndFocus(utteranceId: String) {
        synchronized(lock) {
            activeUtteranceId = utteranceId

            val am = audioManager
            if (am != null) {
                if (!focusHeld) {
                    val result = runCatching { am.requestAudioFocus(focusRequest) }.getOrDefault(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
                    focusHeld = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                }

                // On AAOS where navigation audio uses a dedicated bus separate from STREAM_MUSIC,
                // explicitly scale STREAM_MUSIC down to 20% and restore when speech finishes.
                if (isAutomotiveDevice && savedMusicStreamVolume == null) {
                    runCatching {
                        val currentVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                        if (currentVol > 0) {
                            val duckedVol = computeDuckedVolume(currentVol, DUCK_VOLUME_RATIO)
                            savedMusicStreamVolume = currentVol
                            if (duckedVol < currentVol) {
                                am.setStreamVolume(AudioManager.STREAM_MUSIC, duckedVol, 0)
                            }
                        }
                    }
                }
            }

            _isDuckingMusic.value = true
        }

        mainHandler.removeCallbacks(safetyRestoreRunnable)
        mainHandler.postDelayed(safetyRestoreRunnable, SAFETY_RESTORE_TIMEOUT_MS)
    }

    private fun releaseDuckingAndFocus(expectedUtteranceId: String?) {
        var shouldClearTimeout = false
        synchronized(lock) {
            if (expectedUtteranceId != null && activeUtteranceId != null && expectedUtteranceId != activeUtteranceId) {
                // A newer navigation prompt superseded this utterance; keep ducking active
                return
            }

            activeUtteranceId = null
            shouldClearTimeout = true

            val am = audioManager
            if (am != null) {
                savedMusicStreamVolume?.let { previousVol ->
                    runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, previousVol, 0) }
                }
                savedMusicStreamVolume = null

                if (focusHeld) {
                    runCatching { am.abandonAudioFocusRequest(focusRequest) }
                    focusHeld = false
                }
            }

            _isDuckingMusic.value = false
        }

        if (shouldClearTimeout) {
            mainHandler.removeCallbacks(safetyRestoreRunnable)
        }
    }

    companion object {
        const val DUCK_VOLUME_RATIO = 0.20f
        private const val SAFETY_RESTORE_TIMEOUT_MS = 15_000L

        /**
         * Calculates the 20% ducked music volume index for a given stream volume.
         * Keeps audible playback at least at index 1 when previously unmuted, and 0 when muted.
         */
        fun computeDuckedVolume(currentVolume: Int, targetFraction: Float = DUCK_VOLUME_RATIO): Int {
            if (currentVolume <= 0) return 0
            val fraction = targetFraction.coerceIn(0f, 1f)
            return (currentVolume * fraction).roundToInt().coerceIn(1, currentVolume)
        }
    }
}
