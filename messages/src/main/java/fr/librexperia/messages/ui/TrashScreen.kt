package fr.librexperia.messages.ui

import fr.librexperia.design.LibreBottomBarLayout
import fr.librexperia.design.bottomBarClearance
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.librexperia.design.GlassPillButton
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.messages.data.Participant
import fr.librexperia.messages.data.Trash
import fr.librexperia.messages.data.TrashedMessage
import fr.librexperia.messages.util.TimeFormat

/** Messages supprimés d'une même conversation. */
data class TrashGroup(val key: String, val participants: List<Participant>, val messages: List<TrashedMessage>) {
    val title: String get() = when {
        participants.isEmpty() -> "Inconnu"
        participants.size == 1 -> participants[0].displayName
        else -> participants.joinToString(", ") { it.name?.substringBefore(' ') ?: it.displayName }
    }
    val latest: TrashedMessage get() = messages.maxBy { it.date }
    val ids: Set<String> get() = messages.map { it.id }.toSet()
}

/** « Supprimés récemment » : récupérer ou effacer définitivement, 30 jours au plus. */
@Composable
fun TrashScreen(groups: List<TrashGroup>, onBack: () -> Unit, onRestore: (Set<String>) -> Unit, onPurge: (Set<String>) -> Unit) {
    var selected by remember { mutableStateOf(setOf<String>()) }
    var confirm by remember { mutableStateOf<Set<String>?>(null) }
    val all = remember(groups) { groups.flatMap { it.ids }.toSet() }
    val target = if (selected.isEmpty()) all else groups.filter { it.key in selected }.flatMap { it.ids }.toSet()

    Box(Modifier.fillMaxSize().background(Libre.colors.background)) {
        // La liste s'arrête au-dessus des boutons du bas : rien ne passe dessous.
        LibreBottomBarLayout(
            bottomBar = {
                if (groups.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        GlassPillButton(
                            if (selected.isEmpty()) "Tout supprimer" else "Supprimer (${selected.size})",
                            onClick = { confirm = target },
                            style = barGlass(), contentColor = Libre.colors.red,
                        )
                        GlassPillButton(
                            if (selected.isEmpty()) "Tout récupérer" else "Récupérer (${selected.size})",
                            onClick = { onRestore(target); selected = emptySet() },
                            style = barGlass(), contentColor = Libre.colors.accent,
                        )
                    }
                }
            },
        ) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomBarClearance())) {
                item {
                    Column(Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
                        Row(Modifier.padding(start = 12.dp, top = 6.dp)) { GlassCircleButton(LibreIcons.ChevronLeft, "Retour", onBack, size = 44.dp) }
                        Text("Supprimés récemment", style = Libre.type.largeTitle, color = Libre.colors.textPrimary, modifier = Modifier.padding(start = 20.dp, top = 4.dp))
                        Text(
                            "Les messages restent ici 30 jours avant d'être effacés définitivement.",
                            style = Libre.type.footnote, color = Libre.colors.textSecondary,
                            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 14.dp),
                        )
                    }
                }
                if (groups.isEmpty()) {
                    item {
                        Text("Aucun message supprimé", style = Libre.type.body, color = Libre.colors.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 80.dp))
                    }
                }
                itemsIndexed(groups, key = { _, g -> g.key }) { i, g ->
                    val checked = g.key in selected
                    val shape = RoundedCornerShape(
                        topStart = if (i == 0) 22.dp else 0.dp, topEnd = if (i == 0) 22.dp else 0.dp,
                        bottomStart = if (i == groups.lastIndex) 22.dp else 0.dp, bottomEnd = if (i == groups.lastIndex) 22.dp else 0.dp,
                    )
                    Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(shape).background(Libre.colors.cell)) {
                        Row(
                            Modifier.fillMaxWidth().clickable { selected = if (checked) selected - g.key else selected + g.key }.padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(22.dp).clip(CircleShape)
                                    .background(if (checked) Libre.colors.accent else Color.Transparent)
                                    .border(1.5.dp, if (checked) Libre.colors.accent else Libre.colors.textTertiary, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) { if (checked) Icon(LibreIcons.Check, null, tint = Color.White, modifier = Modifier.size(14.dp)) }
                            Spacer(Modifier.size(12.dp))
                            ConversationAvatar(g.participants, 42.dp)
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(g.title, style = Libre.type.bodyStrong, color = Libre.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    val days = TimeFormat.daysLeft(g.messages.minOf { it.deletedAt }, Trash.RETENTION_MS)
                                    Text(if (days <= 1) "1 jour" else "$days jours", style = Libre.type.footnote, color = Libre.colors.textSecondary)
                                }
                                val l = g.latest
                                Text(
                                    (if (g.messages.size > 1) "${g.messages.size} messages · " else "") + l.body.ifBlank { if (l.parts.isNotEmpty()) "Pièce jointe" else "" },
                                    style = Libre.type.callout, color = Libre.colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (i < groups.lastIndex) Box(Modifier.align(Alignment.BottomEnd).padding(start = 100.dp).fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
                    }
                }
            }
        }
        confirm?.let { ids ->
            ConfirmSheet(
                "Supprimer définitivement ?", "Ces messages ne pourront plus être récupérés.", "Supprimer",
                onConfirm = { onPurge(ids); selected = emptySet(); confirm = null },
                onDismiss = { confirm = null },
            )
        }
    }
}
