package fr.librexperia.messages.transport

import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Telephony
import android.telephony.SmsMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Envoi en SMS (texte seul, un ou plusieurs segments). */
class SmsTransport(
    private val context: Context,
    private val deliveryReports: () -> Boolean,
) : MessageTransport {
    override val kind = TransportKind.Sms

    override fun isAvailable(): Boolean = true

    override fun supports(message: OutgoingMessage, policy: RoutingPolicy): Boolean =
        !RoutingRules.needsMms(message, policy, segments(message.text))

    override suspend fun send(message: OutgoingMessage): SendResult = withContext(Dispatchers.IO) {
        var last: Uri? = null
        val subId = Sims.resolve(context, message.subscriptionId)
        for (to in message.recipients) {
            last = sendOne(to, message.text, subId) ?: return@withContext SendResult.Failed(kind, "Impossible d'enregistrer le message")
        }
        SendResult.Queued(kind, last?.toString())
    }

    /** Enregistre le SMS dans la boîte d'envoi puis le confie au réseau. */
    fun sendOne(address: String, text: String, subId: Int): Uri? {
        val report = deliveryReports()
        val v = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, text)
            put(Telephony.Sms.DATE, System.currentTimeMillis())
            put(Telephony.Sms.READ, 1)
            put(Telephony.Sms.SEEN, 1)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_OUTBOX)
            put(Telephony.Sms.SUBSCRIPTION_ID, subId)
            put(Telephony.Sms.STATUS, if (report) Telephony.Sms.STATUS_PENDING else Telephony.Sms.STATUS_NONE)
        }
        val uri = runCatching { context.contentResolver.insert(Telephony.Sms.CONTENT_URI, v) }.getOrNull() ?: return null
        transmit(uri, address, text, subId, report)
        return uri
    }

    /** Envoi (ou nouvel essai) d'un SMS déjà enregistré. */
    fun transmit(uri: Uri, address: String, text: String, subId: Int, report: Boolean = deliveryReports()) {
        val sms = Sims.smsManager(context, subId)
        val id = uri.lastPathSegment?.toLongOrNull() ?: 0L
        val parts = sms.divideMessage(text)
        val sent = ArrayList<PendingIntent>()
        val delivered = ArrayList<PendingIntent?>()
        parts.forEachIndexed { i, _ ->
            sent += statusIntent(SendStatusReceiver.ACTION_SMS_SENT, uri, id, i, parts.size)
            delivered += if (report && i == parts.lastIndex) statusIntent(SendStatusReceiver.ACTION_SMS_DELIVERED, uri, id, i, parts.size) else null
        }
        try {
            if (parts.size <= 1) {
                sms.sendTextMessage(address, null, text, sent.firstOrNull(), delivered.firstOrNull())
            } else {
                sms.sendMultipartTextMessage(address, null, parts, sent, delivered)
            }
        } catch (e: Exception) {
            SendStatusReceiver.markSmsFailed(context, uri, -1)
        }
    }

    private fun statusIntent(action: String, uri: Uri, id: Long, part: Int, total: Int): PendingIntent {
        val intent = Intent(action, uri, context, SendStatusReceiver::class.java)
            .putExtra(SendStatusReceiver.EXTRA_PART, part)
            .putExtra(SendStatusReceiver.EXTRA_TOTAL, total)
        val code = ((id * 31 + part) * 2 + if (action == SendStatusReceiver.ACTION_SMS_SENT) 0 else 1).toInt()
        return PendingIntent.getBroadcast(context, code, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
    }

    companion object {
        /** Nombre de segments SMS (160 caractères GSM, 70 en Unicode). */
        fun segments(text: String): Int = if (text.isEmpty()) 0 else runCatching { SmsMessage.calculateLength(text, false)[0] }.getOrDefault(1)

        /** [segments, caractères restants dans le segment courant]. */
        fun counter(text: String): Pair<Int, Int> = runCatching {
            val r = SmsMessage.calculateLength(text, false)
            r[0] to r[2]
        }.getOrDefault(1 to 0)
    }
}
