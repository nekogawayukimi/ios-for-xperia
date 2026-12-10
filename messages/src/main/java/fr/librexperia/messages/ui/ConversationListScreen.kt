package fr.librexperia.messages.ui

import fr.librexperia.design.LibreBottomBarLayout
import fr.librexperia.design.bottomBarClearance
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.librexperia.design.GlassPillButton
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.LibreMotion
import fr.librexperia.design.SearchField
import fr.librexperia.messages.data.Conversation
import fr.librexperia.messages.data.ListFilter
import fr.librexperia.messages.data.SearchHit
import fr.librexperia.messages.util.TimeFormat

/** Actions de la liste des conversations, remontées à l'activité. */
interface ListActions {
    fun open(conversation: Conversation)
    fun openHit(hit: SearchHit)
    fun compose()
    fun settings()
    fun setPinned(threadId: Long, pinned: Boolean)
    fun markRead(threadIds: Collection<Long>)
    fun markUnread(threadId: Long)
    fun delete(threadIds: Collection<Long>)
    fun setFilter(filter: ListFilter)
    fun search(query: String)
    fun requestDefault()
    fun setMuted(threadId: Long, muted: Boolean)
    fun openTrash()
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ConversationListScreen(
    conversations: List<Conversation>,
    loaded: Boolean,
    filter: ListFilter,
    isDefaultApp: Boolean,
    searchHits: List<SearchHit>,
    actions: ListActions,
) {
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<Long>()) }
    var filterMenu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<Set<Long>?>(null) }
    var openRow by remember { mutableStateOf<Any?>(null) }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) { snapshotFlow { query }.collect { actions.search(it) } }

    val q = query.trim()
    val visible = conversations.filter { c ->
        when (filter) {
            ListFilter.All -> true
            ListFilter.Known -> c.isKnown
            ListFilter.Unknown -> !c.isKnown
            ListFilter.Unread -> c.unread
        }
    }.filter { c ->
        q.isEmpty() || c.title.contains(q, ignoreCase = true) || c.participants.any { it.address.filter(Char::isDigit).contains(q.filter(Char::isDigit).ifEmpty { "\u0000" }) }
    }
    val pinned = if (q.isEmpty() && !editing) visible.filter { it.pinned }.take(9) else emptyList()
    val rest = visible.filterNot { it in pinned }

    Box(Modifier.fillMaxSize().background(Libre.colors.background)) {
        // Le contenu s'arrête au-dessus de la barre flottante (et du clavier) : rien ne passe dessous.
        LibreBottomBarLayout(
            bottomBar = {
                // Barre flottante : recherche + nouveau message, ou actions du mode édition.
                Row(
                    Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (editing) {
                        GlassPillButton(
                            "Tout marquer comme lu",
                            onClick = { actions.markRead(if (selected.isEmpty()) conversations.filter { it.unread }.map { it.threadId } else selected); selected = emptySet(); editing = false },
                            style = barGlass(),
                            contentColor = Libre.colors.accent,
                        )
                        Spacer(Modifier.weight(1f))
                        GlassPillButton(
                            "Supprimer",
                            onClick = { if (selected.isNotEmpty()) confirmDelete = selected },
                            style = barGlass(),
                            contentColor = if (selected.isEmpty()) Libre.colors.textTertiary else Libre.colors.red,
                        )
                    } else {
                        SearchField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = "Rechercher",
                            glassStyle = barGlass(),
                            modifier = Modifier.weight(1f).height(48.dp),
                        )
                        GlassCircleButton(MsgIcons.Compose, "Nouveau message", actions::compose, size = 48.dp, tint = Libre.colors.accent, iconSize = 22.dp)
                    }
                }
            },
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomBarClearance()),
            ) {
                item(key = "top") {
                    Column(Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GlassPillButton(
                                if (editing) "OK" else "Modifier",
                                onClick = { editing = !editing; selected = emptySet() },
                                style = barGlass(),
                                contentColor = if (editing) Libre.colors.accent else Libre.colors.textPrimary,
                            )
                            Spacer(Modifier.weight(1f))
                            Box {
                                GlassCircleButton(MsgIcons.Filter, "Filtres", { filterMenu = true }, size = 38.dp, iconSize = 18.dp,
                                    tint = if (filter == ListFilter.All) Libre.colors.textPrimary else Libre.colors.accent)
                                FilterMenu(filterMenu, filter, { filterMenu = false }, { actions.setFilter(it); filterMenu = false }, actions::settings, actions::openTrash)
                            }
                        }
                        Text(
                            when (filter) {
                                ListFilter.All -> "Messages"
                                ListFilter.Known -> "Expéditeurs connus"
                                ListFilter.Unknown -> "Expéditeurs inconnus"
                                ListFilter.Unread -> "Non lus"
                            },
                            style = Libre.type.largeTitle,
                            color = Libre.colors.textPrimary,
                            modifier = Modifier.padding(start = 20.dp, top = 4.dp, bottom = 10.dp),
                        )
                    }
                }
                if (!isDefaultApp) {
                    item(key = "default") { DefaultAppBanner(actions::requestDefault) }
                }
                if (pinned.isNotEmpty()) {
                    item(key = "pinned") { PinnedGrid(pinned, actions) }
                }
                if (loaded && visible.isEmpty() && searchHits.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            if (q.isNotEmpty()) "Aucun résultat" else "Aucun message",
                            style = Libre.type.body,
                            color = Libre.colors.textSecondary,
                            modifier = Modifier.fillMaxWidth().padding(top = 80.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
                if (rest.isNotEmpty()) {
                    item(key = "group-top") { Spacer(Modifier.height(2.dp)) }
                    items(rest, key = { it.threadId }) { c ->
                        ConversationRow(
                            conversation = c,
                            editing = editing,
                            checked = c.threadId in selected,
                            isLast = c == rest.last(),
                            isFirst = c == rest.first(),
                            onClick = {
                                if (editing) selected = if (c.threadId in selected) selected - c.threadId else selected + c.threadId
                                else actions.open(c)
                            },
                            actions = actions,
                            onDelete = { confirmDelete = setOf(c.threadId) },
                            openRow = openRow,
                            onOpenRow = { openRow = it },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
                if (q.isNotEmpty() && searchHits.isNotEmpty()) {
                    item(key = "hits-title") {
                        Text("MESSAGES", style = Libre.type.sectionHeader, color = Libre.colors.textSecondary, modifier = Modifier.padding(start = 32.dp, top = 22.dp, bottom = 7.dp))
                    }
                    items(searchHits, key = { "hit-" + it.message.key }) { hit -> SearchHitRow(hit, q) { actions.openHit(hit) } }
                }
            }
        }

        confirmDelete?.let { ids ->
            ConfirmSheet(
                title = if (ids.size > 1) "Supprimer ${ids.size} conversations ?" else "Supprimer la conversation ?",
                message = "Elles resteront 30 jours dans « Supprimés récemment ».",
                confirm = "Supprimer",
                onConfirm = { actions.delete(ids); selected = emptySet(); editing = false; confirmDelete = null },
                onDismiss = { confirmDelete = null },
            )
        }
    }
}

@Composable
private fun FilterMenu(open: Boolean, current: ListFilter, onDismiss: () -> Unit, onPick: (ListFilter) -> Unit, onSettings: () -> Unit, onTrash: () -> Unit) {
    DropdownMenu(
        expanded = open,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        containerColor = Libre.colors.cell,
    ) {
        listOf(
            ListFilter.All to "Tous les messages",
            ListFilter.Known to "Expéditeurs connus",
            ListFilter.Unknown to "Expéditeurs inconnus",
            ListFilter.Unread to "Messages non lus",
        ).forEach { (f, label) ->
            DropdownMenuItem(
                text = { Text(label, style = Libre.type.body, color = Libre.colors.textPrimary) },
                trailingIcon = { if (f == current) Icon(LibreIcons.Check, null, tint = Libre.colors.accent, modifier = Modifier.size(18.dp)) },
                onClick = { onPick(f) },
            )
        }
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
        DropdownMenuItem(
            text = { Text("Supprimés récemment", style = Libre.type.body, color = Libre.colors.textPrimary) },
            trailingIcon = { Icon(LibreIcons.Trash, null, tint = Libre.colors.textSecondary, modifier = Modifier.size(18.dp)) },
            onClick = { onDismiss(); onTrash() },
        )
        DropdownMenuItem(
            text = { Text("Réglages", style = Libre.type.body, color = Libre.colors.textPrimary) },
            trailingIcon = { Icon(LibreIcons.Gear, null, tint = Libre.colors.textSecondary, modifier = Modifier.size(18.dp)) },
            onClick = { onDismiss(); onSettings() },
        )
    }
}

@Composable
private fun DefaultAppBanner(onClick: () -> Unit) {
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Libre.colors.cell)
            .padding(16.dp),
    ) {
        Text("Messages n'est pas l'app SMS par défaut", style = Libre.type.bodyStrong, color = Libre.colors.textPrimary)
        Text(
            "Android ne laisse que l'app par défaut recevoir, envoyer et ranger les SMS et MMS.",
            style = Libre.type.footnote, color = Libre.colors.textSecondary, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
        )
        GlassPillButton("Définir par défaut", onClick = onClick, style = barGlass(), contentColor = Libre.colors.accent)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PinnedGrid(pinned: List<Conversation>, actions: ListActions) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        pinned.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { c ->
                    var menu by remember { mutableStateOf(false) }
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .combinedClickable(onClick = { actions.open(c) }, onLongClick = { menu = true })
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box {
                            ConversationAvatar(c.participants, 74.dp)
                            if (c.unread) {
                                Box(
                                    Modifier.align(Alignment.TopStart).size(16.dp).clip(CircleShape)
                                        .background(Libre.colors.accent).border(2.5.dp, Libre.colors.background, CircleShape),
                                )
                            }
                        }
                        Text(
                            c.title, style = Libre.type.caption.copy(fontWeight = if (c.unread) FontWeight.SemiBold else FontWeight.Medium),
                            color = Libre.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp),
                        )
                        RowMenu(menu, c, { menu = false }, actions, onDelete = { actions.delete(setOf(c.threadId)) })
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationRow(
    conversation: Conversation,
    editing: Boolean,
    checked: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit,
    actions: ListActions,
    onDelete: () -> Unit,
    openRow: Any?,
    onOpenRow: (Any?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = conversation
    var menu by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg by animateColorAsState(if (pressed || menu) Libre.colors.cellPressed else Libre.colors.cell, label = "rowBg")
    val shape = RoundedCornerShape(
        topStart = if (isFirst) 22.dp else 0.dp, topEnd = if (isFirst) 22.dp else 0.dp,
        bottomStart = if (isLast) 22.dp else 0.dp, bottomEnd = if (isLast) 22.dp else 0.dp,
    )
    val editShift by animateFloatAsState(if (editing) 1f else 0f, LibreMotion.panel(), label = "edit")
    SwipeRow(
        key = c.threadId,
        openKey = openRow,
        onOpen = onOpenRow,
        enabled = !editing,
        leading = listOf(
            if (c.unread) SwipeAction("Lu", MsgIcons.Read, Color(0xFF2F7BF6)) { actions.markRead(listOf(c.threadId)) }
            else SwipeAction("Non lu", MsgIcons.Unread, Color(0xFF2F7BF6)) { actions.markUnread(c.threadId) },
            SwipeAction(if (c.pinned) "Désépingler" else "Épingler", if (c.pinned) MsgIcons.Unpin else MsgIcons.Pin, Color(0xFFF5A623)) { actions.setPinned(c.threadId, !c.pinned) },
        ),
        trailing = listOf(
            SwipeAction("Supprimer", LibreIcons.Trash, Libre.colors.red, onDelete),
            SwipeAction(if (c.muted) "Alertes" else "Masquer", if (c.muted) LibreIcons.Bell else MsgIcons.BellOff, Color(0xFF6C5CE7)) { actions.setMuted(c.threadId, !c.muted) },
        ),
        modifier = modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(shape),
    ) {
    Box(Modifier.fillMaxWidth().background(bg)) {
        Row(
            Modifier
                .fillMaxWidth()
                .combinedClickable(interactionSource = interaction, indication = null, onClick = onClick, onLongClick = { if (!editing) menu = true })
                .padding(start = 6.dp, end = 14.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (editShift > 0.01f) {
                Box(Modifier.width((34 * editShift).dp).graphicsLayer { alpha = editShift }, contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.size(22.dp).clip(CircleShape)
                            .background(if (checked) Libre.colors.accent else Color.Transparent)
                            .border(1.5.dp, if (checked) Libre.colors.accent else Libre.colors.textTertiary, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { if (checked) Icon(LibreIcons.Check, null, tint = Color.White, modifier = Modifier.size(14.dp)) }
                }
            }
            Box(Modifier.width(14.dp), contentAlignment = Alignment.Center) {
                if (c.unread) Box(Modifier.size(9.dp).clip(CircleShape).background(if (c.muted) Libre.colors.textTertiary else Libre.colors.accent))
            }
            ConversationAvatar(c.participants, 46.dp)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        c.title,
                        style = Libre.type.bodyStrong,
                        color = Libre.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (c.muted) Icon(MsgIcons.BellOff, "Alertes masquées", tint = Libre.colors.textTertiary, modifier = Modifier.padding(start = 6.dp).size(14.dp))
                    if (c.hasError) Icon(MsgIcons.Warning, "Échec d'envoi", tint = Libre.colors.red, modifier = Modifier.padding(start = 6.dp).size(16.dp))
                    Text(
                        TimeFormat.listStamp(c.date),
                        style = Libre.type.footnote,
                        color = Libre.colors.textSecondary,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                    Icon(LibreIcons.ChevronRight, null, tint = Libre.colors.textTertiary, modifier = Modifier.padding(start = 4.dp).size(13.dp))
                }
                val snippet = c.snippet.ifBlank { if (c.hasAttachment) "Pièce jointe" else "" }
                Text(
                    if (!c.draft.isNullOrBlank()) {
                        androidx.compose.ui.text.buildAnnotatedString {
                            withStyle(androidx.compose.ui.text.SpanStyle(color = Libre.colors.red)) { append("Brouillon : ") }
                            append(c.draft)
                        }
                    } else androidx.compose.ui.text.AnnotatedString(snippet),
                    style = Libre.type.callout,
                    color = Libre.colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        if (!isLast) {
            Box(Modifier.align(Alignment.BottomEnd).padding(start = 78.dp).fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
        }
        RowMenu(menu, c, { menu = false }, actions, onDelete)
    }
    }
}

@Composable
private fun RowMenu(open: Boolean, c: Conversation, onDismiss: () -> Unit, actions: ListActions, onDelete: () -> Unit) {
    DropdownMenu(expanded = open, onDismissRequest = onDismiss, shape = RoundedCornerShape(18.dp), containerColor = Libre.colors.cell) {
        MenuItem(if (c.pinned) "Désépingler" else "Épingler", if (c.pinned) MsgIcons.Unpin else MsgIcons.Pin) { actions.setPinned(c.threadId, !c.pinned); onDismiss() }
        if (c.unread) MenuItem("Marquer comme lu", MsgIcons.Read) { actions.markRead(listOf(c.threadId)); onDismiss() }
        else MenuItem("Marquer comme non lu", MsgIcons.Unread) { actions.markUnread(c.threadId); onDismiss() }
        if (c.muted) MenuItem("Afficher les alertes", LibreIcons.Bell) { actions.setMuted(c.threadId, false); onDismiss() }
        else MenuItem("Masquer les alertes", MsgIcons.BellOff) { actions.setMuted(c.threadId, true); onDismiss() }
        MenuItem("Supprimer", LibreIcons.Trash, destructive = true) { onDismiss(); onDelete() }
    }
}

@Composable
fun MenuItem(label: String, icon: ImageVector, destructive: Boolean = false, onClick: () -> Unit) {
    val color = if (destructive) Libre.colors.red else Libre.colors.textPrimary
    DropdownMenuItem(
        text = { Text(label, style = Libre.type.body, color = color) },
        trailingIcon = { Icon(icon, null, tint = color, modifier = Modifier.size(18.dp)) },
        onClick = onClick,
    )
}

@Composable
private fun SearchHitRow(hit: SearchHit, query: String, onClick: () -> Unit) {
    Row(
        Modifier
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Libre.colors.cell)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ConversationAvatar(hit.conversation.participants, 36.dp)
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Row {
                Text(hit.conversation.title, style = Libre.type.bodyStrong, color = Libre.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(TimeFormat.listStamp(hit.message.date), style = Libre.type.footnote, color = Libre.colors.textSecondary)
            }
            Text(excerpt(hit.message.body, query), style = Libre.type.callout, color = Libre.colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun excerpt(body: String, query: String): String {
    val i = body.indexOf(query, ignoreCase = true)
    return if (i > 40) "…" + body.substring(i - 30) else body
}

/** Feuille de confirmation en verre (suppression). */
@Composable
fun ConfirmSheet(title: String, message: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).clickable(interactionSource = null, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(visible = true, enter = fadeIn(), exit = fadeOut()) {
            Column(
                Modifier
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(12.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Libre.colors.cell)) {
                    Text(title, style = Libre.type.bodyStrong, color = Libre.colors.textPrimary, modifier = Modifier.fillMaxWidth().padding(top = 16.dp, start = 16.dp, end = 16.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Text(message, style = Libre.type.footnote, color = Libre.colors.textSecondary, modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Box(Modifier.fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
                    Text(
                        confirm, style = Libre.type.headline, color = Libre.colors.red,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().clickable(onClick = onConfirm).padding(16.dp),
                    )
                }
                Text(
                    "Annuler", style = Libre.type.headline, color = Libre.colors.accent,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Libre.colors.cell).clickable(onClick = onDismiss).padding(16.dp),
                )
            }
        }
    }
}
