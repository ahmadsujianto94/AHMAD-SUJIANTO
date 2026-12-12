package com.example.music

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

class BeriChatMediaListenerService : NotificationListenerService() {

    private var sessionManager: MediaSessionManager? = null
    private val activeCallbacks = mutableMapOf<String, Pair<MediaController, MediaController.Callback>>()

    private val sessionsChangedListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            syncControllers(controllers.orEmpty())
        }

    override fun onListenerConnected() {
        super.onListenerConnected()
        try {
            val component = ComponentName(this, BeriChatMediaListenerService::class.java)
            sessionManager = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
            sessionManager?.addOnActiveSessionsChangedListener(sessionsChangedListener, component)
            val initial = sessionManager?.getActiveSessions(component).orEmpty()
            syncControllers(initial)
        } catch (e: SecurityException) {
            Log.w("BeriChatMedia", "Notification access missing", e)
        } catch (e: Exception) {
            Log.w("BeriChatMedia", "Failed to attach media sessions", e)
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        refreshActiveSessions()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        refreshActiveSessions()
    }

    override fun onListenerDisconnected() {
        clearCallbacks()
        try {
            sessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener)
        } catch (_: Exception) {
        }
        super.onListenerDisconnected()
    }

    private fun refreshActiveSessions() {
        try {
            val component = ComponentName(this, BeriChatMediaListenerService::class.java)
            val controllers = sessionManager?.getActiveSessions(component).orEmpty()
            syncControllers(controllers)
        } catch (_: Exception) {
        }
    }

    private fun syncControllers(controllers: List<MediaController>) {
        clearCallbacks()
        for (controller in controllers) {
            val pkg = controller.packageName ?: continue
            val callback = object : MediaController.Callback() {
                override fun onMetadataChanged(metadata: MediaMetadata?) {
                    evaluateController(controller)
                }

                override fun onPlaybackStateChanged(state: PlaybackState?) {
                    evaluateController(controller)
                }
            }
            controller.registerCallback(callback)
            activeCallbacks[pkg] = controller to callback
        }

        val playingController = controllers.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        }
        if (playingController != null) {
            evaluateController(playingController)
        } else if (controllers.isEmpty()) {
            val current = MusicMonitorBus.state.value
            if (current.fromExternalPlayer && current.isPlaying) {
                MusicMonitorBus.clear()
                MusicNotificationHelper.cancelUserListeningNotification(applicationContext)
            }
        }
    }

    private fun evaluateController(controller: MediaController) {
        val state = controller.playbackState?.state
        val metadata = controller.metadata
        val isPlaying = state == PlaybackState.STATE_PLAYING
        val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: ""
        val artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: ""

        if (isPlaying && title.isNotBlank()) {
            val appName = resolveFriendlyAppName(controller.packageName)
            MusicMonitorBus.update(
                DeviceMusicState(
                    isPlaying = true,
                    title = title,
                    artist = artist.ifBlank { "Artis Tidak Diketahui" },
                    appName = appName,
                    fromExternalPlayer = true,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
            MusicNotificationHelper.showUserListeningNotification(
                context = applicationContext,
                title = title,
                artist = artist,
                appName = appName
            )
        } else if (!isPlaying) {
            val current = MusicMonitorBus.state.value
            if (current.fromExternalPlayer && current.isPlaying) {
                MusicMonitorBus.clear()
                MusicNotificationHelper.cancelUserListeningNotification(applicationContext)
            }
        }
    }

    private fun clearCallbacks() {
        activeCallbacks.values.forEach { (controller, callback) ->
            try {
                controller.unregisterCallback(callback)
            } catch (_: Exception) {
            }
        }
        activeCallbacks.clear()
    }

    private fun resolveFriendlyAppName(pkg: String?): String {
        if (pkg.isNullOrBlank()) return "Pemutar Musik"
        return when {
            pkg.contains("spotify") -> "Spotify"
            pkg.contains("youtube.music") -> "YouTube Music"
            pkg.contains("apple.android.music") -> "Apple Music"
            pkg.contains("joox") -> "JOOX"
            pkg.contains("resso") -> "Resso"
            pkg.contains("soundcloud") -> "SoundCloud"
            pkg.contains("berichat") -> "BeriChat Player"
            else -> try {
                val pm = packageManager
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            } catch (_: Exception) {
                "Pemutar Musik"
            }
        }
    }

    companion object {
        fun isNotificationAccessEnabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val componentName = ComponentName(context, BeriChatMediaListenerService::class.java).flattenToString()
            return flat.split(":").any { it.equals(componentName, ignoreCase = true) }
        }

        fun openNotificationAccessSettings(context: Context) {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
