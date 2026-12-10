package fr.librexperia.phone.ui.incall

import android.telecom.CallAudioState
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.librexperia.design.GlassStyle
import fr.librexperia.design.Libre
import fr.librexperia.design.SegmentedControl
import fr.librexperia.design.glass
import fr.librexperia.phone.PhoneApp
import fr.librexperia.phone.data.PhonePrefs
import fr.librexperia.phone.data.TransferMode
import fr.librexperia.phone.logic.PhoneNumbers
import fr.librexperia.phone.logic.T9
import fr.librexperia.phone.telecom.AudioUi
import fr.librexperia.phone.telecom.CallManager
import fr.librexperia.phone.telecom.CallUi
import fr.librexperia.phone.ui.Avatar
import fr.librexperia.phone.ui.DialPad
import fr.librexperia.phone.ui.InCallBackground
import fr.librexperia.phone.ui.PhoneIcons
import fr.librexperia.phone.ui.RoundCallButton

private val GlassKey = Color.White.copy(alpha = 0.16f)

/** Plein écran par-dessus l'appel, avec fond d'appel. */
@Composable
private fun InCallPanel(onClose: () -> Unit, content: @Composable () -> Unit) {
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize().background(InCallBackground).clickableNoRipple { }) { content() }
}

@Composable
private fun PanelTopBar(title: String, onClose: () -> Unit, closeLabel: String = "Fermer") {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(closeLabel, color = Color.White, style = Libre.type.body, modifier = Modifier.clickableNoRipple(onClose).padding(6.dp))
        Text(title, color = Color.White, style = Libre.type.headline, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        Spacer(Modifier.size(64.dp, 1.dp))
    }
}

// ---------------------------------------------------------------- Clavier DTMF

@Composable
fun DtmfOverlay(call: CallUi, onClose: () -> Unit) {
    var typed by remember { mutableStateOf("") }
    InCallPanel(onClose) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(40.dp))
            Text(
                typed.ifEmpty { call.title }, color = Color.White, fontSize = if (typed.isEmpty()) 22.sp else 34.sp,
                fontFamily = Libre.type.body.fontFamily, maxLines = 1, modifier = Modifier.padding(horizontal = 24.dp),
            )
            Spacer(Modifier.weight(1f))
            DialPad(
                onKey = { c -> typed += c; CallManager.playDtmf(call.id, c) },
                onLongZero = null,
                keyColor = GlassKey,
                textColor = Color.White,
            )
            Spacer(Modifier.height(28.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 40.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.size(80.dp))
                RoundCallButton(PhoneIcons.HangUp, "Raccrocher", size = 76.dp, background = Color(0xFFEB3B3B), onClick = { CallManager.hangup(call.id) })
                Text("Masquer", color = Color.White, style = Libre.type.bodyStrong, modifier = Modifier.clickableNoRipple(onClose).padding(8.dp))
            }
        }
    }
}

// ---------------------------------------------------------------- Transfert d'un appel décroché

