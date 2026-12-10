package fr.librexperia.messages.data

import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.BlockedNumberContract
import android.provider.Telephony
import fr.librexperia.messages.util.PhoneNumbers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext

/**
 * Accès au fournisseur de messages d'Android (Telephony). L'app par défaut en est la
 * seule autorisée à écrire : réception, envoi, lecture, suppression passent par ici.
 */
class MessagesRepository(private val context: Context, private val contacts: ContactResolver) {
    private val cr get() = context.contentResolver

    companion object {
        val MMS_SMS: Uri = Uri.parse("content://mms-sms/")
        private val CANONICAL: Uri = Uri.parse("content://mms-sms/canonical-addresses")
        private val THREADS_SIMPLE: Uri = Telephony.Threads.CONTENT_URI.buildUpon().appendQueryParameter("simple", "true").build()
        const val MMS_ADDR_FROM = 137
        const val MMS_ADDR_TO = 151
        const val MMS_ADDR_CC = 130
        const val MMS_TYPE_NOTIFICATION = 130
        /** État « téléchargement en cours » stocké dans la colonne st des avis MMS. */
        const val MMS_ST_DOWNLOADING = 129
        const val MMS_ST_FAILED = 135
    }

    /** Émet à chaque changement dans le fournisseur (SMS ou MMS). */
    fun changes(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { trySend(Unit) }
        }
        cr.registerContentObserver(MMS_SMS, true, observer)
        cr.registerContentObserver(Telephony.Sms.CONTENT_URI, true, observer)
        cr.registerContentObserver(Telephony.Mms.CONTENT_URI, true, observer)
        trySend(Unit)
        awaitClose { cr.unregisterContentObserver(observer) }
    }.conflate()

    private fun canonicalAddresses(): Map<Long, String> {
        val map = HashMap<Long, String>()
        runCatching {
            cr.query(CANONICAL, arrayOf("_id", "address"), null, null, null)?.use { c ->
                while (c.moveToNext()) map[c.getLong(0)] = c.getString(1) ?: ""
            }
        }
        return map
    }

    suspend fun conversations(pinned: Set<Long>): List<Conversation> = withContext(Dispatchers.IO) {
        val addrs = canonicalAddresses()
        val out = ArrayList<Conversation>()
        runCatching {
            cr.query(
                THREADS_SIMPLE,
                arrayOf("_id", "date", "message_count", "recipient_ids", "snippet", "snippet_cs", "read", "error", "has_attachment"),
                null, null, "date DESC",
            )?.use { c ->
                while (c.moveToNext()) {
                    if (c.getInt(2) == 0) continue
                    val id = c.getLong(0)
                    val participants = (c.getString(3) ?: "").split(' ').mapNotNull { it.toLongOrNull() }
                        .mapNotNull { addrs[it] }.filter { it.isNotBlank() }.map { contacts.resolve(it) }
                    out += Conversation(
                        threadId = id,
                        participants = participants,
                        snippet = decodeSnippet(c.getString(4), c.getInt(5)),
                        date = c.getLong(1),
                        unread = c.getInt(6) == 0,
                        hasError = c.getInt(7) != 0,
                        hasAttachment = c.getInt(8) != 0,
                        pinned = id in pinned,
                    )
                }
            }
        }
        out
    }

    /** Les extraits de MMS sont parfois stockés en ISO-8859-1 alors qu'ils sont en UTF-8. */
    private fun decodeSnippet(s: String?, charset: Int): String {
        if (s.isNullOrEmpty()) return ""
        if (charset == 106 || charset == 0) {
            val fixed = runCatching { String(s.toByteArray(Charsets.ISO_8859_1), Charsets.UTF_8) }.getOrNull()
            if (fixed != null && !fixed.contains('�') && fixed != s && s.any { it.code in 0xC2..0xF4 }) return fixed
        }
        return s
    }

    suspend fun conversation(threadId: Long, pinned: Set<Long> = emptySet()): Conversation? =
        conversations(pinned).firstOrNull { it.threadId == threadId }

    /** Participants d'un fil, même s'il ne contient pas encore de message. */
    suspend fun participants(threadId: Long): List<Participant> = withContext(Dispatchers.IO) {
        val addrs = canonicalAddresses()
        runCatching {
            cr.query(THREADS_SIMPLE, arrayOf("_id", "recipient_ids"), "_id = ?", arrayOf(threadId.toString()), null)?.use { c ->
                if (c.moveToFirst()) (c.getString(1) ?: "").split(' ').mapNotNull { it.toLongOrNull() }.mapNotNull { addrs[it] }.map { contacts.resolve(it) } else null
            }
        }.getOrNull() ?: emptyList()
    }

    fun threadIdFor(addresses: Collection<String>): Long =
        Telephony.Threads.getOrCreateThreadId(context, addresses.toSet())

    suspend fun messages(threadId: Long, limit: Int = 400): List<Message> = withContext(Dispatchers.IO) {
        val list = ArrayList<Message>()
        list += querySms("thread_id = ?", arrayOf(threadId.toString()), limit)
        list += queryMms("thread_id = ?", arrayOf(threadId.toString()), limit)
        list.sortBy { it.date }
        if (list.size > limit) list.subList(list.size - limit, list.size).toList() else list
    }

    private fun querySms(selection: String?, args: Array<String>?, limit: Int): List<Message> {
        val out = ArrayList<Message>()
        runCatching {
            cr.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf("_id", "thread_id", "address", "body", "date", "type", "status", "sub_id", "read"),
                selection, args, "date DESC LIMIT $limit",
            )?.use { c -> while (c.moveToNext()) out += smsFrom(c) }
        }
        return out
    }

    private fun smsFrom(c: Cursor): Message {
        val type = c.getInt(5)
        val status = c.getInt(6)
        return Message(
            id = c.getLong(0),
            isMms = false,
            threadId = c.getLong(1),
            address = c.getString(2) ?: "",
            body = c.getString(3) ?: "",
            date = c.getLong(4),
            box = when (type) {
                Telephony.Sms.MESSAGE_TYPE_INBOX -> Box.Inbox
                Telephony.Sms.MESSAGE_TYPE_SENT -> Box.Sent
                Telephony.Sms.MESSAGE_TYPE_OUTBOX -> Box.Outbox
                Telephony.Sms.MESSAGE_TYPE_FAILED -> Box.Failed
                Telephony.Sms.MESSAGE_TYPE_QUEUED -> Box.Queued
                else -> Box.Draft
            },
            delivery = when {
                status == Telephony.Sms.STATUS_NONE -> Delivery.None
                status == Telephony.Sms.STATUS_COMPLETE -> Delivery.Delivered
                status >= Telephony.Sms.STATUS_FAILED -> Delivery.Failed
                else -> Delivery.Pending
            },
            subId = c.getInt(7),
            read = c.getInt(8) != 0,
        )
    }

    private fun queryMms(selection: String?, args: Array<String>?, limit: Int): List<Message> {
        val out = ArrayList<Message>()
        runCatching {
            cr.query(
                Telephony.Mms.CONTENT_URI,
                arrayOf("_id", "thread_id", "date", "msg_box", "sub", "sub_cs", "m_type", "sub_id", "read", "ct_l", "tr_id", "m_size", "exp", "st", "d_rpt"),
                selection, args, "date DESC LIMIT $limit",
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val box = when (c.getInt(3)) {
                        Telephony.Mms.MESSAGE_BOX_INBOX -> Box.Inbox
                        Telephony.Mms.MESSAGE_BOX_SENT -> Box.Sent
                        Telephony.Mms.MESSAGE_BOX_OUTBOX -> Box.Outbox
                        Telephony.Mms.MESSAGE_BOX_FAILED -> Box.Failed
                        else -> Box.Draft
                    }
                    val isNotification = c.getInt(6) == MMS_TYPE_NOTIFICATION
                    val parts = if (isNotification) emptyList() else mmsParts(id)
                    val text = parts.filter { it.first.mimeType == "text/plain" }.joinToString("\n") { it.second ?: "" }
                    val media = parts.filter { it.first.mimeType != "text/plain" && it.first.mimeType != "application/smil" }.map { it.first }
                    val address = if (box == Box.Inbox) mmsAddress(id, MMS_ADDR_FROM) else mmsAddress(id, MMS_ADDR_TO)
                    out += Message(
                        id = id,
                        isMms = true,
                        threadId = c.getLong(1),
                        address = address ?: "",
                        body = text,
                        date = c.getLong(2) * 1000L,
                        box = box,
                        delivery = Delivery.None,
                        subId = c.getInt(7),
                        read = c.getInt(8) != 0,
                        parts = media,
                        subject = c.getString(4)?.takeIf { it.isNotBlank() },
                        pendingDownload = if (isNotification) PendingMms(
                            contentLocation = c.getString(9) ?: "",
                            transactionId = c.getString(10),
                            sizeBytes = c.getLong(11),
                            expirySeconds = c.getLong(12).takeIf { it > 0 },
                            downloading = c.getInt(13) == MMS_ST_DOWNLOADING,
                        ) else null,
                    )
                }
            }
        }
        return out
    }

    /** Parties d'un MMS : (partie, texte éventuel). */
    private fun mmsParts(mmsId: Long): List<Pair<MessagePart, String?>> {
        val out = ArrayList<Pair<MessagePart, String?>>()
        runCatching {
            cr.query(Uri.parse("content://mms/part"), arrayOf("_id", "ct", "text", "name", "cl", "fn"), "mid = ?", arrayOf(mmsId.toString()), "seq ASC")?.use { c ->
                while (c.moveToNext()) {
                    val partId = c.getLong(0)
                    val ct = (c.getString(1) ?: "application/octet-stream").lowercase()
                    val name = c.getString(3) ?: c.getString(5) ?: c.getString(4)
                    out += MessagePart("content://mms/part/$partId", ct, name) to c.getString(2)
                }
            }
        }
        return out
    }

    private fun mmsAddress(mmsId: Long, type: Int): String? = runCatching {
        cr.query(Uri.parse("content://mms/$mmsId/addr"), arrayOf("address"), "type = ?", arrayOf(type.toString()), null)?.use { c ->
            var found: String? = null
            while (c.moveToNext() && found == null) {
                val a = c.getString(0)
                if (!a.isNullOrBlank() && a != "insert-address-token") found = a
            }
            found
        }
    }.getOrNull()

    suspend fun markRead(threadId: Long) = withContext(Dispatchers.IO) {
        val v = ContentValues().apply { put("read", 1); put("seen", 1) }
        runCatching { cr.update(Telephony.Sms.CONTENT_URI, v, "thread_id = ? AND (read = 0 OR seen = 0)", arrayOf(threadId.toString())) }
        runCatching { cr.update(Telephony.Mms.CONTENT_URI, v, "thread_id = ? AND (read = 0 OR seen = 0)", arrayOf(threadId.toString())) }
        Unit
    }

    suspend fun markUnread(threadId: Long): Unit = withContext(Dispatchers.IO) {
        val last = messages(threadId, 20).lastOrNull { it.isIncoming } ?: return@withContext
        val v = ContentValues().apply { put("read", 0) }
        runCatching { cr.update(Uri.parse(last.uri), v, null, null) }
        Unit
    }

    suspend fun deleteThreads(threadIds: Collection<Long>) = withContext(Dispatchers.IO) {
        for (id in threadIds) runCatching { cr.delete(Uri.withAppendedPath(Telephony.Threads.CONTENT_URI, id.toString()), null, null) }
    }

    suspend fun deleteMessage(m: Message) = withContext(Dispatchers.IO) {
        runCatching { cr.delete(Uri.parse(m.uri), null, null) }
        Unit
    }

    /** Conservation limitée : supprime les messages plus anciens que [cutoffMs]. */
    suspend fun deleteOlderThan(cutoffMs: Long): Int = withContext(Dispatchers.IO) {
        var n = 0
        n += runCatching { cr.delete(Telephony.Sms.CONTENT_URI, "date < ? AND locked = 0", arrayOf(cutoffMs.toString())) }.getOrDefault(0)
        n += runCatching { cr.delete(Telephony.Mms.CONTENT_URI, "date < ? AND locked = 0", arrayOf((cutoffMs / 1000L).toString())) }.getOrDefault(0)
        n
    }

    /** Photos et vidéos échangées dans un fil (récentes d'abord). */
    suspend fun sharedMedia(threadId: Long, limit: Int = 60): List<MessagePart> =
        messages(threadId, 400).asReversed().flatMap { m -> m.parts.filter { it.isImage || it.isVideo } }.take(limit)

    /** Liste de blocage d'Android (l'app SMS par défaut peut l'écrire). */
    fun isBlockedInSystem(address: String): Boolean = isBlockedBySystem(address)

    fun setBlocked(address: String, blocked: Boolean): Boolean = runCatching {
        if (blocked) {
            val v = ContentValues().apply { put(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, address) }
            cr.insert(BlockedNumberContract.BlockedNumbers.CONTENT_URI, v) != null
        } else {
            BlockedNumberContract.unblock(context, address) >= 0
        }
    }.getOrDefault(false)

    /** Recherche plein texte dans les SMS et le texte des MMS. */
    suspend fun search(query: String, pinned: Set<Long>, limit: Int = 60): List<SearchHit> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.length < 2) return@withContext emptyList()
        val esc = q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        val hits = ArrayList<Message>()
        hits += querySms("body LIKE ? ESCAPE '\\'", arrayOf("%$esc%"), limit)
        runCatching {
            cr.query(Uri.parse("content://mms/part"), arrayOf("mid"), "ct = 'text/plain' AND text LIKE ? ESCAPE '\\'", arrayOf("%$esc%"), null)?.use { c ->
                val ids = HashSet<Long>()
                while (c.moveToNext() && ids.size < limit) ids += c.getLong(0)
                if (ids.isNotEmpty()) hits += queryMms("_id IN (${ids.joinToString(",")})", null, limit)
            }
        }
        val convs = conversations(pinned).associateBy { it.threadId }
        hits.sortedByDescending { it.date }.mapNotNull { m -> convs[m.threadId]?.let { SearchHit(it, m) } }.take(limit)
    }

    /** Numéro bloqué dans Android ou par les règles de l'app Téléphone (séries, préfixes). */
    fun isBlocked(address: String): Boolean = isBlockedBySystem(address) || isBlockedByPhoneApp(address)

    private fun isBlockedBySystem(address: String): Boolean = runCatching {
        BlockedNumberContract.canCurrentUserBlockNumbers(context) && BlockedNumberContract.isBlocked(context, address)
    }.getOrDefault(false)

    /** Absente ou inaccessible, l'app Téléphone ne bloque rien : le SMS passe. */
    private fun isBlockedByPhoneApp(address: String): Boolean = runCatching {
        val uri = Uri.parse("content://fr.librexperia.phone.blocking/check").buildUpon().appendQueryParameter("number", address).build()
        cr.query(uri, arrayOf("blocked", "reason"), null, null, null)?.use { c ->
            c.moveToFirst() && c.getInt(c.getColumnIndexOrThrow("blocked")) == 1
        } ?: false
    }.getOrDefault(false)

    /** Insère un SMS reçu dans la boîte de réception. */
    fun insertIncomingSms(address: String, body: String, dateSent: Long, subId: Int, serviceCenter: String?, protocol: Int): Uri? {
        val v = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, System.currentTimeMillis())
            put(Telephony.Sms.DATE_SENT, dateSent)
            put(Telephony.Sms.READ, 0)
            put(Telephony.Sms.SEEN, 0)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
            put(Telephony.Sms.SUBSCRIPTION_ID, subId)
            put(Telephony.Sms.PROTOCOL, protocol)
            if (serviceCenter != null) put(Telephony.Sms.SERVICE_CENTER, serviceCenter)
        }
        return runCatching { cr.insert(Telephony.Sms.Inbox.CONTENT_URI, v) }.getOrNull()
    }

    fun threadIdOf(messageUri: Uri): Long? = runCatching {
        cr.query(messageUri, arrayOf("thread_id"), null, null, null)?.use { c -> if (c.moveToFirst()) c.getLong(0) else null }
    }.getOrNull()

    /** Messages non lus d'un fil (pour la notification). */
    suspend fun unread(threadId: Long, limit: Int = 8): List<Message> =
        messages(threadId, 60).filter { it.isIncoming && !it.read }.takeLast(limit)

    /** Nombre de fils non lus (pour la pastille de l'icône). */
    suspend fun unreadThreadIds(): Set<Long> = withContext(Dispatchers.IO) {
        val ids = HashSet<Long>()
        runCatching {
            cr.query(Telephony.Sms.CONTENT_URI, arrayOf("thread_id"), "read = 0 AND type = 1", null, null)?.use { c -> while (c.moveToNext()) ids += c.getLong(0) }
            cr.query(Telephony.Mms.CONTENT_URI, arrayOf("thread_id"), "read = 0 AND msg_box = 1", null, null)?.use { c -> while (c.moveToNext()) ids += c.getLong(0) }
        }
        ids
    }

    fun displayNameFor(address: String): String = contacts.resolve(address).displayName

    fun sameAddress(a: String, b: String) = PhoneNumbers.same(a, b)
}
