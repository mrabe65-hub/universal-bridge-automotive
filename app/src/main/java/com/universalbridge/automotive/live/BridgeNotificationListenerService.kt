package com.universalbridge.automotive.live

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.universalbridge.automotive.core.model.QuickMessage
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Android [NotificationListenerService] powering live media controls (YouTube Music,
 * Spotify, Apple Music, Audible, etc.) and live incoming message quick replies.
 *
 * Monitors ALL active [MediaController] sessions simultaneously so switching from
 * a paused app or starting YouTube Music immediately updates the Now Playing widget.
 */
class BridgeNotificationListenerService : NotificationListenerService() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var mediaSessionManager: MediaSessionManager? = null
    private val watchedControllers = mutableListOf<Pair<MediaController, MediaController.Callback>>()

    private val sessionsChangedListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            syncControllers(controllers.orEmpty())
        }

    override fun onListenerConnected() {
        super.onListenerConnected()
        LiveMediaCommsHub.attachService(this)
        setupMediaSessionMonitoring()
        refreshActiveMessages()
    }

    override fun onListenerDisconnected() {
        teardownMediaSessionMonitoring()
        LiveMediaCommsHub.attachService(null)
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        teardownMediaSessionMonitoring()
        LiveMediaCommsHub.attachService(null)
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refreshActiveMessages()
        // Media apps (including YouTube Music) post/update media notifications when playback begins
        val isMediaNotif = sbn?.notification?.extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true ||
            sbn?.packageName in PREFERRED_MUSIC_PACKAGES
        if (isMediaNotif) {
            mainHandler.post { refreshMediaSessions() }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshActiveMessages()
        mainHandler.post { refreshMediaSessions() }
    }

    fun refreshAll() {
        mainHandler.post {
            refreshMediaSessions()
            refreshActiveMessages()
        }
    }

    private fun setupMediaSessionMonitoring() {
        val manager = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return
        mediaSessionManager = manager
        val component = ComponentName(this, BridgeNotificationListenerService::class.java)
        runCatching {
            manager.addOnActiveSessionsChangedListener(sessionsChangedListener, component, mainHandler)
            syncControllers(manager.getActiveSessions(component))
        }
    }

    private fun refreshMediaSessions() {
        val manager = mediaSessionManager
            ?: (getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager)
            ?: return
        mediaSessionManager = manager
        val component = ComponentName(this, BridgeNotificationListenerService::class.java)
        runCatching {
            syncControllers(manager.getActiveSessions(component))
        }
    }

    private fun teardownMediaSessionMonitoring() {
        clearWatchedControllers()
        runCatching {
            mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener)
        }
    }

    private fun clearWatchedControllers() {
        watchedControllers.forEach { (controller, callback) ->
            runCatching { controller.unregisterCallback(callback) }
        }
        watchedControllers.clear()
    }

    private fun syncControllers(controllers: List<MediaController>) {
        clearWatchedControllers()

        for (controller in controllers) {
            val callback = object : MediaController.Callback() {
                override fun onMetadataChanged(metadata: MediaMetadata?) {
                    publishBestController()
                }

                override fun onPlaybackStateChanged(state: PlaybackState?) {
                    publishBestController()
                }

                override fun onSessionDestroyed() {
                    refreshMediaSessions()
                }
            }
            runCatching {
                controller.registerCallback(callback, mainHandler)
                watchedControllers += controller to callback
            }
        }

        publishBestController()
    }

    private fun publishBestController() {
        val candidates = watchedControllers.map { it.first }
        if (candidates.isEmpty()) {
            LiveMediaCommsHub.updateMedia(null, null)
            return
        }

        // Rank sessions: active playing/buffering > known music apps (YouTube Music, Spotify, etc.) > any session with metadata
        val best = candidates.maxByOrNull { controller ->
            val state = controller.playbackState?.state
            val isPlaying = state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
            val isPaused = state == PlaybackState.STATE_PAUSED
            val hasTitle = !extractTitle(controller.metadata).isNullOrBlank()
            val isPreferredMusicApp = controller.packageName in PREFERRED_MUSIC_PACKAGES

            var score = 0
            if (isPlaying) score += 100
            else if (isPaused) score += 40
            if (hasTitle) score += 30
            if (isPreferredMusicApp) score += 20
            score
        }

        if (best == null) {
            LiveMediaCommsHub.updateMedia(null, null)
            return
        }

        val meta = best.metadata
        val playback = best.playbackState
        val pkg = best.packageName
        val appLabel = resolveAppLabel(pkg)
        val rawTitle = extractTitle(meta)
        val stateCode = playback?.state
        val isPlaying = stateCode == PlaybackState.STATE_PLAYING || stateCode == PlaybackState.STATE_BUFFERING

        // Keep session active during brief track transitions (e.g. YouTube Music skipping tracks)
        if (rawTitle.isNullOrBlank() && !isPlaying && stateCode != PlaybackState.STATE_PAUSED) {
            LiveMediaCommsHub.updateMedia(null, null)
            return
        }

        val title = rawTitle?.takeIf { it.isNotBlank() } ?: "$appLabel (Ready)"
        val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: appLabel
        val album = meta?.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty()
        val durationMs = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L
        val positionMs = playback?.position?.coerceAtLeast(0L) ?: 0L
        val updateTime = playback?.lastPositionUpdateTime?.takeIf { it > 0L } ?: SystemClock.elapsedRealtime()
        val speed = playback?.playbackSpeed?.takeIf { it > 0f } ?: 1f
        val art = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)

        LiveMediaCommsHub.updateMedia(
            controller = best,
            snapshot = LiveMediaSnapshot(
                packageName = pkg,
                appName = appLabel,
                title = title,
                artist = artist,
                album = album,
                durationSec = (durationMs / 1000L).toInt(),
                basePositionMs = positionMs,
                positionUpdateElapsedRealtimeMs = updateTime,
                playbackSpeed = speed,
                isPlaying = isPlaying,
                albumArt = art,
            ),
        )
    }

    private fun extractTitle(meta: MediaMetadata?): String? =
        meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)

    private val retainedMessageHistory = LinkedHashMap<String, Pair<Long, QuickMessage>>()

    private fun refreshActiveMessages() {
        val active = runCatching { activeNotifications?.toList().orEmpty() }.getOrDefault(emptyList())
        val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
        val zone = ZoneId.systemDefault()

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

            val key = sbn.key
            val appLabel = resolveAppLabel(sbn.packageName)
            val canReply = replyAction != null && replyAction.remoteInputs.isNotEmpty() && replyAction.actionIntent != null
            if (canReply) {
                replyTargets[key] = LiveReplyTarget(
                    pendingIntent = replyAction!!.actionIntent,
                    remoteInput = replyAction.remoteInputs.first(),
                )
            }

            val fallbackSender = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()
                ?.takeIf { it.isNotBlank() }

            // Extract full MessagingStyle thread history when available so older texts are scrollable
            @Suppress("DEPRECATION")
            val rawThreadMessages = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
            val extractedEntries = mutableListOf<Triple<String, String, Long>>()
            if (!rawThreadMessages.isNullOrEmpty()) {
                for (parcel in rawThreadMessages) {
                    val bundle = parcel as? android.os.Bundle ?: continue
                    val msgText = bundle.getCharSequence("text")?.toString()?.trim()?.takeIf { it.isNotBlank() }
                        ?: continue
                    val msgSender = bundle.getCharSequence("sender")?.toString()?.trim()?.takeIf { it.isNotBlank() }
                        ?: (
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                                androidx.core.os.BundleCompat.getParcelable(
                                    bundle,
                                    "sender_person",
                                    android.app.Person::class.java,
                                )?.name?.toString()?.trim()?.takeIf { it.isNotBlank() }
                            } else {
                                null
                            }
                            )
                        ?: fallbackSender
                        ?: continue
                    val msgTime = bundle.getLong("time", sbn.postTime).takeIf { it > 0L } ?: sbn.postTime
                    extractedEntries += Triple(msgSender, msgText, msgTime)
                }
            }

            if (extractedEntries.isEmpty()) {
                val sender = fallbackSender ?: continue
                val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                    ?: extras.getCharSequence(Notification.EXTRA_TEXT))
                    ?.toString()?.trim()
                    ?.takeIf { it.isNotBlank() } ?: continue
                extractedEntries += Triple(sender, text, sbn.postTime)
            }

            synchronized(retainedMessageHistory) {
                extractedEntries.forEach { (sender, text, timestampMs) ->
                    val entryId = "$key|$timestampMs|${sender.hashCode()}|${text.hashCode()}"
                    val timeLabel = Instant.ofEpochMilli(timestampMs).atZone(zone).format(timeFmt)
                    retainedMessageHistory[entryId] = timestampMs to QuickMessage(
                        id = entryId,
                        sender = sender,
                        preview = text,
                        timestamp = timeLabel,
                        unread = true,
                        appLabel = appLabel,
                        notificationKey = key,
                        canReply = canReply,
                    )
                }
            }
        }

        val sortedMessages = synchronized(retainedMessageHistory) {
            // Update canReply status on older retained messages based on currently active reply targets
            val refreshed = retainedMessageHistory.entries
                .sortedByDescending { it.value.first }
                .take(MAX_RETAINED_MESSAGES)

            retainedMessageHistory.clear()
            refreshed.forEach { (id, pair) ->
                val msg = pair.second
                val stillReplyable = msg.notificationKey != null && replyTargets.containsKey(msg.notificationKey)
                retainedMessageHistory[id] = pair.first to msg.copy(canReply = stillReplyable)
            }
            retainedMessageHistory.values.map { it.second }
        }

        LiveMediaCommsHub.updateMessages(sortedMessages, replyTargets)
    }

    private fun resolveAppLabel(pkg: String): String = KNOWN_APP_LABELS[pkg] ?: runCatching {
        val info = packageManager.getApplicationInfo(pkg, 0)
        packageManager.getApplicationLabel(info).toString()
    }.getOrElse { pkg.substringAfterLast('.') }

    companion object {
        private const val MAX_RETAINED_MESSAGES = 35

        private val KNOWN_APP_LABELS = mapOf(
            "com.google.android.apps.youtube.music" to "YouTube Music",
            "com.spotify.music" to "Spotify",
            "com.apple.android.music" to "Apple Music",
            "com.amazon.mp3" to "Amazon Music",
            "com.pandora.android" to "Pandora",
            "com.aspiro.tidal" to "TIDAL",
            "com.soundcloud.android" to "SoundCloud",
            "com.audible.application" to "Audible",
            "com.google.android.youtube" to "YouTube",
        )

        private val PREFERRED_MUSIC_PACKAGES = KNOWN_APP_LABELS.keys
    }
}
