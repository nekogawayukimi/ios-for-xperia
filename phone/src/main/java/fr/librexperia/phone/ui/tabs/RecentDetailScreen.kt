package fr.librexperia.phone.ui.tabs

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.librexperia.design.CellGroup
import fr.librexperia.design.CellRow
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.phone.PhoneApp
import fr.librexperia.phone.data.CallKind
import fr.librexperia.phone.data.RecentGroup
import fr.librexperia.phone.logic.PhoneNumbers
import fr.librexperia.phone.telecom.CallActions
import fr.librexperia.phone.ui.ActionTile
import fr.librexperia.phone.ui.Avatar
import fr.librexperia.phone.ui.Nav
import fr.librexperia.phone.ui.PhoneIcons
import kotlinx.coroutines.launch

/** Détail d'une ligne des Récents (bouton « i ») : historique, actions, blocage. */
@Composable
fun RecentDetailScreen(group: RecentGroup, nav: Nav) {
    val app = PhoneApp.instance
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val e = group.first
    val match by produceState<fr.librexperia.phone.data.ContactMatch?>(null, e.number) {
        value = if (e.hidden) null else app.contacts.lookup(e.number)
    }
    var blocked by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(e.number) { blocked = !e.hidden && app.blocked.isBlocked(e.number) }
    val name = match?.name ?: e.cachedName ?: if (e.hidden) "Numéro masqué" else PhoneNumbers.format(e.number)

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            CellRowBack("Récents") { nav.pop() }
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Avatar(if (e.hidden) null else name, match?.photoUri, 96.dp)
            Spacer(Modifier.height(12.dp))
            Text(name, color = Libre.colors.textPrimary, fontSize = 28.sp, fontFamily = Libre.type.body.fontFamily, textAlign = TextAlign.Center)
        }
        if (!e.hidden) {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionTile(PhoneIcons.Message, "message", { CallActions.openSms(context, e.number) }, Modifier.weight(1f))
                ActionTile(PhoneIcons.Handset, "appel", { CallActions.placeCall(context, e.number) }, Modifier.weight(1f))
                if (match != null) {
                    ActionTile(PhoneIcons.Contacts, "fiche", { match?.let { CallActions.openContact(context, it.contactUri) } }, Modifier.weight(1f))
                } else {
                    ActionTile(LibreIcons.Plus, "ajouter", { CallActions.addContact(context, e.number) }, Modifier.weight(1f))
                }
            }
        }
        fr.librexperia.design.SectionHeader(fullDate(e.date))
        CellGroup {
            group.entries.forEachIndexed { i, c ->
                val kind = when (c.kind) {
                    CallKind.Incoming -> "Appel entrant"
                    CallKind.Outgoing -> "Appel sortant"
                    CallKind.Missed -> "Appel manqué"
                    CallKind.Rejected -> "Appel refusé"
                    CallKind.Blocked -> "Appel bloqué"
                    else -> "Appel"
                }
                CellRow(
                    title = kind,
                    subtitle = durationText(c.durationSec).ifEmpty { null },
                    value = timeOf(c.date),
                    titleColor = if (c.kind == CallKind.Missed) Libre.colors.red else Libre.colors.textPrimary,
                    showDivider = i < group.entries.lastIndex,
                )
            }
        }
        if (!e.hidden) {
            Spacer(Modifier.height(16.dp))
            CellGroup {
                CellRow(title = PhoneNumbers.format(e.number), subtitle = match?.label ?: "numéro", showDivider = false)
            }
            Spacer(Modifier.height(16.dp))
            CellGroup {
                CellRow(
                    title = if (blocked) "Débloquer ce numéro" else "Bloquer ce numéro",
                    titleColor = Libre.colors.red,
                    showDivider = false,
                    onClick = {
                        scope.launch {
                            val ok = if (blocked) app.blocked.unblock(e.number) else app.blocked.block(e.number)
                            if (ok) blocked = !blocked
                            else Toast.makeText(context, "Définissez Téléphone comme app d'appel par défaut pour bloquer", Toast.LENGTH_LONG).show()
                        }
                    },
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        CellGroup {
            CellRow(title = "Supprimer de l'historique", titleColor = Libre.colors.red, showDivider = false, onClick = {
                scope.launch {
                    app.callLog.delete(group.entries.map { it.id })
                    nav.pop()
                }
            })
        }
        Spacer(Modifier.height(40.dp))
    }
}

/** Bouton retour « < Titre » en tête des écrans empilés. */
@Composable
fun CellRowBack(label: String, onBack: () -> Unit) {
    Row(
        Modifier
            .clickableNoIndication(onBack)
            .padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Icon(LibreIcons.ChevronLeft, "Retour", tint = Libre.colors.accent, modifier = Modifier.padding(end = 2.dp))
        Text(label, color = Libre.colors.accent, style = Libre.type.body)
    }
}

fun Modifier.clickableNoIndication(onClick: () -> Unit): Modifier =
    this.clickable(interactionSource = null, indication = null, onClick = onClick)
