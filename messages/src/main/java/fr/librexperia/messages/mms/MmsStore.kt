package fr.librexperia.messages.mms

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.Telephony
import android.telephony.SubscriptionManager
import androidx.core.content.FileProvider
import fr.librexperia.messages.data.MessagesRepository
import fr.librexperia.messages.util.PhoneNumbers
import java.io.File

/** Écriture des MMS dans le fournisseur d'Android et fichiers PDU échangés avec le service MMS. */
class MmsStore(private val context: Context) {
    private val cr get() = context.contentResolver

    /** Dossier partagé avec le service MMS du système via le FileProvider. */
    fun pduFile(name: String): File {
        val dir = File(context.cacheDir, "mms").apply { mkdirs() }
        return File(dir, name)
    }

    fun shareUri(file: File): Uri = FileProvider.getUriForFile(context, context.packageName + ".mms", file)

    /** Numéros de l'utilisateur, pour les retirer des participants d'un MMS de groupe. */
    fun ownNumbers(): List<String> = runCatching {
        val sm = context.getSystemService(SubscriptionManager::class.java)
        sm.activeSubscriptionInfoList.orEmpty().mapNotNull { info ->
            val n = if (android.os.Build.VERSION.SDK_INT >= 33) sm.getPhoneNumber(info.subscriptionId) else @Suppress("DEPRECATION") info.number
            n?.takeIf { it.isNotBlank() }
        }
    }.getOrDefault(emptyList())

    /** Participants d'un MMS reçu : expéditeur + autres destinataires, sans soi-même. */
    fun participantsOf(pdu: MmsPdu): List<String> {
        val own = ownNumbers()
        val all = listOfNotNull(pdu.from) + pdu.to + pdu.cc
        val out = ArrayList<String>()
        for (a in all) {
            if (a.isBlank() || a == "insert-address-token") continue
            if (own.any { PhoneNumbers.same(it, a) }) continue
            if (out.any { PhoneNumbers.same(it, a) }) continue
            out += a
        }
        // Destinataire unique dont le numéro propre est inconnu : on garde l'expéditeur seul.
        if (own.isEmpty() && pdu.from != null && out.size == 2 && pdu.to.size == 1 && pdu.cc.isEmpty()) return listOf(pdu.from)
        return out.ifEmpty { listOfNotNull(pdu.from) }
    }

    /** Enregistre un avis de MMS (pas encore téléchargé). */
    fun insertNotification(pdu: MmsPdu, subId: Int): Uri? {
        val from = pdu.from ?: return null
        val threadId = Telephony.Threads.getOrCreateThreadId(context, from)
        val v = ContentValues().apply {
            put("thread_id", threadId)
            put("date", System.currentTimeMillis() / 1000L)
            put("msg_box", Telephony.Mms.MESSAGE_BOX_INBOX)
            put("read", 0)
            put("seen", 0)
            put("m_type", MmsMessageType.NOTIFICATION_IND)
            put("v", pdu.mmsVersion)
            put("ct_l", pdu.contentLocation)
            put("tr_id", pdu.transactionId)
            put("m_size", pdu.messageSize ?: 0L)
            put("exp", pdu.expiry?.let { if (pdu.expiryRelative) System.currentTimeMillis() / 1000L + it else it } ?: 0L)
            put("m_cls", pdu.messageClass ?: "personal")
            put("sub_id", subId)
            if (pdu.subject != null) { put("sub", pdu.subject); put("sub_cs", 106) }
        }
        val uri = runCatching { cr.insert(Telephony.Mms.Inbox.CONTENT_URI, v) }.getOrNull() ?: return null
        insertAddress(uri, from, MessagesRepository.MMS_ADDR_FROM)
        return uri
    }

    /** Un avis portant la même adresse de contenu existe-t-il déjà ? */
    fun notificationExists(contentLocation: String): Boolean = runCatching {
        cr.query(Telephony.Mms.CONTENT_URI, arrayOf("_id"), "ct_l = ? AND m_type = ?", arrayOf(contentLocation, MmsMessageType.NOTIFICATION_IND.toString()), null)
            ?.use { it.count > 0 } ?: false
    }.getOrDefault(false)

    fun setNotificationState(uri: Uri, st: Int) {
        runCatching { cr.update(uri, ContentValues().apply { put("st", st) }, null, null) }
    }

