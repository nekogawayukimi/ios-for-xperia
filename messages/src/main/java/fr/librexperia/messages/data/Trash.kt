package fr.librexperia.messages.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.Telephony
import fr.librexperia.messages.mms.MmsMessageType
import fr.librexperia.messages.mms.MmsPdu
import fr.librexperia.messages.mms.MmsStore
import fr.librexperia.messages.mms.PduPart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Message mis à la corbeille (« Supprimés récemment », 30 jours). */
data class TrashedPart(val file: String, val mimeType: String, val name: String?)

data class TrashedMessage(
    val id: String,
    val deletedAt: Long,
    val isMms: Boolean,
    /** Participants de la conversation d'origine. */
    val threadAddresses: List<String>,
    val address: String,
    val body: String,
    val date: Long,
    val incoming: Boolean,
    val subId: Int,
    val subject: String?,
    val parts: List<TrashedPart>,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("deletedAt", deletedAt).put("isMms", isMms)
        .put("threadAddresses", JSONArray(threadAddresses))
        .put("address", address).put("body", body).put("date", date).put("incoming", incoming)
        .put("subId", subId).put("subject", subject ?: JSONObject.NULL)
        .put("parts", JSONArray(parts.map { JSONObject().put("file", it.file).put("mime", it.mimeType).put("name", it.name ?: JSONObject.NULL) }))

    companion object {
        fun fromJson(o: JSONObject): TrashedMessage {
            val addrs = o.getJSONArray("threadAddresses")
            val parts = o.optJSONArray("parts") ?: JSONArray()
            return TrashedMessage(
                id = o.getString("id"), deletedAt = o.getLong("deletedAt"), isMms = o.optBoolean("isMms"),
                threadAddresses = (0 until addrs.length()).map { addrs.getString(it) },
                address = o.optString("address"), body = o.optString("body"), date = o.optLong("date"),
                incoming = o.optBoolean("incoming"), subId = o.optInt("subId", -1),
                subject = o.optString("subject").takeIf { !o.isNull("subject") && it.isNotEmpty() },
                parts = (0 until parts.length()).map { i ->
                    val p = parts.getJSONObject(i)
                    TrashedPart(p.getString("file"), p.getString("mime"), p.optString("name").takeIf { !p.isNull("name") })
                },
            )
        }
    }
}

/** Corbeille locale : copie des messages avant suppression, récupération possible 30 jours. */
class Trash(private val context: Context, private val store: MmsStore) {
    private val dir = File(context.filesDir, "trash").apply { mkdirs() }
    private val index = File(dir, "index.json")
    private val lock = Mutex()
    private val _items = MutableStateFlow(read())
    val items: StateFlow<List<TrashedMessage>> = _items.asStateFlow()

    companion object {
        const val RETENTION_MS = 30L * 24 * 3600 * 1000
    }

    private fun read(): List<TrashedMessage> = runCatching {
        if (!index.exists()) return@runCatching emptyList()
        val arr = JSONArray(index.readText())
        (0 until arr.length()).map { TrashedMessage.fromJson(arr.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    private fun write(list: List<TrashedMessage>) {
        val tmp = File(dir, "index.json.tmp")
        tmp.writeText(JSONArray(list.map { it.toJson() }).toString())
        tmp.renameTo(index)
        _items.value = list
    }

    /** Copie les messages dans la corbeille ; l'appelant les supprime ensuite du fournisseur. */
    suspend fun keep(all: List<Message>, threadAddresses: List<String>) = withContext(Dispatchers.IO) {
        // Un avis MMS non téléchargé n'a pas de contenu à garder.
        val messages = all.filter { it.pendingDownload == null }
        if (messages.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        val added = messages.map { m ->
            val id = UUID.randomUUID().toString()
            val parts = m.parts.mapIndexedNotNull { i, p ->
                val f = File(dir, "$id-$i")
                val ok = runCatching {
                    context.contentResolver.openInputStream(Uri.parse(p.uri))?.use { input -> f.outputStream().use { input.copyTo(it) } } != null
                }.getOrDefault(false)
                if (ok) TrashedPart(f.name, p.mimeType, p.name) else null
            }
            TrashedMessage(id, now, m.isMms, threadAddresses, m.address, m.body, m.date, m.isIncoming, m.subId, m.subject, parts)
        }
        lock.withLock { write(read() + added) }
    }

    /** Remet les messages dans le fournisseur, dans leur conversation d'origine. */
    suspend fun restore(ids: Set<String>) = withContext(Dispatchers.IO) {
        lock.withLock {
            val all = read()
            val (back, rest) = all.partition { it.id in ids }
            for (t in back) restoreOne(t)
            back.forEach { t -> t.parts.forEach { File(dir, it.file).delete() } }
            write(rest)
        }
    }

    private fun restoreOne(t: TrashedMessage) {
        if (!t.isMms) {
            val v = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, t.address)
                put(Telephony.Sms.BODY, t.body)
                put(Telephony.Sms.DATE, t.date)
                put(Telephony.Sms.TYPE, if (t.incoming) Telephony.Sms.MESSAGE_TYPE_INBOX else Telephony.Sms.MESSAGE_TYPE_SENT)
                put(Telephony.Sms.READ, 1)
                put(Telephony.Sms.SEEN, 1)
                put(Telephony.Sms.SUBSCRIPTION_ID, t.subId)
            }
            runCatching { context.contentResolver.insert(Telephony.Sms.CONTENT_URI, v) }
            return
        }
        val parts = ArrayList<PduPart>()
        t.parts.forEachIndexed { i, p ->
            val data = runCatching { File(dir, p.file).readBytes() }.getOrNull() ?: return@forEachIndexed
            val name = p.name ?: "part$i"
            parts += PduPart(p.mimeType, data, name = name, contentId = "part$i", contentLocation = name)
        }
        if (t.body.isNotBlank()) parts += PduPart("text/plain", t.body.toByteArray(), name = "text_0.txt", contentId = "text_0", contentLocation = "text_0.txt", charset = 106)
        val pdu = MmsPdu(
            messageType = if (t.incoming) MmsMessageType.RETRIEVE_CONF else MmsMessageType.SEND_REQ,
            subject = t.subject, date = t.date / 1000L, parts = parts,
            contentType = "application/vnd.wap.multipart.related",
        )
        val threadId = runCatching { Telephony.Threads.getOrCreateThreadId(context, t.threadAddresses.toSet()) }.getOrNull() ?: return
        store.insertMessage(
            pdu,
            if (t.incoming) Telephony.Mms.MESSAGE_BOX_INBOX else Telephony.Mms.MESSAGE_BOX_SENT,
            threadId, t.subId,
            recipients = if (t.incoming) emptyList() else t.threadAddresses,
            from = if (t.incoming) t.address else null,
            read = true,
            receivedAtSeconds = t.date / 1000L,
        )
    }

    /** Suppression définitive (ou expiration après 30 jours). */
    suspend fun purge(ids: Set<String>? = null) = withContext(Dispatchers.IO) {
        lock.withLock {
            val now = System.currentTimeMillis()
            val all = read()
            val (gone, rest) = all.partition { (ids?.contains(it.id) ?: false) || now - it.deletedAt > RETENTION_MS }
            gone.forEach { t -> t.parts.forEach { File(dir, it.file).delete() } }
            if (gone.isNotEmpty()) write(rest)
        }
    }
}
