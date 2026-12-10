package fr.librexperia.phone.ui.tabs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.librexperia.design.Libre
import fr.librexperia.design.SegmentedControl
import fr.librexperia.phone.PhoneApp
import fr.librexperia.phone.data.CallKind
import fr.librexperia.phone.data.ContactMatch
import fr.librexperia.phone.data.RecentGroup
import fr.librexperia.phone.logic.PhoneNumbers
import fr.librexperia.phone.telecom.CallActions
import fr.librexperia.phone.ui.Avatar
import fr.librexperia.phone.ui.Nav
import fr.librexperia.phone.ui.PhoneIcons
import fr.librexperia.phone.ui.Route
import fr.librexperia.phone.ui.SmallRoundIcon
import kotlinx.coroutines.launch

@Composable
fun RecentsTab(refreshTick: Int, nav: Nav, onMissedCount: (Int) -> Unit) {
    val app = PhoneApp.instance
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var filter by remember { mutableIntStateOf(0) }
    var groups by remember { mutableStateOf<List<RecentGroup>?>(null) }
    val contacts = remember { mutableStateMapOf<String, ContactMatch?>() }
    var reload by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    LaunchedEffect(refreshTick, reload) {
        val entries = app.callLog.load()
        val g = app.callLog.group(entries)
        groups = g
        onMissedCount(0)
        app.callLog.markMissedRead()
        g.map { it.first.number }.filter { it.isNotBlank() }.distinctBy { PhoneNumbers.normalize(it) }.forEach { n ->
            val key = PhoneNumbers.normalize(n)
            if (!contacts.containsKey(key)) contacts[key] = app.contacts.lookup(n)
        }
    }

    val shown = groups?.let { list ->
        val byKind = if (filter == 1) list.filter { it.missed } else list
        val q = query.trim().lowercase()
        if (q.isEmpty()) byKind else byKind.filter { g ->
            val e = g.first
            val name = contacts[PhoneNumbers.normalize(e.number)]?.name ?: e.cachedName ?: ""
            name.lowercase().contains(q) ||
                (PhoneNumbers.clean(q).length >= 2 && PhoneNumbers.normalize(e.number).contains(PhoneNumbers.normalize(PhoneNumbers.clean(q))))
        }
    }

    Column(Modifier.fillMaxSize()) {
        TabTitle("Récents", nav, leading = {
            androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (editing) "OK" else "Modifier", color = Libre.colors.accent, style = Libre.type.body,
                    modifier = Modifier.clickableNoIndication { editing = !editing }.padding(end = 10.dp),
                )
                SegmentedControl(listOf("Tous", "Manqués"), filter, { filter = it }, Modifier.width(170.dp))
            }
        })
        fr.librexperia.design.SearchField(query, { query = it }, "Rechercher", Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth())
        if (editing) {
            Text(
                "Effacer tout l'historique", color = Libre.colors.red, style = Libre.type.bodyStrong,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp).clickableNoIndication { confirmClear = true },
            )
        }
        when {
            !app.callLog.canRead() -> EmptyState("Accès au journal d'appels", "Définissez Téléphone comme app d'appel par défaut pour voir vos appels récents.")
            shown == null -> Unit
            shown.isEmpty() -> EmptyState(if (filter == 1) "Aucun appel manqué" else "Aucun appel récent", "Vos appels apparaîtront ici.")
            else -> LazyColumn(contentPadding = PaddingValues(bottom = TabBarClearance)) {
                items(shown, key = { it.first.id }) { g ->
                    val match = contacts[PhoneNumbers.normalize(g.first.number)]
                    Box {
                        SwipeToDelete(onDelete = {
                            scope.launch {
                                app.callLog.delete(g.entries.map { it.id })
                                reload++
                            }
                        }) {
                            RecentRow(
                                g, match, editing = editing,
                                onDelete = { scope.launch { app.callLog.delete(g.entries.map { it.id }); reload++ } },
                                onClick = {
                                    if (!g.first.hidden) CallActions.dial(context, g.first.number, video = g.first.video)
                                },
                                onInfo = { nav.push(Route.RecentDetail(g)) },
                            )
                        }
                    }
                }
            }
        }
    }
    if (confirmClear) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = Libre.colors.cell,
            title = { Text("Effacer tous les appels récents ?", color = Libre.colors.textPrimary, style = Libre.type.headline) },
            text = { Text("L'historique des appels sera supprimé de ce téléphone. Cette action est définitive.", color = Libre.colors.textSecondary) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    confirmClear = false
                    editing = false
                    scope.launch { app.callLog.clearAll(); reload++ }
                }) { Text("Effacer", color = Libre.colors.red) }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { confirmClear = false }) { Text("Annuler", color = Libre.colors.accent) } },
        )
    }
}

@Composable
private fun RecentRow(
    g: RecentGroup,
    match: ContactMatch?,
    editing: Boolean,
    onDelete: () -> Unit,
    onClick: () -> Unit,
    onInfo: () -> Unit,
) {
    val e = g.first
    val name = when {
        e.hidden -> "Numéro masqué"
        match != null -> match.name
        e.cachedName != null -> e.cachedName
        else -> PhoneNumbers.format(e.number)
    }
    val sub = when {
        e.hidden -> "inconnu"
        match?.label != null -> match.label
        else -> if (e.number.startsWith("+") && !e.number.startsWith("+33")) "international · inconnu" else "France · inconnu"
    } + when (e.kind) {
        CallKind.Outgoing -> " · sortant"
        CallKind.Rejected -> " · refusé"
        else -> ""
    } + if (e.video) " · vidéo" else ""
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (editing) SmallRoundIcon(fr.librexperia.design.LibreIcons.Minus, "Supprimer", onDelete, tint = Libre.colors.red)
        Avatar(if (e.hidden) null else name, match?.photoUri, 40.dp)
        Column(Modifier.weight(1f)) {
            Text(
                name + if (g.count > 1) " (${g.count})" else "",
                color = if (g.missed) Libre.colors.red else Libre.colors.textPrimary,
                style = Libre.type.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(sub, color = Libre.colors.textSecondary, style = Libre.type.footnote, maxLines = 1)
        }
        Text(shortDate(e.date), color = Libre.colors.textSecondary, style = Libre.type.callout)
        SmallRoundIcon(PhoneIcons.Info, "Détails", onInfo)
    }
}
