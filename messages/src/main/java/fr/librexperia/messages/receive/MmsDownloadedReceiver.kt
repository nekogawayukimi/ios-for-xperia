package fr.librexperia.messages.receive

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import fr.librexperia.messages.MessagesApp
import fr.librexperia.messages.data.MessagesRepository
import fr.librexperia.messages.mms.MmsMessageType
import fr.librexperia.messages.mms.PduComposer
import fr.librexperia.messages.mms.PduParser
import fr.librexperia.messages.transport.Sims
import kotlinx.coroutines.launch
import java.io.File

/** Fin du téléchargement d'un MMS : lecture de la PDU, enregistrement, notification. */
class MmsDownloadedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val notificationUri = intent.data ?: return
        val file = intent.getStringExtra(EXTRA_FILE)?.let(::File) ?: return
        val subId = intent.getIntExtra(EXTRA_SUB, -1)
        val result = resultCode
        val app = MessagesApp.get(context)
        val pending = goAsync()
        app.scope.launch {
            try {
                val bytes = if (result == Activity.RESULT_OK && file.exists()) file.readBytes() else null
                file.delete()
                val pdu = bytes?.takeIf { it.isNotEmpty() }?.let { runCatching { PduParser.parse(it) }.getOrNull() }
                if (pdu == null || pdu.messageType != MmsMessageType.RETRIEVE_CONF) {
                    app.mmsStore.setNotificationState(notificationUri, MessagesRepository.MMS_ST_FAILED)
                    return@launch
                }
                val participants = app.mmsStore.participantsOf(pdu)
                val threadId = Telephony.Threads.getOrCreateThreadId(context, participants.toSet())
                val uri = app.mmsStore.insertMessage(
                    pdu, Telephony.Mms.MESSAGE_BOX_INBOX, threadId, subId,
                    recipients = pdu.to, from = pdu.from, read = false,
                )
                if (uri != null) app.mmsStore.delete(notificationUri)
                // Confirme la récupération à l'opérateur.
                val tid = intent.getStringExtra(EXTRA_TID) ?: pdu.transactionId
                if (tid != null) sendNotifyResponse(context, tid, subId)
                val text = pdu.parts.filter { it.isText }.joinToString("\n") { it.text }
                app.onIncoming(threadId, text)
            } finally {
                pending.finish()
            }
        }
    }

    private fun sendNotifyResponse(context: Context, transactionId: String, subId: Int) {
        val store = MessagesApp.get(context).mmsStore
        val file = store.pduFile("resp-$transactionId.pdu".replace(Regex("[^A-Za-z0-9._-]"), "_"))
        runCatching {
            file.writeBytes(PduComposer.notifyResponse(transactionId))
            Sims.smsManager(context, subId).sendMultimediaMessage(context, store.shareUri(file), null, null, null)
        }
    }

    companion object {
        const val ACTION = "fr.librexperia.messages.MMS_DOWNLOADED"
        const val EXTRA_FILE = "file"
        const val EXTRA_SUB = "sub"
        const val EXTRA_TID = "tid"
        const val EXTRA_LOCATION = "location"
    }
}
