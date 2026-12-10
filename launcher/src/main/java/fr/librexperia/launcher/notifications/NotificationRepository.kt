package fr.librexperia.launcher.notifications

import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.provider.Settings
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Notification simplifiée pour le centre de notifications et l'écran de verrouillage. */
data class LibreNotification(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val time: Long,
    val clearable: Boolean,
    val contentIntent: PendingIntent?,
    val smallIcon: Icon?,
    val replyAction: Notification.Action?,
    val isSensitive: Boolean,
    val isSecret: Boolean = false,
)

data class MediaInfo(
    val packageName: String,
    val title: String,
    val artist: String,
    val playing: Boolean,
    val controller: MediaController,
)

/**
 * Notifications actives et média en cours, alimentés par [LibreNotificationListener]
 * quand l'utilisateur a donné l'accès aux notifications.
 */
object NotificationRepository {
    private val CALL_PACKAGES = setOf("com.android.server.telecom", "com.android.phone", "fr.librexperia.phone", "com.sonymobile.android.dialer", "com.google.android.dialer")

    private val _notifications = MutableStateFlow<List<LibreNotification>>(emptyList())
    val notifications: StateFlow<List<LibreNotification>> = _notifications

    /** Nombre de notifications par paquet (pastilles des icônes). */
    private val _badges = MutableStateFlow<Map<String, Int>>(emptyMap())
    val badges: StateFlow<Map<String, Int>> = _badges

    private val _media = MutableStateFlow<MediaInfo?>(null)
    val media: StateFlow<MediaInfo?> = _media

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected

    internal var service: LibreNotificationListener? = null

    internal fun setConnected(v: Boolean) { _connected.value = v }

    internal fun publish(context: Context, sbns: Array<StatusBarNotification>) {
        val pm = context.packageManager
        val list = sbns.filter { sbn ->
            val n = sbn.notification
            (n.flags and Notification.FLAG_GROUP_SUMMARY) == 0 &&
                !(n.flags and Notification.FLAG_FOREGROUND_SERVICE != 0 && !sbn.isClearable) &&
                sbn.packageName != context.packageName
        }.map { sbn ->
            val n = sbn.notification
            val extras = n.extras
            val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(sbn.packageName, 0)).toString() }.getOrDefault(sbn.packageName)
            LibreNotification(
                key = sbn.key,
                packageName = sbn.packageName,
                appLabel = label,
                title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
                text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty(),
                time = if (n.`when` > 0) n.`when` else sbn.postTime,
                clearable = sbn.isClearable,
                contentIntent = n.contentIntent,
                smallIcon = n.smallIcon,
                replyAction = n.actions?.firstOrNull { a -> a.remoteInputs?.isNotEmpty() == true },
                isSensitive = n.visibility == Notification.VISIBILITY_PRIVATE || n.visibility == Notification.VISIBILITY_SECRET,
                isSecret = n.visibility == Notification.VISIBILITY_SECRET,
            )
        }.sortedByDescending { it.time }
        _notifications.value = list
        _badges.value = list.groupingBy { it.packageName }.eachCount()
    }

    internal fun refreshMedia(context: Context) {
        val msm = context.getSystemService(MediaSessionManager::class.java) ?: return
        val component = ComponentName(context, LibreNotificationListener::class.java)
        val controllers = runCatching { msm.getActiveSessions(component) }.getOrDefault(emptyList())
        // Seuls les vrais lecteurs (titre connu, lecture ou pause) : pas de carte vide pour une
        // session sans contenu, ni pour la sonnerie ou un appel.
        val media = controllers.filter {
            it.packageName !in CALL_PACKAGES &&
                it.playbackState?.state in setOf(PlaybackState.STATE_PLAYING, PlaybackState.STATE_PAUSED, PlaybackState.STATE_BUFFERING) &&
                !it.metadata?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE).isNullOrBlank()
        }
        val c = media.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: media.firstOrNull()
        _media.value = c?.let {
            val md = it.metadata
            MediaInfo(
                packageName = it.packageName,
                title = md?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE).orEmpty(),
                artist = md?.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST).orEmpty(),
                playing = it.playbackState?.state == PlaybackState.STATE_PLAYING,
                controller = it,
            )
        }
    }

    fun dismiss(key: String) {
        service?.cancelNotification(key)
    }

    fun dismissAll() {
        service?.cancelAllNotifications()
    }

    fun hasAccess(context: Context): Boolean {
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
        return flat.split(':').any { ComponentName.unflattenFromString(it)?.packageName == context.packageName }
    }
}
