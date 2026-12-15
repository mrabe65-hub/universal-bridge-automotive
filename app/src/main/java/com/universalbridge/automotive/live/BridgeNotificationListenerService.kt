package com.universalbridge.automotive.live

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.universalbridge.automotive.core.model.QuickMessage
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Android [NotificationListenerService] that powers two live head-unit feeds
 * once the user grants Notification Access:
 * 1. Live Now Playing metadata & real transport controls via [MediaSessionManager].
 * 2. Live incoming messaging notifications & [android.app.RemoteInput] quick replies.
 */
class BridgeNotificationListenerService : NotificationListenerService() {
    private var mediaSessionManager: MediaSessionManager? = null
    private var activeController: MediaController? = null

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            publishActiveController(activeController)
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            publishActiveController(activeController)
        }
    }

    private val sessionsChangedListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            bindBestController(controllers.orEmpty())
        }

    override fun onListenerConnected() {
        super.onListenerConnected()
        LiveMediaCommsHub.setListenerConnected(true)
        setupMediaSessionMonitoring()
        refreshActiveMessages()
    }

    override fun onListenerDisconnected() {
        teardownMediaSessionMonitoring()
        LiveMediaCommsHub.setListenerConnected(false)
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        teardownMediaSessionMonitoring()
        LiveMediaCommsHub.setListenerConnected(false)
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refreshActiveMessages()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshActiveMessages()
    }

    private fun setupMediaSessionMonitoring() {
        val manager = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return
        mediaSessionManager = manager
        val component = ComponentName(this, BridgeNotificationListenerService::class.java)
        runCatching {
            manager.addOnActiveSessionsChangedListener(sessionsChangedListener, component)
            val current = manager.getActiveSessions(component)
            bindBestController(current)
        }
    }

    private fun teardownMediaSessionMonitoring() {
        runCatching {
            activeController?.unregisterCallback(controllerCallback)
            mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener)
        }
        activeController = null
    }

    private fun bindBestController(controllers: List<MediaController>) {
        activeController?.let { runCatching { it.unregisterCallback(controllerCallback) } }

        // Prefer a currently playing controller, otherwise the first active media session
        val best = controllers.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: controllers.firstOrNull()

        activeController = best
        if (best != null) {
            runCatching { best.registerCallback(controllerCallback) }
        }
        publishActiveController(best)
    }

    private fun publishActiveController(controller: MediaController?) {
        if (controller == null) {
            LiveMediaCommsHub.updateMedia(null, null)
            return
        }
        val meta = controller.metadata
        val playback = controller.playbackState
        if (meta == null) {
            LiveMediaCommsHub.updateMedia(null, null)
            return
        }
        val title = meta.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        if (title.isNullOrBlank()) {
            LiveMediaCommsHub.updateMedia(null, null)
            return
        }

        val artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: "Unknown Artist"
        val album = meta.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty()
        val durationMs = meta.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0L)
        val positionMs = playback?.position?.coerceAtLeast(0L) ?: 0L
        val art = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta.getBitmap(MediaMetadata.METADATA_KEY_ART)
        val appLabel = resolveAppLabel(controller.packageName)

        LiveMediaCommsHub.updateMedia(
            controller = controller,
            snapshot = LiveMediaSnapshot(
                appName = appLabel,
                title = title,
                artist = artist,
                album = album,
                durationSec = (durationMs / 1000L).toInt(),
                elapsedSec = (positionMs / 1000L).toInt(),
                isPlaying = playback?.state == PlaybackState.STATE_PLAYING,
                albumArt = art,
            ),
        )
    }

    private fun refreshActiveMessages() {
        val active = runCatching { activeNotifications?.toList().orEmpty() }.getOrDefault(emptyList())
        val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
        val zone = ZoneId.systemDefault()

        val messages = mutableListOf<QuickMessage>()
        val replyTargets = LinkedHashMap<String, LiveReplyTarget>()

        for (sbn in active.sortedByDescending { it.postTime }) {
            if (sbn.packageName == packageName) continue
            if (sbn.isOngoing) continue

            val notif = sbn.notification ?: continue
            val extras = notif.extras ?: continue

            val replyAction = notif.actions?.firstOrNull { action ->
                action.remoteInputs?.isNotEmpty() == true && action.actionIntent != null
            }
            val isMessageCategory = notif.category == Notification.CATEGORY_MESSAGE
            if (!isMessageCategory && replyAction == null) continue

            val sender = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()
                ?.takeIf { it.isNotBlank() } ?: continue
            val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_TEXT))
                ?.toString()?.trim()
                ?.takeIf { it.isNotBlank() } ?: continue

            val key = sbn.key
            val canReply = replyAction != null && replyAction.remoteInputs.isNotEmpty() && replyAction.actionIntent != null
            if (canReply) {
                replyTargets[key] = LiveReplyTarget(
                    pendingIntent = replyAction!!.actionIntent,
                    remoteInput = replyAction.remoteInputs.first(),
                )
            }

            val timeLabel = Instant.ofEpochMilli(sbn.postTime).atZone(zone).format(timeFmt)
            messages += QuickMessage(
                id = key,
                sender = sender,
                preview = text,
                timestamp = timeLabel,
                unread = true,
                appLabel = resolveAppLabel(sbn.packageName),
                notificationKey = key,
                canReply = canReply,
            )
            if (messages.size >= 4) break
        }

        LiveMediaCommsHub.updateMessages(messages, replyTargets)
    }

    private fun resolveAppLabel(pkg: String): String = runCatching {
        val info = packageManager.getApplicationInfo(pkg, 0)
        packageManager.getApplicationLabel(info).toString()
    }.getOrElse { pkg.substringAfterLast('.') }
}