@Composable
fun TransferSheet(call: CallUi, prefs: PhonePrefs, onClose: () -> Unit) {
    val context = LocalContext.current
    var typed by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(prefs.transferMode) }
    val candidates by produceState(emptyList<T9.Candidate>()) { value = PhoneApp.instance.contacts.t9Candidates() }
    val suggestions = remember(typed, candidates) { T9.suggest(typed, candidates, limit = 2) }
    val supported = if (mode == TransferMode.Direct) call.canTransfer else call.canConsultTransfer
    val fromSuggestion = remember { mutableStateOf<T9.Candidate?>(null) }

    InCallPanel(onClose) {
        Column(Modifier.fillMaxSize().navigationBarsPadding()) {
            PanelTopBar("Transférer l'appel", onClose, closeLabel = "Annuler")
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Avatar(call.name, call.photoUri, 32.dp)
                    Text("${call.title} · en cours ${rememberElapsed(call.connectTime)}", color = Color.White.copy(alpha = 0.85f), style = Libre.type.callout)
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    PhoneNumbers.format(typed).ifEmpty { "Numéro" },
                    color = if (typed.isEmpty()) Color.White.copy(alpha = 0.4f) else Color.White,
                    fontSize = 32.sp, fontFamily = Libre.type.body.fontFamily, maxLines = 1,
                )
                Spacer(Modifier.height(10.dp))
                SegmentedControl(
                    listOf("Transfert direct", "Parler d'abord"),
                    if (mode == TransferMode.Direct) 0 else 1,
                    { mode = if (it == 0) TransferMode.Direct else TransferMode.TalkFirst },
                    Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                val rows = buildList {
                    suggestions.forEach { add(Triple(it.name, it.number, it)) }
                    if (prefs.quickForwardNumber.isNotBlank()) add(Triple("Numéro de renvoi rapide", prefs.quickForwardNumber, null))
                }
                rows.forEach { (title, number, cand) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White.copy(alpha = 0.10f))
                            .clickableNoRipple { typed = PhoneNumbers.clean(number); fromSuggestion.value = cand }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(title, color = Color.White, style = Libre.type.bodyStrong)
                            Text(PhoneNumbers.format(number), color = Color.White.copy(alpha = 0.7f), style = Libre.type.footnote)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                DialPad(
                    onKey = { c -> typed += c },
                    keySize = 68.dp, gap = 12.dp,
                    keyColor = GlassKey, textColor = Color.White,
                )
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Effacer", color = Color.White, style = Libre.type.body,
                        modifier = Modifier.clickableNoRipple { typed = typed.dropLast(1) }.padding(8.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    Box(
                        Modifier
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(26.dp))
                            .background(if (supported && typed.isNotBlank()) Color(0xFF34C77B) else Color.White.copy(alpha = 0.15f))
                            .clickableNoRipple {
                                if (!supported) {
                                    Toast.makeText(context, "L'opérateur n'accepte pas le transfert d'appel", Toast.LENGTH_LONG).show()
                                    return@clickableNoRipple
                                }
                                if (typed.isBlank()) return@clickableNoRipple
                                when (mode) {
                                    TransferMode.Direct -> if (!CallManager.transferDirect(call.id, typed)) {
                                        Toast.makeText(context, "Transfert impossible", Toast.LENGTH_SHORT).show()
                                    }
                                    TransferMode.TalkFirst -> CallManager.startConsultTransfer(call.id, typed, call.accountHandle)
                                }
                                onClose()
                            }
                            .padding(horizontal = 28.dp, vertical = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Transférer", color = Color.White, style = Libre.type.bodyStrong)
                    }
                }
                if (!supported) {
                    Text(
                        "Disponible si l'opérateur accepte le transfert d'appel (VoLTE). Votre opérateur ne l'indique pas pour cet appel.",
                        color = Color.White.copy(alpha = 0.7f), style = Libre.type.footnote, textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Sortie audio

@Composable
fun AudioRouteSheet(audio: AudioUi, onClose: () -> Unit) {
    InCallPanel(onClose) {
        Column(Modifier.fillMaxSize()) {
            PanelTopBar("Sortie audio", onClose)
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val routes = listOf(
                    Triple(CallAudioState.ROUTE_EARPIECE, "Écouteur du téléphone", PhoneIcons.Earpiece),
                    Triple(CallAudioState.ROUTE_WIRED_HEADSET, "Casque filaire", PhoneIcons.Earpiece),
                    Triple(CallAudioState.ROUTE_SPEAKER, "Haut-parleur", PhoneIcons.Speaker),
                    Triple(CallAudioState.ROUTE_BLUETOOTH, "Bluetooth", PhoneIcons.Bluetooth),
                ).filter { (r, _, _) -> (audio.supported and r) != 0 }
                routes.forEach { (route, label, icon) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .glass(RoundedCornerShape(20.dp), GlassStyle.onWallpaper(if (audio.route == route) 0.3f else 0.12f))
                            .clickableNoRipple { CallManager.setRoute(route); onClose() }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Icon(icon, null, tint = Color.White, modifier = Modifier.size(24.dp))
                        Text(label, color = Color.White, style = Libre.type.body, modifier = Modifier.weight(1f))
                        if (audio.route == route) Icon(fr.librexperia.design.LibreIcons.Check, null, tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Réponses par message

@Composable
fun QuickRepliesSheet(call: CallUi, replies: List<String>, onClose: () -> Unit) {
    val context = LocalContext.current
    InCallPanel(onClose) {
        Column(Modifier.fillMaxSize()) {
            PanelTopBar("Répondre par message", onClose, closeLabel = "Annuler")
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                (replies + "Personnalisé…").forEachIndexed { i, text ->
                    val custom = i == replies.size
                    Text(
                        text,
                        color = Color.White,
                        style = Libre.type.body.copy(fontWeight = if (custom) FontWeight.SemiBold else FontWeight.Normal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .glass(RoundedCornerShape(20.dp), GlassStyle.onWallpaper(0.12f))
                            .clickableNoRipple {
                                val number = call.number
                                if (custom) {
                                    CallManager.reject(call.id)
                                    if (number != null) fr.librexperia.phone.telecom.CallActions.openSms(context, number)
                                } else {
                                    CallManager.reject(call.id, text)
                                }
                                onClose()
                            }
                            .padding(16.dp),
                    )
                }
            }
        }
    }
}
