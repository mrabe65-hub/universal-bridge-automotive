package com.universalbridge.automotive.live

import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.Bundle
import android.provider.Settings
import com.universalbridge.automotive.core.model.QuickMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

data class LiveMediaSnapshot(
    val appName: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationSec: Int,
    val elapsedSec: Int,
    val isPlaying: Boolean,
    val albumArt: Bitmap? = null,
)

data class LiveReplyTarget(
    val pendingIntent: PendingIntent,
    val remoteInput: RemoteInput,
)

/**
 * In-process reactive hub connecting [BridgeNotificationListenerService] to
 * [com.universalbridge.automotive.viewmodel.HeadUnitViewModel] for real
 * MediaSession playback control and notification-based message quick replies.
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

    private val replyTargets = LinkedHashMap<String, LiveReplyTarget>()

    fun isNotificationAccessEnabled(context: Context): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners",
        ) ?: return false
        val flat = ComponentName(context, BridgeNotificationListenerService::class.java).flattenToString()
        val shortFlat = ComponentName(context, BridgeNotificationListenerService::class.java).flattenToShortString()
        return enabled.split(":").any { it.equals(flat, ignoreCase = true) || it.equals(shortFlat, ignoreCase = true) }
    }

    fun setListenerConnected(connected: Boolean) {
        _listenerConnected.value = connected
        if (!connected) {
            activeControllerRef = null
            _liveMedia.value = null
            synchronized(replyTargets) { replyTargets.clear() }
            _liveMessages.value = emptyList()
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

    fun togglePlayPause(): Boolean {
        val ctrl = activeControllerRef?.get() ?: return false
        val state = ctrl.playbackState?.state
        return runCatching {
            if (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING) {
                ctrl.transportControls.pause()
            } else {
                ctrl.transportControls.play()
            }
            true
        }.getOrDefault(false)
    }

    fun skipNext(): Boolean {
        val ctrl = activeControllerRef?.get() ?: return false
        return runCatching {
            ctrl.transportControls.skipToNext()
            true
        }.getOrDefault(false)
    }

    fun skipPrevious(): Boolean {
        val ctrl = activeControllerRef?.get() ?: return false
        return runCatching {
            ctrl.transportControls.skipToPrevious()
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
