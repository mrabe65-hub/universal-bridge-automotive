package com.universalbridge.automotive.live

import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.view.KeyEvent
import com.universalbridge.automotive.core.model.QuickMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

data class LiveMediaSnapshot(
    val packageName: String,
    val appName: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationSec: Int,
    val basePositionMs: Long,
    val positionUpdateElapsedRealtimeMs: Long,
    val playbackSpeed: Float,
    val isPlaying: Boolean,
    val albumArt: Bitmap? = null,
) {
    fun currentElapsedSec(nowElapsedRealtimeMs: Long = SystemClock.elapsedRealtime()): Int {
        val elapsedMs = if (isPlaying && positionUpdateElapsedRealtimeMs > 0L) {
            val deltaMs = (nowElapsedRealtimeMs - positionUpdateElapsedRealtimeMs).coerceAtLeast(0L)
            basePositionMs + (deltaMs * playbackSpeed.coerceAtLeast(0f)).toLong()
        } else {
            basePositionMs
        }
        val sec = (elapsedMs / 1000L).toInt().coerceAtLeast(0)
        return if (durationSec > 0) sec.coerceAtMost(durationSec) else sec
    }
}

data class LiveReplyTarget(
    val pendingIntent: PendingIntent,
    val remoteInput: RemoteInput,
)

/**
 * In-process reactive hub connecting [BridgeNotificationListenerService] to
 * [com.universalbridge.automotive.viewmodel.HeadUnitViewModel] for reliable
 * YouTube Music / Spotify / Apple Music playback control and message quick replies.
 */
object LiveMediaCommsHub {
    private val _liveMedia = MutableStateFlow<LiveMediaSnapshot?>(null)
    val liveMedia: StateFlow<LiveMediaSnapshot?> = _liveMedia.asStateFlow()

    private val _liveMessages = MutableStateFlow<List<QuickMessage>>(emptyList())
    val liveMessages: StateFlow<List<QuickMessage>> = _liveMessages.asStateFlow()

    private val _listenerConnected = MutableStateFlow(false)
    val listenerConnected: StateFlow<Boolean> = _listenerConnected.asStateFlow()

    @Volatile
    private var activeControllerRef: WeakReference<MediaController>? = null

    @Volatile
    private var serviceRef: WeakReference<BridgeNotificationListenerService>? = null

    private val replyTargets = LinkedHashMap<String, LiveReplyTarget>()

