package fr.librexperia.phone.ui.tabs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.librexperia.design.Libre
import fr.librexperia.design.pressScaleEffect
import fr.librexperia.phone.PhoneApp
import fr.librexperia.phone.data.PhonePrefs
import fr.librexperia.phone.logic.GsmCodes
import fr.librexperia.phone.logic.PhoneNumbers
import fr.librexperia.phone.logic.T9
import fr.librexperia.phone.telecom.CallActions
import fr.librexperia.phone.ui.DialPad
import fr.librexperia.phone.ui.Nav
import fr.librexperia.phone.ui.PhoneIcons
import fr.librexperia.phone.ui.rememberDtmfPlayer

/** Clavier : suggestion de contact, appui long sur 0 (« + ») et sur 1 (messagerie). */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun KeypadTab(
    prefs: PhonePrefs,
    number: String,
    onNumber: (String) -> Unit,
    addCallMode: Boolean,
    nav: Nav,
    onCallPlaced: () -> Unit,
) {
    val context = LocalContext.current
    val app = PhoneApp.instance
    val dtmf = rememberDtmfPlayer(prefs.dtmfTones)
    val candidates by produceState(emptyList<T9.Candidate>()) { value = app.contacts.t9Candidates() }
    val suggestion = remember(number, candidates) { T9.suggest(number, candidates, limit = 1).firstOrNull() }
    val lastDialed by produceState<String?>(null) {
        value = app.callLog.load(limit = 20).firstOrNull { it.kind == fr.librexperia.phone.data.CallKind.Outgoing && !it.hidden }?.number
    }

    fun call() {
        if (number.isBlank()) {
            // Comme sur iOS : touche verte sans numéro = rappel du dernier numéro composé.
            lastDialed?.let { onNumber(it) }
            return
        }
        val ok = if (GsmCodes.isServiceCode(number)) {
            CallActions.sendServiceCode(context, number, simFor(context, prefs))
        } else {
            CallActions.dial(context, number)
            true
        }
        if (ok) {
            onNumber("")
            onCallPlaced()
        }
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().padding(bottom = TabBarClearance),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.End) {
            SettingsButton(nav)
        }
        if (addCallMode) {
            Text("Ajouter un appel", color = Libre.colors.green, style = Libre.type.bodyStrong)
        }
        Spacer(Modifier.weight(1f))
        Text(
            PhoneNumbers.format(number),
            color = Libre.colors.textPrimary,
            fontSize = when {
                number.length > 16 -> 26.sp
                number.length > 12 -> 32.sp
                else -> 38.sp
            },
            fontFamily = Libre.type.body.fontFamily,
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(50.dp)
                .combinedClickable(
                    interactionSource = null, indication = null,
                    onLongClickLabel = "Coller",
                    onLongClick = {
                        val clip = context.getSystemService(android.content.ClipboardManager::class.java)?.primaryClip
                        val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                        val pasted = PhoneNumbers.dialable(text)
                        if (pasted.isNotEmpty()) onNumber(pasted)
                    },
                    onClick = {},
                ),
        )
        Box(Modifier.height(44.dp), contentAlignment = Alignment.Center) {
            when {
                suggestion != null -> Text(
                    "${suggestion.name} · ${PhoneNumbers.format(suggestion.number)}",
                    color = Libre.colors.accent, style = Libre.type.callout,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(CircleShape)
                        .combinedClickable(role = Role.Button, onClick = { onNumber(PhoneNumbers.clean(suggestion.number)) })
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
                number.length >= 3 && !GsmCodes.isServiceCode(number) -> Text(
                    "Ajouter le numéro", color = Libre.colors.accent, style = Libre.type.callout,
                    modifier = Modifier
                        .clip(CircleShape)
                        .combinedClickable(role = Role.Button, onClick = { CallActions.addContact(context, number) })
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        DialPad(
            onKey = { c -> dtmf(c); onNumber(number + c) },
            onLongZero = { onNumber(number + "+") },
            onLongOne = { CallActions.callVoicemail(context, simFor(context, prefs)) },
            // Comme sur iOS : appui long sur * = pause (« , »), sur # = attente (« ; »).
            onLongStar = { onNumber("$number,") },
            onLongHash = { onNumber("$number;") },
        )
        Spacer(Modifier.height(18.dp))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 40.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Spacer(Modifier.size(80.dp))
            val interaction = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .pressScaleEffect(interaction, 0.92f)
                    .size(80.dp)
                    .clip(CircleShape)
                    .background(Libre.colors.green)
                    .combinedClickable(interactionSource = interaction, indication = null, role = Role.Button, onClickLabel = "Appeler", onClick = { call() }),
                contentAlignment = Alignment.Center,
            ) {
                Icon(PhoneIcons.Handset, "Appeler", tint = Color.White, modifier = Modifier.size(34.dp))
            }
            Box(Modifier.size(80.dp), contentAlignment = Alignment.Center) {
                if (number.isNotEmpty()) {
                    Box(
                        Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .combinedClickable(
                                role = Role.Button,
                                onClickLabel = "Effacer",
                                onLongClick = { onNumber("") },
                                onClick = { onNumber(number.dropLast(1)) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(PhoneIcons.Delete, "Effacer", tint = Libre.colors.textSecondary, modifier = Modifier.size(30.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

/** SIM imposée par les réglages, ou null pour laisser Android demander. */
fun simFor(context: android.content.Context, prefs: PhonePrefs): android.telecom.PhoneAccountHandle? {
    if (prefs.defaultSim.isBlank()) return null
    return CallActions.simLines(context).firstOrNull { it.id == prefs.defaultSim }?.handle
}
