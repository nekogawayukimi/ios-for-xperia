package fr.librexperia.messages.schedule

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import fr.librexperia.messages.transport.OutgoingAttachment
import fr.librexperia.messages.transport.OutgoingMessage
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

/** Message programmé (« Envoyer plus tard »). */
data class ScheduledMessage(
    val id: String,
    val threadId: Long?,
    val recipients: List<String>,
    val text: String,
    /** Copies locales des pièces jointes (fichiers de l'app). */
    val attachments: List<OutgoingAttachment>,
    val subId: Int,
    val subject: String?,
    val at: Long,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("threadId", threadId ?: -1L).put("recipients", JSONArray(recipients))
        .put("text", text).put("subId", subId).put("subject", subject ?: JSONObject.NULL).put("at", at)
        .put("attachments", JSONArray(attachments.map {
            JSONObject().put("uri", it.uri).put("mime", it.mimeType).put("size", it.sizeBytes).put("name", it.name ?: JSONObject.NULL)
        }))

    fun toOutgoing(): OutgoingMessage = OutgoingMessage(recipients, text, attachments, subId, subject, threadId)

    companion object {
        fun fromJson(o: JSONObject): ScheduledMessage {
            val r = o.getJSONArray("recipients")
            val a = o.optJSONArray("attachments") ?: JSONArray()
            return ScheduledMessage(
                id = o.getString("id"),
                threadId = o.optLong("threadId", -1L).takeIf { it >= 0 },
                recipients = (0 until r.length()).map { r.getString(it) },
                text = o.optString("text"),
                attachments = (0 until a.length()).map { i ->
                    val p = a.getJSONObject(i)
                    OutgoingAttachment(p.getString("uri"), p.getString("mime"), p.optLong("size"), p.optString("name").takeIf { !p.isNull("name") })
                },
                subId = o.optInt("subId", -1),
                subject = o.optString("subject").takeIf { !o.isNull("subject") && it.isNotEmpty() },
                at = o.getLong("at"),
            )
        }
    }
}

/**
 * Messages programmés, gardés en JSON dans l'app. L'alarme utilise une fenêtre d'une minute
 * (pas besoin de la permission d'alarme exacte) ; le récepteur envoie ce qui est échu.
 */
class Scheduler(private val context: Context) {
    private val dir = File(context.filesDir, "scheduled").apply { mkdirs() }
    private val index = File(dir, "index.json")
    private val lock = Mutex()
    private val _items = MutableStateFlow(read())
    val items: StateFlow<List<ScheduledMessage>> = _items.asStateFlow()

    companion object {
        const val ACTION_FIRE = "fr.librexperia.messages.SCHEDULED_FIRE"
        private const val WINDOW_MS = 60_000L
    }

    private fun read(): List<ScheduledMessage> = runCatching {
        if (!index.exists()) return@runCatching emptyList()
        val arr = JSONArray(index.readText())
        (0 until arr.length()).map { ScheduledMessage.fromJson(arr.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    private fun write(list: List<ScheduledMessage>) {
        val tmp = File(dir, "index.json.tmp")
        tmp.writeText(JSONArray(list.map { it.toJson() }).toString())
        tmp.renameTo(index)
        _items.value = list.sortedBy { it.at }
    }

    /** Programme l'envoi ; les pièces jointes sont copiées, l'URI d'origine pouvant expirer. */
    suspend fun add(message: OutgoingMessage, at: Long): ScheduledMessage = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val copies = message.attachments.mapIndexedNotNull { i, a ->
            val f = File(dir, "$id-$i")
            val ok = runCatching {
                context.contentResolver.openInputStream(Uri.parse(a.uri))?.use { input -> f.outputStream().use { input.copyTo(it) } } != null
            }.getOrDefault(false)
            if (ok) a.copy(uri = Uri.fromFile(f).toString(), sizeBytes = f.length()) else null
        }
        val s = ScheduledMessage(id, message.threadId, message.recipients, message.text, copies, message.subscriptionId, message.subject, at)
        lock.withLock { write(read() + s) }
        arm()
        s
    }

    suspend fun cancel(id: String) = withContext(Dispatchers.IO) {
        lock.withLock {
            val (gone, rest) = read().partition { it.id == id }
            gone.forEach(::deleteFiles)
            write(rest)
        }
        arm()
    }

    /** Retire et renvoie les messages échus. Les fichiers sont supprimés par [done]. */
    suspend fun takeDue(now: Long = System.currentTimeMillis()): List<ScheduledMessage> = withContext(Dispatchers.IO) {
        lock.withLock {
            val (due, rest) = read().partition { it.at <= now + 5_000 }
            if (due.isNotEmpty()) write(rest)
            due
        }
    }

    fun done(s: ScheduledMessage) = deleteFiles(s)

    private fun deleteFiles(s: ScheduledMessage) {
        s.attachments.forEach { a -> runCatching { Uri.parse(a.uri).path?.let { File(it).delete() } } }
    }

    /** Arme l'alarme sur le prochain message (ou l'annule s'il n'y en a plus). */
    fun arm() {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, ScheduledReceiver::class.java).setAction(ACTION_FIRE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val next = _items.value.minOfOrNull { it.at }
        if (next == null) {
            am.cancel(pi)
        } else {
            am.setWindow(AlarmManager.RTC_WAKEUP, next.coerceAtLeast(System.currentTimeMillis() + 1_000), WINDOW_MS, pi)
        }
    }
}
