package fr.librexperia.contacts.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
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
import fr.librexperia.contacts.ContactsViewModel
import fr.librexperia.contacts.data.ContactRef
import fr.librexperia.contacts.logic.ContactIndex
import fr.librexperia.contacts.logic.ContactSummary
import fr.librexperia.contacts.logic.ContactText
import fr.librexperia.contacts.logic.DisplayOrder
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.SearchField
import fr.librexperia.design.glass
import kotlinx.coroutines.launch

private val INDEX_LETTERS = ('A'..'Z').map { it.toString() } + ContactIndex.OTHER_SECTION

@Composable
fun ContactListScreen(
    vm: ContactsViewModel,
    onOpen: (ContactRef) -> Unit,
    onOpenProfile: (ContactRef?) -> Unit,
    onNew: () -> Unit,
    onSettings: () -> Unit,
    onImport: () -> Unit,
) {
    val list by vm.list.collectAsState()
    val query by vm.query.collectAsState()
    val profile by vm.profile.collectAsState()
    val prefs by vm.prefs.collectAsState()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    // Index de l'élément d'en-tête de chaque lettre dans la LazyColumn.
    val fixedItems = if (query.isBlank()) 3 else 2 // titre, recherche, (Ma fiche)
    val sectionIndex = remember(list.sections, fixedItems) {
        var i = fixedItems
        list.sections.associate { s -> (s.letter to i).also { i += 1 + s.contacts.size } }
    }

    val collapsed by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 60 } }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(Modifier.fillMaxSize().background(Libre.colors.background)) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().imePadding(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 24.dp,
                top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 12.dp,
                bottom = navBottom + 24.dp,
            ),
        ) {
            item(key = "title") {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        "Contacts",
                        style = Libre.type.largeTitle.copy(fontWeight = FontWeight.ExtraBold),
                        color = Libre.colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    GlassCircleButton(LibreIcons.Gear, "Réglages", onSettings)
                    GlassCircleButton(LibreIcons.Plus, "Nouveau contact", onNew)
                }
            }
            item(key = "search") {
                SearchField(
                    value = query,
                    onValueChange = { vm.query.value = it },
                    placeholder = "Rechercher",
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                )
            }
            if (query.isBlank()) {
                item(key = "me") {
                    MyCardRow(profile) { onOpenProfile(profile?.let { ContactRef(it.id, it.lookupKey, true) }) }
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
                            onClick = { onOpen(ContactRef(c.id, c.lookupKey)) },
                        )
                    }
                }
            }
            item(key = "footer") {
                when {
                    !list.loaded -> Unit
                    list.total == 0 -> EmptyState(onNew, onImport)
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

        // Barre compacte en verre quand le grand titre a défilé.
        AnimatedVisibility(collapsed, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .glass(RoundedCornerShape(0.dp), appGlass())
                    .statusBarsPadding()
                    .height(44.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Contacts", style = Libre.type.headline, color = Libre.colors.textPrimary)
            }
        }

        if (query.isBlank() && list.sections.isNotEmpty()) {
            AlphabetIndex(
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 2.dp),
                onLetter = { letter ->
                    val target = sectionIndex[letter]
                        ?: INDEX_LETTERS.drop(INDEX_LETTERS.indexOf(letter)).firstNotNullOfOrNull { sectionIndex[it] }
                        ?: list.sections.lastOrNull()?.let { sectionIndex[it.letter] }
                    if (target != null) scope.launch { listState.scrollToItem(target) }
                },
            )
        }
    }
}

@Composable
private fun MyCardRow(profile: ContactSummary?, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp)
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
    }
}

@Composable
private fun ContactRow(contact: ContactSummary, order: DisplayOrder, first: Boolean, last: Boolean, onClick: () -> Unit) {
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
        if (b.isEmpty()) {
            append(a)
        } else if (familyFirst) {
            withStyle(bold) { append(a) }
            append(" ")
            append(b)
        } else {
            append(a)
            if (a.isNotEmpty()) append(" ")
            withStyle(bold) { append(b) }
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (pressed) Libre.colors.cellPressed else Libre.colors.cell)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 46.dp).padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text, style = Libre.type.body, color = Libre.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (contact.starred) {
                androidx.compose.material3.Icon(LibreIcons.Star, contentDescription = "Favori", tint = Libre.colors.yellow, modifier = Modifier.size(14.dp))
            }
        }
        if (!last) Divider()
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
            .width(20.dp)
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
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        INDEX_LETTERS.forEach { l ->
            Text(
                l,
                style = Libre.type.caption.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, lineHeight = 15.sp),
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
