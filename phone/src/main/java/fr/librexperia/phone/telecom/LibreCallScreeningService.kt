package fr.librexperia.phone.telecom

import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.TelecomManager
import fr.librexperia.phone.PhoneApp
import fr.librexperia.phone.logic.BlockDecision
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Filtre des appels entrants : séries (commence par, contient, plage), liste ARCEP du
 * démarchage, numéros masqués. Les contacts ne sont jamais bloqués. Un appel bloqué ne sonne
 * pas ; s'il faut « garder une trace », il apparaît dans le journal comme appel bloqué.
 */
class LibreCallScreeningService : CallScreeningService() {
    override fun onScreenCall(details: Call.Details) {
        val app = PhoneApp.instance
        if (details.callDirection != Call.Details.DIRECTION_INCOMING) {
            respondToCall(details, CallResponse.Builder().build())
            return
        }
        val hidden = details.handlePresentation != TelecomManager.PRESENTATION_ALLOWED
        val number = if (hidden) null else details.handle?.schemeSpecificPart
        // Android laisse quelques secondes pour répondre : réponse asynchrone, réglages lus en 2 s au plus.
        app.appScope.launch(Dispatchers.IO) {
            var silenceUnknown = false
            val decision = withTimeoutOrNull(2000) {
                val prefs = app.settings.current()
                val isContact = app.contacts.isContactBlocking(number)
                silenceUnknown = prefs.silenceUnknown && !isContact
                prefs.blockConfig.decide(number, isContact)
            } ?: BlockDecision.Allow
            val response = when (decision) {
                // « Silence pour les appels inconnus » : pas de sonnerie, l'appel part sur la messagerie.
                BlockDecision.Allow -> CallResponse.Builder().setSilenceCall(silenceUnknown).build()
                is BlockDecision.Block -> {
                    decision.ruleId?.let { id -> app.settings.incrementRuleCount(id) }
                    CallResponse.Builder()
                        .setDisallowCall(true)
                        .setRejectCall(true)
                        .setSilenceCall(false)
                        .setSkipCallLog(!decision.keepTrace)
                        .setSkipNotification(true)
                        .build()
                }
            }
            respondToCall(details, response)
        }
    }
}
