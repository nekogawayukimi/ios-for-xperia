package fr.librexperia.phone.telecom

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import fr.librexperia.phone.PhoneApp
import fr.librexperia.phone.logic.PhoneNumbers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Accessibilité des appels entrants : annonce vocale du nom de l'appelant (toujours, ou
 * seulement avec un casque) et réponse automatique après quelques secondes.
 */
object CallAnnouncer {
    private var tts: TextToSpeech? = null

    fun onIncoming(context: Context, callId: String) {
        val app = PhoneApp.instance
        app.appScope.launch {
            val prefs = app.settings.current()
            if (prefs.announceCalls != "off" && (prefs.announceCalls == "always" || headphonesConnected(context))) {
                delay(1200)
                val c = CallManager.find(callId)
                if (c != null && c.isRinging) speak(context, announcement(c))
            }
            if (prefs.autoAnswerSeconds > 0) {
                delay(prefs.autoAnswerSeconds * 1000L)
                val c = CallManager.find(callId)
                val others = CallManager.calls.value.any { it.id != callId && !it.isEnded }
                if (c != null && c.isRinging && !others) CallManager.answer(callId)
            }
        }
    }

    private fun announcement(c: CallUi): String = when {
        !c.name.isNullOrBlank() -> "Appel de ${c.name}"
        c.number.isNullOrBlank() -> "Appel d'un numéro masqué"
        else -> "Appel du " + PhoneNumbers.format(c.number).replace(" ", ", ")
    }

    private fun headphonesConnected(context: Context): Boolean {
        val am = context.getSystemService(AudioManager::class.java) ?: return false
        return am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
            it.type in setOf(
                AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_BLE_HEADSET,
            )
        }
    }

    private fun speak(context: Context, text: String) {
        val existing = tts
        if (existing != null) {
            existing.speak(text, TextToSpeech.QUEUE_FLUSH, null, "call")
            return
        }
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.language = Locale.FRANCE
                engine?.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                tts = engine
                engine?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "call")
            }
        }
    }

    fun stop() {
        runCatching { tts?.stop() }
    }
}
