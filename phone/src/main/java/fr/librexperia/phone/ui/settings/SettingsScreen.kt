package fr.librexperia.phone.ui.settings

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Text
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import fr.librexperia.design.CellGroup
import fr.librexperia.design.CellRow
import fr.librexperia.design.IconTile
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.LibreSwitch
import fr.librexperia.design.SectionHeader
import fr.librexperia.design.ThemeMode
import fr.librexperia.phone.PhoneApp
import fr.librexperia.phone.data.PhonePrefs
import fr.librexperia.phone.logic.GsmCodes
import fr.librexperia.phone.logic.PhoneNumbers
import fr.librexperia.phone.telecom.CallActions
import fr.librexperia.phone.ui.Nav
import fr.librexperia.phone.ui.PhoneIcons
import fr.librexperia.phone.ui.Route
import kotlinx.coroutines.launch

/** Réglages de l'app Téléphone (maquette « Téléphone – Réglages »). */
@Composable
fun SettingsScreen(prefs: PhonePrefs, nav: Nav, isScreening: Boolean, onRequestScreening: () -> Unit) {
    val app = PhoneApp.instance
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editQuick by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    val lines = remember { CallActions.simLines(context) }
    val ringtoneName by produceState("", tick) {
        value = runCatching {
            val uri = RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE)
            RingtoneManager.getRingtone(context, uri)?.getTitle(context) ?: "Aucune"
        }.getOrDefault("")
    }
    val ringtonePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        @Suppress("DEPRECATION")
        val uri = res.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        if (Settings.System.canWrite(context)) {
            RingtoneManager.setActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE, uri)
            tick++
        } else {
            Toast.makeText(context, "Autorisez « Modifier les paramètres système » pour changer la sonnerie", Toast.LENGTH_LONG).show()
            context.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}")))
        }
    }

    SubScreen("Réglages", "Téléphone", { nav.pop() }) {
        SectionHeader("Blocage")
        CellGroup {
            CellRow(
                "Numéros bloqués",
                leading = { IconTile(PhoneIcons.Block, Libre.colors.red) },
                value = "${prefs.rules.size + (if (prefs.blockArcep) 1 else 0)} règles",
                showChevron = true,
                onClick = { nav.push(Route.Blocking) },
            )
            CellRow(
                "Filtrer le démarchage",
                subtitle = "Préfixes réservés par l'ARCEP",
                leading = { IconTile(LibreIcons.Lock, Libre.colors.orange) },
                trailing = { LibreSwitch(prefs.blockArcep, { scope.launch { app.settings.setBlockArcep(it) } }) },
                showDivider = false,
            )
        }
        if (!isScreening) {
            Footnote("Le filtrage par séries nécessite le rôle « Filtrage des appels ».")
            CellGroup { CellRow("Activer le filtrage des appels", titleColor = Libre.colors.accent, showDivider = false, onClick = onRequestScreening) }
        }

        SectionHeader("Appels")
        CellGroup {
            CellRow(
                "Double appel",
                subtitle = "Service opérateur (code *43#)",
                leading = { IconTile(PhoneIcons.Swap, Libre.colors.green) },
                trailing = {
                    Text(
                        "Activer", color = Libre.colors.accent, style = Libre.type.bodyStrong,
                        modifier = Modifier.clickable { CallActions.sendServiceCode(context, GsmCodes.CALL_WAITING_ON) }.padding(6.dp),
                    )
                },
                onClick = { CallActions.sendServiceCode(context, GsmCodes.CALL_WAITING_QUERY) },
            )
            CellRow(
                "Renvoi d'appel",
                leading = { IconTile(PhoneIcons.Forward, Libre.colors.accent) },
                showChevron = true,
                onClick = { nav.push(Route.Forwarding) },
            )
            CellRow(
                "Numéro de renvoi rapide",
                subtitle = "Bouton « Renvoyer » des appels entrants",
                leading = { IconTile(PhoneIcons.Transfer, Libre.colors.accent) },
                value = prefs.quickForwardNumber.takeIf { it.isNotBlank() }?.let { PhoneNumbers.format(it) } ?: "Choisir",
                onClick = { editQuick = true },
            )
            CellRow(
                "SIM par défaut pour appeler",
                leading = { IconTile(PhoneIcons.Sim, Color.Gray) },
                value = lines.firstOrNull { it.id == prefs.defaultSim }?.let { "SIM ${it.slot}" } ?: "Demander",
                onClick = {
                    // Fait défiler : Demander → SIM 1 → SIM 2 → Demander.
                    val ids = listOf("") + lines.map { it.id }
                    val next = ids[(ids.indexOf(prefs.defaultSim).coerceAtLeast(0) + 1) % ids.size]
                    scope.launch { app.settings.setDefaultSim(next) }
                },
            )
            CellRow(
                "Réponses par message",
                leading = { IconTile(PhoneIcons.Message, Libre.colors.green) },
                value = prefs.quickReplies.size.toString(),
                showChevron = true,
                showDivider = false,
                onClick = { nav.push(Route.QuickReplies) },
            )
        }

        SectionHeader("Sons")
        CellGroup {
            CellRow(
                "Sonnerie",
                leading = { IconTile(PhoneIcons.Bell, Libre.colors.red) },
                value = ringtoneName,
                showChevron = true,
                onClick = {
                    val current = RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE)
                    ringtonePicker.launch(
                        Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, current)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Sonnerie"),
                    )
                },
            )
            CellRow(
                "Sonneries par contact",
                leading = { IconTile(PhoneIcons.Contacts, Libre.colors.orange) },
                showChevron = true,
                onClick = { nav.push(Route.Ringtones) },
            )
            CellRow(
                "Vibration",
                leading = { IconTile(PhoneIcons.Bell, Color.Gray) },
                showChevron = true,
                onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) } },
            )
            CellRow(
                "Tonalité des touches",
                leading = { IconTile(PhoneIcons.Keypad, Color.Gray) },
                trailing = { LibreSwitch(prefs.dtmfTones, { scope.launch { app.settings.setDtmfTones(it) } }) },
                showDivider = false,
            )
        }
        SectionHeader("Tonalité d'attente pour vos correspondants")
        CellGroup {
            CellRow(
                "Opérateur",
                subtitle = "Ce que vos correspondants entendent avant que vous décrochiez : fournie par l'opérateur, pas par le téléphone",
                showDivider = false,
            )
        }

        SectionHeader("Accessibilité et confidentialité")
        CellGroup {
            CellRow(
                "Annoncer les appels",
                subtitle = "Le nom de l'appelant est lu à voix haute",
                value = when (prefs.announceCalls) { "always" -> "Toujours"; "headphones" -> "Casque seulement"; else -> "Jamais" },
                onClick = {
                    val o = listOf("off", "headphones", "always")
                    scope.launch { app.settings.setAnnounceCalls(o[(o.indexOf(prefs.announceCalls) + 1) % o.size]) }
                },
            )
            CellRow(
                "Réponse automatique",
                value = if (prefs.autoAnswerSeconds == 0) "Désactivée" else "Après ${prefs.autoAnswerSeconds} s",
                onClick = {
                    val o = listOf(0, 3, 5, 10, 15)
                    scope.launch { app.settings.setAutoAnswer(o[(o.indexOf(prefs.autoAnswerSeconds) + 1) % o.size]) }
                },
            )
            CellRow(
                "Silence pour les appels inconnus",
                subtitle = "Pas de sonnerie pour les numéros absents de vos contacts : ils vont sur la messagerie et restent dans Récents",
                trailing = { LibreSwitch(prefs.silenceUnknown, { scope.launch { app.settings.setSilenceUnknown(it) } }) },
            )
            CellRow(
                "Masquer mon numéro",
                subtitle = "Ajoute #31# devant les numéros composés (sauf urgences)",
                trailing = { LibreSwitch(prefs.hideMyNumber, { scope.launch { app.settings.setHideMyNumber(it) } }) },
            )
            CellRow(
                "État de la présentation du numéro",
                subtitle = "Demande à l'opérateur (code *#31#)",
                titleColor = Libre.colors.accent,
                onClick = { CallActions.sendServiceCode(context, GsmCodes.CLIR_QUERY) },
            )
            CellRow(
                "RTT, ATS et appareils auditifs",
                subtitle = "Réglages d'accessibilité des appels d'Android",
                showChevron = true,
                onClick = {
                    runCatching { context.startActivity(Intent(android.telecom.TelecomManager.ACTION_SHOW_CALL_ACCESSIBILITY_SETTINGS)) }
                        .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } }
                },
            )
            CellRow(
                "Messagerie vocale de l'opérateur",
                subtitle = "Numéro du répondeur, notifications",
                showChevron = true,
                showDivider = false,
                onClick = {
                    runCatching { context.startActivity(Intent(android.telephony.TelephonyManager.ACTION_CONFIGURE_VOICEMAIL)) }
                        .onFailure { CallActions.openSystemCallSettings(context) }
                },
            )
        }

        SectionHeader("Affichage")
        CellGroup {
            CellRow(
                "Mode sombre",
                leading = { IconTile(LibreIcons.Moon, Color(0xFF5856D6)) },
                trailing = {
                    LibreSwitch(prefs.themeMode != ThemeMode.Light, { dark ->
                        scope.launch { app.settings.setTheme(if (dark) ThemeMode.Dark else ThemeMode.Light) }
                    })
                },
                showDivider = false,
            )
        }
        SectionHeader("Rappels")
        CellGroup {
            CellRow(
                "« Me rappeler » après",
                value = if (prefs.callbackReminderMinutes >= 60) "${prefs.callbackReminderMinutes / 60} h" else "${prefs.callbackReminderMinutes} min",
                showDivider = false,
                onClick = {
                    val options = listOf(15, 30, 60, 120)
                    val next = options[(options.indexOf(prefs.callbackReminderMinutes) + 1) % options.size]
                    scope.launch { app.settings.setCallbackMinutes(next) }
                },
            )
        }
        Spacer(Modifier.height(8.dp))
        CellGroup {
            CellRow("Réglages d'appel d'Android", subtitle = "Appels Wi-Fi, VoLTE, interdiction d'appels", showChevron = true, showDivider = false, onClick = { CallActions.openSystemCallSettings(context) })
        }
    }

    if (editQuick) {
        NumberDialog(
            title = "Numéro de renvoi rapide",
            message = "Le bouton « Renvoyer » des appels entrants transfère l'appel vers ce numéro.",
            initial = prefs.quickForwardNumber,
            onDismiss = { editQuick = false },
            onConfirm = { n -> scope.launch { app.settings.setQuickForward(n) }; editQuick = false },
        )
    }
}

