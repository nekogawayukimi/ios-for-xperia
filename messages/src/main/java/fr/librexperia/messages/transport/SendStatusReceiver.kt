package fr.librexperia.messages.transport

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SmsMessage
import fr.librexperia.messages.MessagesApp
import fr.librexperia.messages.mms.MmsPdu
import fr.librexperia.messages.mms.PduParser
import java.io.File

/** Résultats d'envoi des SMS et MMS, et accusés de réception. */
class SendStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val uri = intent.data ?: return
        when (intent.action) {
            ACTION_SMS_SENT -> onSmsSent(context, uri, resultCode, intent)
            ACTION_SMS_DELIVERED -> onSmsDelivered(context, uri, intent)
            ACTION_MMS_SENT -> onMmsSent(context, uri, resultCode, intent)
        }
    }

    private fun onSmsSent(context: Context, uri: Uri, result: Int, intent: Intent) {
        val cr = context.contentResolver
        if (result == Activity.RESULT_OK) {
            val part = intent.getIntExtra(EXTRA_PART, 0)
            val total = intent.getIntExtra(EXTRA_TOTAL, 1)
            if (part == total - 1 || total <= 1) {
                val v = ContentValues().apply { put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_SENT) }
                runCatching { cr.update(uri, v, "${Telephony.Sms.TYPE} != ?", arrayOf(Telephony.Sms.MESSAGE_TYPE_FAILED.toString())) }
            }
        } else {
            markSmsFailed(context, uri, result)
            MessagesApp.get(context).notifier.notifyFailure(uri)
        }
    }

    private fun onSmsDelivered(context: Context, uri: Uri, intent: Intent) {
        val pdu = intent.getByteArrayExtra("pdu") ?: return
        val format = intent.getStringExtra("format")
        val status = runCatching { SmsMessage.createFromPdu(pdu, format).status }.getOrDefault(0)
        // TP-Status : 0x00..0x1F réussi, 0x20..0x3F en attente, au-delà échec.
        val value = when {
            status < 0x20 -> Telephony.Sms.STATUS_COMPLETE
            status < 0x40 -> Telephony.Sms.STATUS_PENDING
            else -> Telephony.Sms.STATUS_FAILED
        }
        runCatching { context.contentResolver.update(uri, ContentValues().apply { put(Telephony.Sms.STATUS, value) }, null, null) }
    }

    private fun onMmsSent(context: Context, uri: Uri, result: Int, intent: Intent) {
        intent.getStringExtra(EXTRA_FILE)?.let { runCatching { File(it).delete() } }
        val store = MessagesApp.get(context).mmsStore
        val conf = intent.getByteArrayExtra(SmsManager.EXTRA_MMS_DATA)?.let { runCatching { PduParser.parse(it) }.getOrNull() }
        val accepted = result == Activity.RESULT_OK && (conf?.responseStatus == null || conf.responseStatus == MmsPdu.RESPONSE_STATUS_OK)
        if (accepted) {
            store.moveToBox(uri, Telephony.Mms.MESSAGE_BOX_SENT, conf?.messageId)
        } else {
            store.moveToBox(uri, Telephony.Mms.MESSAGE_BOX_FAILED)
            MessagesApp.get(context).notifier.notifyFailure(uri)
        }
    }

    companion object {
        const val ACTION_SMS_SENT = "fr.librexperia.messages.SMS_SENT"
        const val ACTION_SMS_DELIVERED = "fr.librexperia.messages.SMS_DELIVERED"
        const val ACTION_MMS_SENT = "fr.librexperia.messages.MMS_SENT"
        const val EXTRA_PART = "part"
        const val EXTRA_TOTAL = "total"
        const val EXTRA_FILE = "file"

        fun markSmsFailed(context: Context, uri: Uri, error: Int) {
            val v = ContentValues().apply {
                put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_FAILED)
                put(Telephony.Sms.ERROR_CODE, error)
            }
            runCatching { context.contentResolver.update(uri, v, null, null) }
        }
    }
}
