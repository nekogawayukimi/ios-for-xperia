package fr.librexperia.messages.receive

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.telephony.SubscriptionManager
import fr.librexperia.messages.MessagesApp
import kotlinx.coroutines.launch

/** SMS reçu : enregistrement dans la boîte de réception puis notification. */
class SmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        val parts = runCatching { Telephony.Sms.Intents.getMessagesFromIntent(intent) }.getOrNull()?.filterNotNull().orEmpty()
        if (parts.isEmpty()) return
        val first = parts.first()
        val address = first.displayOriginatingAddress ?: first.originatingAddress ?: return
        val body = parts.joinToString("") { it.displayMessageBody ?: it.messageBody ?: "" }
        val subId = intent.getIntExtra(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX, intent.getIntExtra("subscription", -1))
        val app = MessagesApp.get(context)
        val pending = goAsync()
        app.scope.launch {
            try {
                if (app.repository.isBlocked(address)) return@launch
                val uri = app.repository.insertIncomingSms(address, body, first.timestampMillis, subId, first.serviceCenterAddress, first.protocolIdentifier)
                val threadId = uri?.let { app.repository.threadIdOf(it) }
                app.onIncoming(threadId, body)
            } finally {
                pending.finish()
            }
        }
    }
}