    fun isNotificationAccessEnabled(context: Context): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners",
        ) ?: return false
        val flat = ComponentName(context, BridgeNotificationListenerService::class.java).flattenToString()
        val shortFlat = ComponentName(context, BridgeNotificationListenerService::class.java).flattenToShortString()
        return enabled.split(":").any {
            it.equals(flat, ignoreCase = true) || it.equals(shortFlat, ignoreCase = true)
        }
    }

    fun attachService(service: BridgeNotificationListenerService?) {
        serviceRef = service?.let { WeakReference(it) }
        _listenerConnected.value = service != null
        if (service == null) {
            activeControllerRef = null
            _liveMedia.value = null
            synchronized(replyTargets) { replyTargets.clear() }
            _liveMessages.value = emptyList()
        }
    }

    fun requestRefresh(context: Context? = null) {
        val svc = serviceRef?.get()
        if (svc != null) {
            svc.refreshAll()
        } else if (context != null && isNotificationAccessEnabled(context)) {
            runCatching {
                NotificationListenerService.requestRebind(
                    ComponentName(context, BridgeNotificationListenerService::class.java),
                )
            }
        }
    }

    fun updateMedia(controller: MediaController?, snapshot: LiveMediaSnapshot?) {
        activeControllerRef = controller?.let { WeakReference(it) }
        _liveMedia.value = snapshot
    }

    fun updateMessages(messages: List<QuickMessage>, targets: Map<String, LiveReplyTarget>) {
        synchronized(replyTargets) {
            replyTargets.clear()
            replyTargets.putAll(targets)
        }
        _liveMessages.value = messages
    }

    fun isSystemMusicActive(context: Context): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return runCatching { am.isMusicActive }.getOrDefault(false)
    }

    /**
     * Controls Play/Pause for YouTube Music and other Android media apps:
     * 1. Uses the bound [MediaController] (`transportControls` + `dispatchMediaButtonEvent` backup).
     * 2. Falls back to system-wide [AudioManager.dispatchMediaKeyEvent] so YouTube Music
     *    responds immediately even before Notification Access is granted or while backgrounded.
     */
    fun togglePlayPause(context: Context): Boolean {
        val ctrl = activeControllerRef?.get()
        if (ctrl != null) {
            val state = ctrl.playbackState?.state
            val currentlyPlaying =
                state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
            val handled = runCatching {
                if (currentlyPlaying) {
                    ctrl.transportControls.pause()
                } else {
                    ctrl.transportControls.play()
                }
                true
            }.getOrDefault(false)

            if (handled) {
                // Optimistically reflect state immediately for snappy UI feedback
                _liveMedia.value?.let { snap ->
                    val now = SystemClock.elapsedRealtime()
                    val currentPosMs = snap.currentElapsedSec(now) * 1000L
                    _liveMedia.value = snap.copy(
                        isPlaying = !currentlyPlaying,
                        basePositionMs = currentPosMs,
                        positionUpdateElapsedRealtimeMs = now,
                    )
                }
                return true
            }

            // Secondary controller dispatch via media button event
            if (dispatchControllerKey(ctrl, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)) {
                return true
            }
        }

        // System-wide AudioManager media key fallback (works for YouTube Music even without Notification Access!)
        return dispatchAudioManagerMediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
    }

    fun skipNext(context: Context): Boolean {
        val ctrl = activeControllerRef?.get()
        if (ctrl != null) {
            val handled = runCatching {
                ctrl.transportControls.skipToNext()
                true
            }.getOrDefault(false)
            if (handled) return true
            if (dispatchControllerKey(ctrl, KeyEvent.KEYCODE_MEDIA_NEXT)) return true
        }
        return dispatchAudioManagerMediaKey(context, KeyEvent.KEYCODE_MEDIA_NEXT)
    }

    fun skipPrevious(context: Context): Boolean {
        val ctrl = activeControllerRef?.get()
        if (ctrl != null) {
            val handled = runCatching {
                ctrl.transportControls.skipToPrevious()
                true
            }.getOrDefault(false)
            if (handled) return true
            if (dispatchControllerKey(ctrl, KeyEvent.KEYCODE_MEDIA_PREVIOUS)) return true
        }
        return dispatchAudioManagerMediaKey(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
    }

    private fun dispatchControllerKey(controller: MediaController, keyCode: Int): Boolean =
        runCatching {
            val now = SystemClock.uptimeMillis()
            val down = KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0)
            val up = KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0)
            controller.dispatchMediaButtonEvent(down)
            controller.dispatchMediaButtonEvent(up)
            true
        }.getOrDefault(false)

    private fun dispatchAudioManagerMediaKey(context: Context, keyCode: Int): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return runCatching {
            val now = SystemClock.uptimeMillis()
            am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
            am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
            true
        }.getOrDefault(false)
    }

    fun sendQuickReply(context: Context, notificationKey: String, replyText: String): Boolean {
        val target = synchronized(replyTargets) { replyTargets[notificationKey] } ?: return false
        return runCatching {
            val fillIn = Intent()
            val results = Bundle().apply {
                putCharSequence(target.remoteInput.resultKey, replyText)
            }
            RemoteInput.addResultsToIntent(arrayOf(target.remoteInput), fillIn, results)
            target.pendingIntent.send(context, 0, fillIn)
            true
        }.getOrDefault(false)
    }
}
