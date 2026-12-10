package fr.librexperia.clock.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContract
import fr.librexperia.clock.data.Alarm

/** Résultat du sélecteur de sonnerie d'Android : le choix, ou rien si l'utilisateur a annulé. */
data class SoundChoice(val sound: String?)

/**
 * Ouvre le sélecteur de sonneries du téléphone (sonneries d'alarme, « Par défaut » et « Aucune »).
 * Entrée : le son actuel (null = par défaut, [Alarm.SILENT] = aucun).
 */
class PickAlarmSound : ActivityResultContract<String?, SoundChoice?>() {
    override fun createIntent(context: Context, input: String?): Intent {
        val existing: Uri? = when (input) {
            null -> Settings.System.DEFAULT_ALARM_ALERT_URI
            Alarm.SILENT -> null
            else -> Uri.parse(input)
        }
        return Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Sonnerie")
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, Settings.System.DEFAULT_ALARM_ALERT_URI)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existing)
    }

    override fun parseResult(resultCode: Int, intent: Intent?): SoundChoice? {
        if (resultCode != Activity.RESULT_OK || intent == null) return null
        val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
        } else {
            @Suppress("DEPRECATION") intent.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        }
        return when {
            uri == null -> SoundChoice(Alarm.SILENT)
            uri == Settings.System.DEFAULT_ALARM_ALERT_URI || RingtoneManager.isDefault(uri) -> SoundChoice(null)
            else -> SoundChoice(uri.toString())
        }
    }
}

/** Nom lisible d'une sonnerie. */
fun soundName(context: Context, sound: String?): String = when (sound) {
    null -> "Par défaut"
    Alarm.SILENT -> "Aucune"
    else -> runCatching { RingtoneManager.getRingtone(context, Uri.parse(sound))?.getTitle(context) }.getOrNull() ?: "Sonnerie"
}
