package fr.librexperia.launcher.notifications

import android.content.ComponentName
import android.media.session.MediaSessionManager
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** Lit les notifications pour le centre de notifications, les pastilles et le lecteur. */
class LibreNotificationListener : NotificationListenerService() {
    private val handler = Handler(Looper.getMainLooper())
    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener {
        NotificationRepository.refreshMedia(this)
    }

    override fun onListenerConnected() {
        NotificationRepository.service = this
        NotificationRepository.setConnected(true)
        publish()
        runCatching {
            getSystemService(MediaSessionManager::class.java)
                .addOnActiveSessionsChangedListener(sessionsListener, ComponentName(this, LibreNotificationListener::class.java), handler)
        }
        NotificationRepository.refreshMedia(this)
    }

    override fun onListenerDisconnected() {
        NotificationRepository.service = null
        NotificationRepository.setConnected(false)
        runCatching { getSystemService(MediaSessionManager::class.java).removeOnActiveSessionsChangedListener(sessionsListener) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        publish()
        NotificationRepository.refreshMedia(this)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) = publish()

    private fun publish() {
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        NotificationRepository.publish(this, active)
    }
}
