package fr.librexperia.messages.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.LocusIdCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import fr.librexperia.messages.MainActivity
import fr.librexperia.messages.R
import fr.librexperia.messages.data.ContactResolver
import fr.librexperia.messages.data.Message
import fr.librexperia.messages.data.MessagesPrefs
import fr.librexperia.messages.data.MessagesRepository
import fr.librexperia.messages.util.OtpExtractor

/** Notifications : une par conversation, réponse rapide, lecture, copie du code. */
class MessageNotifier(
    private val context: Context,
    private val repository: MessagesRepository,
    private val contacts: ContactResolver,
    private val prefs: () -> MessagesPrefs,
) {
    companion object {
        const val CHANNEL_MESSAGES = "messages"
        const val CHANNEL_STATUS = "status"
        const val KEY_REPLY = "reply"
        private const val FAILURE_ID = Int.MAX_VALUE - 1
        private const val GREEN = 0xFF34C77B.toInt()
    }

    private val nm get() = NotificationManagerCompat.from(context)

    fun createChannels() {
        val sys = context.getSystemService(NotificationManager::class.java)
        sys.createNotificationChannel(
            NotificationChannel(CHANNEL_MESSAGES, context.getString(R.string.channel_messages), NotificationManager.IMPORTANCE_HIGH).apply {
                description = context.getString(R.string.channel_messages_desc)
                enableVibration(true)
                setShowBadge(true)
            },
        )
        sys.createNotificationChannel(
            NotificationChannel(CHANNEL_STATUS, context.getString(R.string.channel_status), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = context.getString(R.string.channel_status_desc)
            },
        )
    }

    private fun allowed() = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun openThreadIntent(threadId: Long): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setAction(MainActivity.ACTION_OPEN_THREAD)
            .putExtra(MainActivity.EXTRA_THREAD_ID, threadId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(context, threadId.toInt(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun action(action: String, threadId: Long, mutable: Boolean, extra: Intent.() -> Unit = {}): PendingIntent {
        val intent = Intent(action, Uri.parse("thread://$threadId"), context, NotificationActionReceiver::class.java)
            .putExtra(MainActivity.EXTRA_THREAD_ID, threadId)
            .apply(extra)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE)
        return PendingIntent.getBroadcast(context, (threadId * 7 + action.hashCode()).toInt(), intent, flags)
    }

    private fun preview(m: Message): String = when {
        m.pendingDownload != null -> "MMS"
        m.body.isNotBlank() -> m.body
        m.parts.any { it.isImage } -> "Photo"
        m.parts.any { it.isVideo } -> "Vidéo"
        m.parts.any { it.isAudio } -> "Message audio"
        m.parts.any { it.isVCard } -> "Contact"
        else -> "Pièce jointe"
    }

    private fun person(address: String): Person {
        val p = contacts.resolve(address)
        val b = Person.Builder().setName(p.displayName).setKey(address)
        p.photoUri?.let { uri ->
            runCatching {
                context.contentResolver.openInputStream(Uri.parse(uri))?.use { BitmapFactory.decodeStream(it) }
            }.getOrNull()?.let { b.setIcon(IconCompat.createWithBitmap(it)) }
        }
        return b.build()
    }

    /** Raccourci de conversation : la notification apparaît dans la section « Conversations » d'Android. */
    private fun pushShortcut(threadId: Long, title: String, people: List<Person>): String? = runCatching {
        val id = "thread-$threadId"
        val intent = Intent(context, MainActivity::class.java)
            .setAction(MainActivity.ACTION_OPEN_THREAD)
            .putExtra(MainActivity.EXTRA_THREAD_ID, threadId)
        val icon = people.singleOrNull()?.icon ?: IconCompat.createWithResource(context, fr.librexperia.design.R.mipmap.ic_libre_messages)
        val info = ShortcutInfoCompat.Builder(context, id)
            .setShortLabel(title.take(24).ifBlank { "Conversation" })
            .setLongLabel(title.ifBlank { "Conversation" })
            .setIcon(icon)
            .setIntent(intent)
            .setLongLived(true)
            .setLocusId(LocusIdCompat(id))
            .setPersons(people.toTypedArray())
            .setCategories(setOf("android.shortcut.conversation"))
            .build()
        ShortcutManagerCompat.pushDynamicShortcut(context, info)
        id
    }.getOrNull()

    fun removeShortcuts(threadIds: Collection<Long>) {
        runCatching { ShortcutManagerCompat.removeLongLivedShortcuts(context, threadIds.map { "thread-$it" }) }
    }

    suspend fun notifyThread(threadId: Long) {
        if (!allowed()) return
        if (threadId in prefs().muted) return
        val unread = repository.unread(threadId)
        if (unread.isEmpty()) { cancel(threadId); return }
        val conv = repository.conversation(threadId)?.let { c -> c.copy(customName = prefs().groupNames[threadId]) }
        val showContent = prefs().notificationPreview
        val me = Person.Builder().setName("Moi").build()
        val style = NotificationCompat.MessagingStyle(me)
        if (conv != null && conv.isGroup) {
            style.setConversationTitle(conv.title)
            style.setGroupConversation(true)
        }
        val people = HashMap<String, Person>()
        for (m in unread) style.addMessage(if (showContent) preview(m) else "Nouveau message", m.date, people.getOrPut(m.address) { person(m.address) })
        val last = unread.last()
        val shortcut = pushShortcut(threadId, conv?.title ?: people.values.firstOrNull()?.name?.toString().orEmpty(), people.values.toList())
        val b = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_stat_message)
            .setColor(GREEN)
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setWhen(last.date)
            .setShowWhen(true)
            .setNumber(unread.size)
            .setContentIntent(openThreadIntent(threadId))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .apply { if (shortcut != null) { setShortcutId(shortcut); setLocusId(LocusIdCompat(shortcut)) } }
            .setPublicVersion(
                NotificationCompat.Builder(context, CHANNEL_MESSAGES)
                    .setSmallIcon(R.drawable.ic_stat_message)
                    .setColor(GREEN)
                    .setContentTitle("Messages")
                    .setContentText(if (unread.size > 1) "${unread.size} nouveaux messages" else "Nouveau message")
                    .build(),
            )
        if (conv?.canReply != false) {
            val input = RemoteInput.Builder(KEY_REPLY).setLabel("Répondre").build()
            b.addAction(
                NotificationCompat.Action.Builder(R.drawable.ic_stat_message, "Répondre", action(NotificationActionReceiver.ACTION_REPLY, threadId, mutable = true))
                    .addRemoteInput(input)
                    .setAllowGeneratedReplies(true)
                    .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
                    .setShowsUserInterface(false)
                    .build(),
            )
        }
        b.addAction(
            NotificationCompat.Action.Builder(R.drawable.ic_stat_message, "Marquer comme lu", action(NotificationActionReceiver.ACTION_MARK_READ, threadId, mutable = false))
                .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
                .setShowsUserInterface(false)
                .build(),
        )
        OtpExtractor.extract(last.body)?.let { code ->
            b.addAction(
                NotificationCompat.Action.Builder(R.drawable.ic_stat_message, "Copier $code", action(NotificationActionReceiver.ACTION_COPY_CODE, threadId, mutable = false) {
                    putExtra(NotificationActionReceiver.EXTRA_CODE, code)
                }).setShowsUserInterface(false).build(),
            )
        }
        runCatching { nm.notify(threadId.toInt(), b.build()) }
    }

    fun cancel(threadId: Long) = nm.cancel(threadId.toInt())

    /** Échec d'un message programmé. */
    fun notifyScheduledFailure(threadId: Long?, reason: String) {
        if (!allowed()) return
        val b = NotificationCompat.Builder(context, CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_stat_message)
            .setColor(0xFFEB3B3B.toInt())
            .setContentTitle("Message programmé non envoyé")
            .setContentText(reason)
            .setAutoCancel(true)
        if (threadId != null) b.setContentIntent(openThreadIntent(threadId))
        runCatching { nm.notify(FAILURE_ID - 1, b.build()) }
    }

    /** Échec d'envoi : notification discrète qui rouvre la conversation. */
    fun notifyFailure(messageUri: Uri) {
        if (!allowed()) return
        val threadId = repository.threadIdOf(messageUri) ?: return
        val b = NotificationCompat.Builder(context, CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_stat_message)
            .setColor(0xFFEB3B3B.toInt())
            .setContentTitle("Message non envoyé")
            .setContentText("Touchez pour réessayer.")
            .setAutoCancel(true)
            .setContentIntent(openThreadIntent(threadId))
        runCatching { nm.notify(FAILURE_ID, b.build()) }
    }
}
