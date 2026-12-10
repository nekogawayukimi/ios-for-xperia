package fr.librexperia.phone.telecom

import android.app.KeyguardManager
import android.content.Intent
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import fr.librexperia.phone.ui.incall.InCallActivity

/**
 * Service d'appel de l'app par défaut : Android le lie pendant chaque appel.
 * Il alimente [CallManager] et ouvre l'écran d'appel.
 */
class LibreInCallService : InCallService() {
    override fun onCreate() {
        super.onCreate()
        CallManager.service = this
    }

    override fun onDestroy() {
        if (CallManager.service === this) CallManager.service = null
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        CallManager.add(call)
        val state = call.details.state
        if (state == Call.STATE_RINGING) CallManager.calls.value.firstOrNull { it.call === call }?.let { CallAnnouncer.onIncoming(this, it.id) }
        val locked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        // Appel sortant, ou appel entrant téléphone déverrouillé : écran plein tout de suite.
        // Téléphone verrouillé : la notification plein écran ouvre l'écran (glisser pour répondre).
        if (state != Call.STATE_RINGING || !locked) {
            runCatching {
                startActivity(
                    Intent(this, InCallActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
                )
            }
        }
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        CallManager.remove(call)
    }

    @Deprecated("Remplacé par onCallEndpointChanged en API 34 ; conservé pour Android 12-13.")
    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        @Suppress("DEPRECATION")
        super.onCallAudioStateChanged(audioState)
        CallManager.updateAudio(audioState)
    }
}