    /** Enregistre un MMS complet (reçu ou envoyé) et renvoie son URI. */
    fun insertMessage(
        pdu: MmsPdu,
        box: Int,
        threadId: Long,
        subId: Int,
        recipients: List<String>,
        from: String?,
        read: Boolean,
        /** Date d'arrivée à conserver (restauration) ; par défaut maintenant. */
        receivedAtSeconds: Long? = null,
    ): Uri? {
        val textOnly = pdu.parts.all { it.isText || it.isSmil }
        val dateSec = pdu.date ?: (System.currentTimeMillis() / 1000L)
        val v = ContentValues().apply {
            put("thread_id", threadId)
            put("date", receivedAtSeconds ?: if (box == Telephony.Mms.MESSAGE_BOX_INBOX) System.currentTimeMillis() / 1000L else dateSec)
            put("date_sent", dateSec)
            put("msg_box", box)
            put("read", if (read) 1 else 0)
            put("seen", if (read) 1 else 0)
            put("m_type", pdu.messageType)
            put("v", pdu.mmsVersion)
            put("ct_t", pdu.contentType ?: "application/vnd.wap.multipart.related")
            put("m_cls", pdu.messageClass ?: "personal")
            put("sub_id", subId)
            put("text_only", if (textOnly) 1 else 0)
            put("m_size", pdu.parts.sumOf { it.data.size.toLong() })
            pdu.messageId?.let { put("m_id", it) }
            pdu.transactionId?.let { put("tr_id", it) }
            pdu.subject?.let { put("sub", it); put("sub_cs", 106) }
            pdu.deliveryReport?.let { put("d_rpt", if (it) 128 else 129) }
            put("rr", 129)
        }
        val base = when (box) {
            Telephony.Mms.MESSAGE_BOX_INBOX -> Telephony.Mms.Inbox.CONTENT_URI
            Telephony.Mms.MESSAGE_BOX_SENT -> Telephony.Mms.Sent.CONTENT_URI
            else -> Telephony.Mms.Outbox.CONTENT_URI
        }
        val uri = runCatching { cr.insert(base, v) }.getOrNull() ?: return null
        val id = uri.lastPathSegment ?: return uri
        pdu.parts.forEachIndexed { i, p -> insertPart(id, p, i) }
        if (from != null) insertAddress(uri, from, MessagesRepository.MMS_ADDR_FROM)
        else insertAddress(uri, "insert-address-token", MessagesRepository.MMS_ADDR_FROM)
        for (r in recipients) insertAddress(uri, r, MessagesRepository.MMS_ADDR_TO)
        if (box == Telephony.Mms.MESSAGE_BOX_INBOX) for (c in pdu.cc) insertAddress(uri, c, MessagesRepository.MMS_ADDR_CC)
        return uri
    }

    private fun insertPart(mmsId: String, p: PduPart, seq: Int) {
        val partUri = Uri.parse("content://mms/$mmsId/part")
        val v = ContentValues().apply {
            put("mid", mmsId)
            put("seq", if (p.isSmil) -1 else seq)
            put("ct", p.contentType)
            p.contentId?.let { put("cid", "<$it>") }
            p.contentLocation?.let { put("cl", it) }
            p.name?.let { put("name", it); put("fn", it) }
            if (p.isText || p.isSmil) {
                put("chset", 106)
                put("text", p.text)
            }
        }
        val uri = runCatching { cr.insert(partUri, v) }.getOrNull() ?: return
        if (!(p.isText || p.isSmil)) {
            runCatching { cr.openOutputStream(uri)?.use { it.write(p.data) } }
        }
    }

    private fun insertAddress(mmsUri: Uri, address: String, type: Int) {
        val id = mmsUri.lastPathSegment ?: return
        val v = ContentValues().apply {
            put("msg_id", id)
            put("address", address)
            put("type", type)
            put("charset", 106)
        }
        runCatching { cr.insert(Uri.parse("content://mms/$id/addr"), v) }
    }

    fun moveToBox(uri: Uri, box: Int, messageId: String? = null) {
        val v = ContentValues().apply {
            put("msg_box", box)
            messageId?.let { put("m_id", it) }
        }
        runCatching { cr.update(uri, v, null, null) }
    }

    fun delete(uri: Uri) {
        runCatching { cr.delete(uri, null, null) }
    }

    /** Lecture d'un avis enregistré (pour un nouvel essai de téléchargement). */
    fun readNotification(uri: Uri): Triple<String, String?, Int>? = runCatching {
        cr.query(uri, arrayOf("ct_l", "tr_id", "sub_id"), null, null, null)?.use { c ->
            if (c.moveToFirst()) Triple(c.getString(0), c.getString(1), c.getInt(2)) else null
        }
    }.getOrNull()
}
