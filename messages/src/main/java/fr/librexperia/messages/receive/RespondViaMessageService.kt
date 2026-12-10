package fr.librexperia.messages.receive

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import fr.librexperia.messages.MessagesApp
import fr.librexperia.messages.transport.OutgoingMessage
import kotlinx.coroutines.launch

/** « Répondre par message » quand on refuse un appel. */
class RespondViaMessageService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action != TelephonyManager.ACTION_RESPOND_VIA_MESSAGE) { stopSelf(startId); return START_NOT_STICKY }
        val recipients = recipientsOf(intent.data?.schemeSpecificPart)
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)
        val subId = intent.getIntExtra(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX, -1)
        if (recipients.isEmpty() || text.isNullOrBlank()) { stopSelf(startId); return START_NOT_STICKY }
        val app = MessagesApp.get(this)
        app.scope.launch {
            try {
                app.sendSmsOnly(OutgoingMessage(recipients, text, subscriptionId = subId))
            } finally {
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }

    companion object {
        fun recipientsOf(ssp: String?): List<String> =
            ssp?.substringBefore('?')?.split(',', ';')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
    }
}
