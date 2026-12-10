package fr.librexperia.phone.ui.settings

import android.annotation.SuppressLint
import android.telephony.TelephonyManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import fr.librexperia.design.CellGroup
import fr.librexperia.design.CellRow
import fr.librexperia.design.Libre
import fr.librexperia.design.SectionHeader
import fr.librexperia.design.SegmentedControl
import fr.librexperia.phone.PhoneApp
import fr.librexperia.phone.data.PhonePrefs
import fr.librexperia.phone.logic.GsmCodes
import fr.librexperia.phone.logic.GsmCodes.Forward
import fr.librexperia.phone.logic.PhoneNumbers
import fr.librexperia.phone.telecom.CallActions
import fr.librexperia.phone.ui.Nav
import kotlinx.coroutines.launch

/**
 * Renvoi d'appel par SIM (maquette « Téléphone – Renvoi d'appel ») : chaque action envoie le code
 * GSM standard à l'opérateur, dont la réponse est affichée par Android. L'état réel est chez
 * l'opérateur : l'app affiche le dernier numéro envoyé et propose « Vérifier ».
 */
@SuppressLint("MissingPermission")
@Composable
fun ForwardingScreen(prefs: PhonePrefs, nav: Nav) {
    val app = PhoneApp.instance
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lines = remember { CallActions.simLines(context) }
    var simIndex by remember { mutableIntStateOf(0) }
    val line = lines.getOrNull(simIndex)
    val simKey = line?.id ?: "default"
    var editing by remember { mutableStateOf<Forward?>(null) }
    val voicemailNumber = remember {
        runCatching { context.getSystemService(TelephonyManager::class.java).voiceMailNumber }.getOrNull().orEmpty()
    }

    fun describe(kind: Forward): String {
        val target = prefs.forwardTargets["$simKey:${kind.sc}"]
        val where = when {
            target == null -> "non configuré ici"
            voicemailNumber.isNotBlank() && PhoneNumbers.same(target, voicemailNumber) -> "vers la messagerie"
            else -> "vers ${PhoneNumbers.format(target)}"
        }
        val delay = if (kind == Forward.NoReply && target != null) " · après ${prefs.noReplyDelay} s" else ""
        return "$where$delay · code **${kind.sc}*"
    }

    SubScreen("Renvoi d'appel", "Réglages", { nav.pop() }) {
        if (lines.size > 1) {
            SegmentedControl(
                lines.map { "SIM ${it.slot} · ${it.label}" }, simIndex, { simIndex = it },
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
            )
        }
        CellGroup {
            CellRow(Forward.Always.label, subtitle = describe(Forward.Always), showChevron = true, showDivider = false, onClick = { editing = Forward.Always })
        }
        SectionHeader("Renvois conditionnels")
        CellGroup {
            listOf(Forward.Busy, Forward.NoReply, Forward.Unreachable).forEach { k ->
                CellRow(k.label, subtitle = describe(k), showChevron = true, onClick = { editing = k })
            }
            CellRow(
                "Délai avant renvoi",
                value = "${prefs.noReplyDelay} s",
                showDivider = false,
                onClick = {
                    val d = GsmCodes.NO_REPLY_DELAYS
                    scope.launch { app.settings.setNoReplyDelay(d[(d.indexOf(prefs.noReplyDelay) + 1) % d.size]) }
                },
            )
        }
        Footnote("Le nouveau délai s'applique au prochain envoi du renvoi « Si pas de réponse ».")
        SectionHeader("Vérifier l'état auprès de l'opérateur")
        CellGroup {
            CellRow("Toujours (*#21#)", titleColor = Libre.colors.accent, onClick = {
                CallActions.sendServiceCode(context, GsmCodes.queryForward(Forward.Always), line?.handle)
            })
            CellRow("Si occupé (*#67#)", titleColor = Libre.colors.accent, onClick = {
                CallActions.sendServiceCode(context, GsmCodes.queryForward(Forward.Busy), line?.handle)
            })
            CellRow("Si pas de réponse (*#61#)", titleColor = Libre.colors.accent, onClick = {
                CallActions.sendServiceCode(context, GsmCodes.queryForward(Forward.NoReply), line?.handle)
            })
            CellRow("Si injoignable (*#62#)", titleColor = Libre.colors.accent, showDivider = false, onClick = {
                CallActions.sendServiceCode(context, GsmCodes.queryForward(Forward.Unreachable), line?.handle)
            })
        }
        androidx.compose.foundation.layout.Spacer(Modifier.padding(8.dp))
        CellGroup {
            CellRow("Annuler tous les renvois (##002#)", titleColor = Libre.colors.red, showDivider = false, onClick = {
                if (CallActions.sendServiceCode(context, GsmCodes.CANCEL_ALL, line?.handle)) {
                    scope.launch { app.settings.clearForwardTargets(simKey) }
                }
            })
        }
        Footnote("Chaque réglage envoie le code standard à l'opérateur et affiche sa réponse. Si l'opérateur refuse ces codes (certains réseaux VoLTE), utilisez les réglages d'appel d'Android.")
        CellGroup {
            CellRow("Réglages d'appel d'Android", showChevron = true, showDivider = false, onClick = { CallActions.openSystemCallSettings(context) })
        }
    }

    editing?.let { kind ->
        var number by remember(kind) {
            mutableStateOf(prefs.forwardTargets["$simKey:${kind.sc}"] ?: prefs.quickForwardNumber.ifBlank { voicemailNumber })
        }
        AlertDialog(
            onDismissRequest = { editing = null },
            containerColor = Libre.colors.cell,
            title = { Text("Renvoi « ${kind.label} »", style = Libre.type.headline, color = Libre.colors.textPrimary) },
            text = {
                Column {
                    OutlinedTextField(
                        number, { number = it }, label = { Text("Vers le numéro") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth(),
                    )
                    if (voicemailNumber.isNotBlank()) {
                        TextButton(onClick = { number = voicemailNumber }) { Text("Utiliser la messagerie", color = Libre.colors.accent) }
                    }
                    TextButton(onClick = {
                        CallActions.sendServiceCode(context, GsmCodes.disableForward(kind), line?.handle)
                        scope.launch { app.settings.setForwardTarget("$simKey:${kind.sc}", null) }
                        editing = null
                    }) { Text("Désactiver ce renvoi", color = Libre.colors.red) }
                }
            },
            confirmButton = {
                TextButton(enabled = PhoneNumbers.clean(number).isNotEmpty(), onClick = {
                    val code = GsmCodes.enableForward(kind, number, if (kind == Forward.NoReply) prefs.noReplyDelay else null)
                    if (CallActions.sendServiceCode(context, code, line?.handle)) {
                        scope.launch { app.settings.setForwardTarget("$simKey:${kind.sc}", PhoneNumbers.clean(number)) }
                    }
                    editing = null
                }) { Text("Activer", color = Libre.colors.accent) }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Annuler", color = Libre.colors.accent) } },
        )
    }
}
