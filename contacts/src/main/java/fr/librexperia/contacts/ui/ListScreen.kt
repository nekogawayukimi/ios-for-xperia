package fr.librexperia.contacts.ui

import fr.librexperia.design.LibreBottomBarLayout
import fr.librexperia.design.bottomBarClearance
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.librexperia.contacts.Actions
import fr.librexperia.contacts.ContactsViewModel
import fr.librexperia.contacts.data.ContactGroup
import fr.librexperia.contacts.data.ContactRef
import fr.librexperia.contacts.logic.ContactIndex
import fr.librexperia.contacts.logic.ContactSummary
import fr.librexperia.contacts.logic.ContactText
import fr.librexperia.contacts.logic.DisplayOrder
import fr.librexperia.contacts.logic.ListFilter
import fr.librexperia.contacts.vcard.VCard
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.SearchField
import fr.librexperia.design.glass
import kotlinx.coroutines.launch

private val INDEX_LETTERS = ('A'..'Z').map { it.toString() } + ContactIndex.OTHER_SECTION

fun ListFilter.title(): String = when (this) {
    ListFilter.All -> "Contacts"
    ListFilter.Favorites -> "Favoris"
    is ListFilter.Account -> label
    is ListFilter.Group -> title
}

@Composable
fun ContactListScreen(
    vm: ContactsViewModel,
    onOpen: (ContactRef) -> Unit,
    onOpenProfile: (ContactRef?) -> Unit,
    onNew: () -> Unit,
    onSettings: () -> Unit,
    onLists: () -> Unit,
    onImport: () -> Unit,
    onDuplicates: () -> Unit,
    withCallPermission: (() -> Unit) -> Unit,
) {
    val context = LocalContext.current
    val list by vm.list.collectAsState()
    val query by vm.query.collectAsState()
    val profile by vm.profile.collectAsState()
    val prefs by vm.prefs.collectAsState()
    val filter by vm.filter.collectAsState()
    val groups by vm.groups.collectAsState()
    val duplicates by vm.duplicates.collectAsState()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    var searchFocused by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<ContactSummary?>(null) }
    var selection by remember { mutableStateOf<Set<Long>?>(null) }
    var dialog by remember { mutableStateOf<Pair<String?, List<Choice>>?>(null) }
    var addToList by remember { mutableStateOf<Set<Long>?>(null) }

    // Une liste supprimée entre-temps : retour à « Tous les contacts ».
    LaunchedEffect(groups, filter) {
        val f = filter
        if (f is ListFilter.Group && groups.isNotEmpty() && groups.none { it.id == f.id }) vm.filter.value = ListFilter.All
    }

    val selecting = selection != null
    val showMe = query.isBlank() && filter == ListFilter.All && !selecting
    val showDupBanner = query.isBlank() && filter == ListFilter.All && duplicates.isNotEmpty() && !selecting
    val fixedItems = 2 + (if (showMe) 1 else 0) + (if (showDupBanner) 1 else 0)
    val sectionIndex = remember(list.sections, fixedItems) {
        var i = fixedItems
        list.sections.associate { s -> (s.letter to i).also { i += 1 + s.contacts.size } }
    }
    val allVisibleIds = remember(list.sections) { list.sections.flatMap { s -> s.contacts.map { it.id } } }

    val collapsed by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 60 } }
    val title = filter.title()

    fun share(ids: Set<Long>) {
        scope.launch {
            val cards = runCatching { vm.repository.export(ids) }.getOrDefault(emptyList())
            if (cards.isNotEmpty()) {
                Actions.shareVCard(context, if (cards.size == 1) cards[0].displayName else "${cards.size} contacts", VCard.write(cards))
            }
        }
    }

    fun confirmDelete(ids: Set<Long>, name: String?) {
        dialog = null to listOf(
            Choice(if (ids.size == 1) "Supprimer ${name ?: "le contact"}" else "Supprimer ${ids.size} contacts", destructive = true) {
                scope.launch {
                    runCatching { vm.repository.deleteMany(ids) }
                        .onFailure { Toast.makeText(context, "Suppression impossible", Toast.LENGTH_SHORT).show() }
                    selection = null
                }
            },
        )
    }

    Box(Modifier.fillMaxSize().background(Libre.colors.background)) {
        // La liste s'arrête au-dessus de la barre de sélection (et du clavier) : rien ne passe dessous.
        LibreBottomBarLayout(
            modifier = Modifier.imePadding(),
            bottomBar = {
                // Barre d'actions du mode sélection.
                AnimatedVisibility(
                    selecting,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                ) {
                    val ids = selection.orEmpty()
                    Row(
                        Modifier
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .fillMaxWidth()
                            .glass(RoundedCornerShape(28.dp), appGlass())
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        BarAction(LibreIcons.Share, "Partager", ids.isNotEmpty()) { share(ids) }
                        BarAction(LibreIcons.Grid, "Ajouter à une liste", ids.isNotEmpty() && groups.isNotEmpty()) { addToList = ids }
                        BarAction(LibreIcons.Star, "Favoris", ids.isNotEmpty()) {
                            scope.launch {
                                val all = vm.contacts.value.orEmpty().filter { it.id in ids }
                                val star = all.any { !it.starred }
                                all.forEach { vm.repository.setStarred(ContactRef(it.id, it.lookupKey), star) }
                                selection = null
                            }
                        }
                        BarAction(LibreIcons.Trash, "Supprimer", ids.isNotEmpty(), Libre.colors.red) { confirmDelete(ids, null) }
                    }
                }
            },
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 28.dp,
                    top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 8.dp,
                    bottom = bottomBarClearance(extra = 24.dp),
                ),
            ) {
                item(key = "title") {
                    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                        Row(
                            Modifier.fillMaxWidth().height(48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (selecting) {
                                GlassTextButton("Annuler", { selection = null })
                                Spacer(Modifier.weight(1f))
                                GlassTextButton(
                                    if (selection!!.size == allVisibleIds.size && allVisibleIds.isNotEmpty()) "Tout désélectionner" else "Tout sélectionner",
                                    {
                                        selection = if (selection!!.size == allVisibleIds.size) emptySet() else allVisibleIds.toSet()
                                    },
                                )
                            } else {
                                GlassTextButton("Listes", onLists)
                                Spacer(Modifier.weight(1f))
                                GlassCircleButton(LibreIcons.Gear, "Réglages", onSettings)
                                GlassCircleButton(LibreIcons.Plus, "Nouveau contact", onNew)
                            }
                        }
                        Text(
                            if (selecting) {
                                val n = selection!!.size
                                if (n == 0) "Sélectionner" else if (n == 1) "1 sélectionné" else "$n sélectionnés"
                            } else {
                                title
                            },
                            style = Libre.type.largeTitle.copy(fontWeight = FontWeight.ExtraBold),
                            color = Libre.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                        )
                    }
                }
                item(key = "search") {
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SearchField(
                            value = query,
                            onValueChange = { vm.query.value = it },
                            placeholder = "Rechercher",
                            modifier = Modifier.weight(1f).onFocusChanged { searchFocused = it.isFocused },
                        )
                        if (searchFocused || query.isNotEmpty()) {
                            Text(
                                "Annuler",
                                style = Libre.type.body,
                                color = Libre.colors.accent,
                                modifier = Modifier
                                    .clickable(role = Role.Button) {
                                        vm.query.value = ""
                                        focusManager.clearFocus()
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                            )
                        }
                    }
                }
                if (showMe) {
                    item(key = "me") {
                        MyCardRow(profile) { onOpenProfile(profile?.let { ContactRef(it.id, it.lookupKey, true) }) }
                    }
                }
                if (showDupBanner) {
                    item(key = "dups") {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Libre.colors.cell)
                                .clickable(role = Role.Button, onClick = onDuplicates)
                                .heightIn(min = 52.dp)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(LibreIcons.Person, contentDescription = null, tint = Libre.colors.accent, modifier = Modifier.size(22.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (duplicates.size > 1) "${duplicates.size} doublons possibles" else "1 doublon possible",
                                    style = Libre.type.bodyStrong,
                                    color = Libre.colors.textPrimary,
                                )
                                Text("Voir et fusionner les fiches en double", style = Libre.type.footnote, color = Libre.colors.textSecondary)
                            }
                            Icon(LibreIcons.ChevronRight, contentDescription = null, tint = Libre.colors.textTertiary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                list.sections.forEach { section ->
                    item(key = "h_${section.letter}") { Caps(section.letter) }
                    section.contacts.forEachIndexed { i, c ->
                        item(key = c.id) {
                            ContactRow(
                                contact = c,
                                order = prefs.displayOrder,
                                first = i == 0,
                                last = i == section.contacts.lastIndex,
                                selected = selection?.contains(c.id),
                                onClick = {
                                    val sel = selection
                                    if (sel != null) selection = if (c.id in sel) sel - c.id else sel + c.id
                                    else onOpen(ContactRef(c.id, c.lookupKey))
                                },
                                onLongClick = { if (!selecting) menuFor = c },
                            )
                        }
                    }
                }
                item(key = "footer") {
                    when {
                        !list.loaded -> Unit
                        list.total == 0 && filter == ListFilter.All -> EmptyState(onNew, onImport)
                        list.total == 0 -> Text(
                            "Aucun contact dans cette liste",
                            style = Libre.type.body,
                            color = Libre.colors.textSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
                        )
                        query.isNotBlank() && list.sections.isEmpty() -> Text(
                            "Aucun résultat pour « ${query.trim()} »",
                            style = Libre.type.body,
                            color = Libre.colors.textSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
                        )
                        else -> {
                            val n = list.sections.sumOf { it.contacts.size }
                            Text(
                                if (n > 1) "$n contacts" else "$n contact",
                                style = Libre.type.footnote,
                                color = Libre.colors.textSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
                            )
                        }
                    }
                }
            }
        }

        // Barre compacte en verre quand le grand titre a défilé.
        AnimatedVisibility(collapsed, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .glass(RoundedCornerShape(0.dp), appGlass())
                    .statusBarsPadding()
                    .height(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (selecting) "${selection!!.size} sélectionné(s)" else title,
                    style = Libre.type.headline,
                    color = Libre.colors.textPrimary,
                    maxLines = 1,
                )
            }
        }

        if (query.isBlank() && list.sections.size > 1) {
            AlphabetIndex(
                modifier = Modifier.align(Alignment.CenterEnd),
                onLetter = { letter ->
                    val target = sectionIndex[letter]
                        ?: INDEX_LETTERS.drop(INDEX_LETTERS.indexOf(letter)).firstNotNullOfOrNull { sectionIndex[it] }
                        ?: list.sections.lastOrNull()?.let { sectionIndex[it.letter] }
                    if (target != null) scope.launch { listState.scrollToItem(target) }
                },
            )
        }

    }

    menuFor?.let { c ->
        val ref = ContactRef(c.id, c.lookupKey)
        val choices = buildList {
            c.phones.firstOrNull()?.let { n ->
                add(Choice("Appeler · $n") { withCallPermission { Actions.call(context, n) } })
                add(Choice("Envoyer un message") { Actions.message(context, n) })
            }
            c.emails.firstOrNull()?.let { m -> add(Choice("Envoyer un e-mail") { Actions.email(context, m) }) }
            add(Choice("Partager le contact") { share(setOf(c.id)) })
            add(Choice(if (c.starred) "Retirer des favoris" else "Ajouter aux favoris") { scope.launch { vm.repository.setStarred(ref, !c.starred) } })
            if (groups.isNotEmpty()) add(Choice("Ajouter à une liste") { addToList = setOf(c.id) })
            add(Choice("Sélectionner") { selection = setOf(c.id) })
            add(Choice("Supprimer", destructive = true) { confirmDelete(setOf(c.id), c.displayName) })
        }
        ChoiceDialog(c.displayName.ifBlank { "Sans nom" }, choices, onDismiss = { menuFor = null })
    }
    dialog?.let { (t, choices) -> ChoiceDialog(t, choices, onDismiss = { dialog = null }) }
    addToList?.let { ids ->
        MultiSelectDialog(
            title = "Ajouter à une liste",
            items = groups,
            label = { it.title },
            sublabel = { it.account.label },
            initial = emptySet<ContactGroup>(),
            onDismiss = { addToList = null },
            onConfirm = { chosen ->
                addToList = null
                scope.launch {
                    var added = 0
                    var skipped = false
                    chosen.forEach { g ->
                        val n = runCatching { vm.repository.setGroupMembership(g, ids, true) }.getOrDefault(0)
                        added += n
                        if (n < ids.size) skipped = true
                    }
                    selection = null
                    if (skipped) {
                        Toast.makeText(
                            context,
                            "Certaines fiches n'appartiennent pas au compte de la liste et n'ont pas été ajoutées.",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }
            },
        )
    }
}

@Composable
private fun BarAction(icon: ImageVector, label: String, enabled: Boolean, tint: Color = Libre.colors.accent, onClick: () -> Unit) {
    Box(
        Modifier
            .size(52.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = if (enabled) tint else Libre.colors.textTertiary, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun MyCardRow(profile: ContactSummary?, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Libre.colors.cell)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val name = profile?.displayName.orEmpty()
        ContactAvatar(ContactText.initials("", "", name), name, profile?.photoUri, 56.dp)
        Column(Modifier.weight(1f)) {
            Text(
                if (name.isNotBlank()) name else "Ma fiche",
                style = Libre.type.headline.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                color = Libre.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (profile == null) "Créer ma fiche" else "Ma fiche · carte de visite et photo",
                style = Libre.type.footnote,
                color = Libre.colors.textSecondary,
            )
        }
        Icon(LibreIcons.ChevronRight, contentDescription = null, tint = Libre.colors.textTertiary, modifier = Modifier.size(16.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContactRow(
    contact: ContactSummary,
    order: DisplayOrder,
    first: Boolean,
    last: Boolean,
    selected: Boolean?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shape = RoundedCornerShape(
        topStart = if (first) 22.dp else 0.dp,
        topEnd = if (first) 22.dp else 0.dp,
        bottomStart = if (last) 22.dp else 0.dp,
        bottomEnd = if (last) 22.dp else 0.dp,
    )
    val (a, b) = ContactIndex.displayParts(contact, order)
    val familyFirst = order == DisplayOrder.LastFirst
    val text = buildAnnotatedString {
        val bold = SpanStyle(fontWeight = FontWeight.Bold)
        when {
            a.isEmpty() && b.isEmpty() -> append(contact.phones.firstOrNull() ?: contact.emails.firstOrNull() ?: "Sans nom")
            b.isEmpty() -> append(a)
            familyFirst -> {
                withStyle(bold) { append(a) }
                append(" ")
                append(b)
            }
            else -> {
                append(a)
                if (a.isNotEmpty()) append(" ")
                withStyle(bold) { append(b) }
            }
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (pressed || selected == true) Libre.colors.cellPressed else Libre.colors.cell)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onLongClickLabel = "Actions",
                onLongClick = onLongClick,
                onClick = onClick,
            ),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (selected != null) CheckCircle(selected)
            Text(text, style = Libre.type.body, color = Libre.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (contact.starred) {
                Icon(LibreIcons.Star, contentDescription = "Favori", tint = Libre.colors.yellow, modifier = Modifier.size(14.dp))
            }
        }
        if (!last) Divider(if (selected != null) 52 else 16)
    }
}

/** Index A-Z à droite : touche ou glissement pour sauter à une lettre, avec retour haptique. */
@Composable
private fun AlphabetIndex(modifier: Modifier, onLetter: (String) -> Unit) {
    val haptics = LocalHapticFeedback.current
    var current by remember { mutableStateOf<String?>(null) }
    val onLetterState by rememberUpdatedState(onLetter)
    fun pick(y: Float, height: Int) {
        if (height <= 0) return
        val i = ((y / height) * INDEX_LETTERS.size).toInt().coerceIn(0, INDEX_LETTERS.lastIndex)
        val l = INDEX_LETTERS[i]
        if (l != current) {
            current = l
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onLetterState(l)
        }
    }
    Column(
        modifier
            // Zone tactile de 28 dp de large, plus confortable que les lettres seules.
            .width(28.dp)
            .pointerInput(Unit) {
                detectTapGestures(onPress = { o -> pick(o.y, size.height); tryAwaitRelease(); current = null })
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { o -> pick(o.y, size.height) },
                    onDragEnd = { current = null },
                    onDragCancel = { current = null },
                ) { change, _ ->
                    change.consume()
                    pick(change.position.y, size.height)
                }
            }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        INDEX_LETTERS.forEach { l ->
            Text(
                l,
                style = Libre.type.caption.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold, lineHeight = 15.sp),
                color = if (l == current) Color.White else Libre.colors.accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (l == current) Libre.colors.accent else Color.Transparent)
                    .padding(horizontal = 3.dp),
            )
        }
    }
}

@Composable
private fun EmptyState(onNew: () -> Unit, onImport: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 60.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Aucun contact", style = Libre.type.title, color = Libre.colors.textPrimary)
        Text(
            "Ajoutez un contact ou importez un fichier vCard (.vcf).",
            style = Libre.type.body,
            color = Libre.colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        AccentButton("Nouveau contact", onNew)
        GlassTextButton("Importer un fichier vCard", onImport)
    }
}
