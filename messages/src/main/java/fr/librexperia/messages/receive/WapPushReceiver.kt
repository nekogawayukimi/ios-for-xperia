package fr.librexperia.messages.receive

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.telephony.SubscriptionManager
import fr.librexperia.messages.MessagesApp
import fr.librexperia.messages.mms.MmsMessageType
import fr.librexperia.messages.mms.PduParser
import kotlinx.coroutines.launch

/** Avis de MMS : on l'enregistre, puis on lance le téléchargement. */
class WapPushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION) return
        val data = intent.getByteArrayExtra("data") ?: return
        val subId = intent.getIntExtra(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX, intent.getIntExtra("subscription", -1))
        val app = MessagesApp.get(context)
        val pending = goAsync()
        app.scope.launch {
            try {
                val pdu = runCatching { PduParser.parse(data) }.getOrNull() ?: return@launch
                when (pdu.messageType) {
                    MmsMessageType.NOTIFICATION_IND -> {
                        val location = pdu.contentLocation ?: return@launch
                        val from = pdu.from
                        if (from != null && app.repository.isBlocked(from)) return@launch
                        if (app.mmsStore.notificationExists(location)) return@launch
                        val uri = app.mmsStore.insertNotification(pdu, subId) ?: return@launch
                        app.downloader.download(uri, location, pdu.transactionId, subId)
                    }
                    // Accusés de réception de MMS : rien à afficher en v1.
                    else -> Unit
                }
            } finally {
                pending.finish()
            }
        }
    }
}
