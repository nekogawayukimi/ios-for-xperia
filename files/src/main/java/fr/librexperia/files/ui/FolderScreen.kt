package fr.librexperia.files.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import fr.librexperia.design.Libre
import fr.librexperia.design.SearchField
import fr.librexperia.design.glass
import fr.librexperia.files.FilesViewModel
import fr.librexperia.files.core.Formats
import fr.librexperia.files.core.Sorting
import fr.librexperia.files.data.FileItem
import fr.librexperia.files.data.FilesPrefsSnapshot
import fr.librexperia.files.data.ViewMode
import fr.librexperia.files.data.Volumes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/** Forme d'une ligne dans un groupe arrondi selon sa position. */
fun rowShape(index: Int, count: Int): Shape {
    val r = 22.dp
    return when {
        count == 1 -> RoundedCornerShape(r)
        index == 0 -> RoundedCornerShape(topStart = r, topEnd = r)
        index == count - 1 -> RoundedCornerShape(bottomStart = r, bottomEnd = r)
        else -> RoundedCornerShape(0.dp)
    }
}

/** Liste ou grille d'éléments, partagée par Dossier, Tags et résultats de recherche. */
fun LazyListScope.fileItems(
    vm: FilesViewModel,
    items: List<FileItem>,
    mode: ViewMode,
    selecting: Boolean,
    selected: List<String>,
    onClick: (FileItem) -> Unit,
    onLongClick: (FileItem) -> Unit,
    subtitle: (FileItem) -> String = { subtitleFor(it) },
) {
    val cut = vm.clip?.takeIf { it.cut }?.paths?.toSet().orEmpty()
    if (mode == ViewMode.Grid) {
        items(items.chunked(3), key = { row -> "g:" + row.first().path }) { row ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { item ->
                    FileGridCell(
                        item, vm.tags.tagsOf(item.path), selecting, item.path in selected, item.path in cut,
                        onClick = { onClick(item) }, onLongClick = { onLongClick(item) },
                    )
                }
                repeat(3 - row.size) { Spacer(Modifier.width(110.dp)) }
            }
        }
    } else {
        itemsIndexed(items, key = { _, it -> "l:" + it.path }) { i, item ->
            Box(Modifier.padding(horizontal = 16.dp).clip(rowShape(i, items.size)).background(Libre.colors.cell)) {
                FileListRow(
                    item, vm.tags.tagsOf(item.path), selecting, item.path in selected, item.path in cut,
                    onClick = { onClick(item) }, onLongClick = { onLongClick(item) },
                    subtitle = subtitle(item), divider = i < items.lastIndex,
                )
            }
        }
    }
}

@Composable
fun FolderScreen(vm: FilesViewModel, path: String, prefs: FilesPrefsSnapshot, backLabel: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val dir = remember(path) { File(path) }
    val volume = remember(path, vm.version) { Volumes.of(context, path) }
    val title = if (volume != null && volume.root.absolutePath == path) volume.label else dir.name
    var items by remember(path) { mutableStateOf<List<FileItem>?>(null) }
    LaunchedEffect(path, vm.version, prefs.showHidden) {
        items = withContext(Dispatchers.IO) { vm.repo.list(dir, prefs.showHidden) }
    }
    var query by rememberSaveable(path) { mutableStateOf("") }
    var results by remember(path) { mutableStateOf<List<FileItem>?>(null) }
    LaunchedEffect(query, vm.version) {
        if (query.isBlank()) { results = null; return@LaunchedEffect }
        delay(250)
        results = withContext(Dispatchers.IO) { vm.repo.searchIn(dir, query, prefs.showHidden) }
    }
    var selecting by remember(path) { mutableStateOf(false) }
    val selected = remember(path) { mutableStateListOf<String>() }
    LaunchedEffect(selecting) { vm.hideTabBar = selecting }
    DisposableEffect(path) { onDispose { vm.hideTabBar = false } }
    BackHandler(selecting) { selecting = false; selected.clear() }
    LaunchedEffect(vm.version) { if (selecting) selected.retainAll { File(it).exists() } }

    val shown = remember(items, results, prefs.sort) { Sorting.sort(results ?: items.orEmpty(), prefs.sort) }
    val dialogs = rememberItemDialogs()
    var menuOpen by remember { mutableStateOf(false) }
    var newFolder by remember { mutableStateOf(false) }
    val endSelection = { selecting = false; selected.clear() }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize()) {
            item(key = "header") {
                ScreenHeader(
                    title = if (selecting) Formats.selectedCount(selected.size) else title,
                    backLabel = backLabel,
                    onBack = onBack,
                    leading = if (selecting) {
                        {
                            val all = shown.isNotEmpty() && selected.size == shown.size
                            GlassTextButton(if (all) "Tout désélectionner" else "Tout sélectionner", {
                                if (all) selected.clear() else { selected.clear(); selected.addAll(shown.map { it.path }) }
                            }, bold = false)
                        }
                    } else null,
                    actions = {
                        if (!selecting) GlassIconButton(FilesIcons.More, "Options", { menuOpen = true })
                        GlassTextButton(if (selecting) "OK" else "Sélectionner", { if (selecting) endSelection() else selecting = true })
                    },
                ) {
                    SearchField(query, { query = it }, "Rechercher dans « $title »", Modifier.fillMaxWidth(), glassStyle = barGlass())
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 6.dp)) {
                        SortChips(prefs.sort) { vm.setSort(it) }
                    }
                }
            }
            val list = items
            when {
                list == null -> item { Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Libre.colors.textSecondary) } }
                shown.isEmpty() && results != null -> item { EmptyState(fr.librexperia.design.LibreIcons.Search, "Aucun résultat", "Rien ne correspond à « $query » dans ce dossier.") }
                shown.isEmpty() -> item { EmptyState(FilesIcons.Browse, "Dossier vide", "Collez ou déplacez des fichiers ici, ou créez un dossier avec le bouton ⋯.") }
                else -> fileItems(
                    vm, shown, if (results != null) ViewMode.List else prefs.viewMode, selecting, selected,
                    onClick = { item ->
                        if (selecting) { if (item.path in selected) selected.remove(item.path) else selected.add(item.path) } else vm.open(item)
                    },
                    onLongClick = { item ->
                        if (selecting) { if (item.path !in selected) selected.add(item.path) } else dialogs.menuFor = listOf(item)
                    },
                    subtitle = { if (results != null) "${it.parentPath.removePrefix(path).trimStart('/').ifEmpty { title }} · ${subtitleFor(it)}" else subtitleFor(it) },
                )
            }
            if (list != null) {
                item(key = "footer") {
                    val free = volume?.free
                    Text(
                        Formats.itemCount(shown.size) + if (free != null) " · ${Formats.size(free)} disponibles" else "",
                        style = Libre.type.footnote, color = Libre.colors.textSecondary,
                        modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
            item(key = "space") { Spacer(Modifier.height(BottomBarSpace)) }
        }

        if (selecting) {
            val chosen = shown.filter { it.path in selected }
            SelectionBar(
                enabled = chosen.isNotEmpty(),
                modifier = Modifier.align(Alignment.BottomCenter),
                actions = listOf(
                    SelectionAction(FilesIcons.Share, "Partager") { shareFiles(context, vm, chosen) },
                    SelectionAction(FilesIcons.Copy, "Copier") { vm.copy(chosen); endSelection() },
                    SelectionAction(FilesIcons.Cut, "Déplacer") { vm.cut(chosen); endSelection() },
                    SelectionAction(FilesIcons.Tag, "Tags") { dialogs.tagging = chosen },
                    SelectionAction(FilesIcons.Zip, "Compresser") { vm.compress(chosen); endSelection() },
                    SelectionAction(FilesIcons.Trash, "Supprimer", destructive = true) { vm.moveToTrash(chosen); endSelection() },
                ),
            )
        }
    }

    ItemDialogsHost(vm, dialogs)
    if (menuOpen) {
        val fav = vm.tags.isFavorite(path)
        ActionSheet(
            onDismiss = { menuOpen = false },
            groups = listOf(
                buildList {
                    add(SheetAction("Nouveau dossier", FilesIcons.FolderPlus) { newFolder = true })
                    if (vm.clip != null) add(SheetAction("Coller ici", FilesIcons.Paste) { vm.paste(dir) })
                    add(SheetAction("Sélectionner", FilesIcons.Select) { selecting = true })
                },
                listOf(
                    SheetAction("Icônes", FilesIcons.Grid, checked = prefs.viewMode == ViewMode.Grid) { vm.setViewMode(ViewMode.Grid) },
                    SheetAction("Liste", FilesIcons.ListView, checked = prefs.viewMode == ViewMode.List) { vm.setViewMode(ViewMode.List) },
                ),
                listOf(
                    SheetAction(if (fav) "Retirer des favoris" else "Ajouter aux favoris", if (fav) FilesIcons.StarFilled else FilesIcons.Star) { vm.setFavorite(path, !fav) },
                    SheetAction("Afficher les fichiers masqués", FilesIcons.Eye, checked = prefs.showHidden) { vm.setShowHidden(!prefs.showHidden) },
                ),
            ),
        )
    }
    if (newFolder) {
        NamePrompt(
            title = "Nouveau dossier", initial = "Nouveau dossier", confirmLabel = "Créer", keepExtension = false,
            onConfirm = { vm.newFolder(dir, it); newFolder = false },
            onDismiss = { newFolder = false },
        )
    }
}

data class SelectionAction(val icon: androidx.compose.ui.graphics.vector.ImageVector, val label: String, val destructive: Boolean = false, val onClick: () -> Unit)

/** Barre flottante d'actions de la sélection multiple (remplace la barre d'onglets). */
@Composable
fun SelectionBar(enabled: Boolean, actions: List<SelectionAction>, modifier: Modifier = Modifier) {
    Row(
        modifier
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 12.dp, end = 12.dp, bottom = 16.dp)
            .fillMaxWidth()
            .height(64.dp)
            .glass(RoundedCornerShape(32.dp), barGlass())
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        actions.forEach { a ->
            val color = when {
                !enabled -> Libre.colors.textTertiary
                a.destructive -> Libre.colors.red
                else -> Libre.colors.accent
            }
            androidx.compose.foundation.layout.Column(
                Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).clickable(enabled = enabled, role = Role.Button, onClick = a.onClick).padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(a.icon, contentDescription = a.label, tint = color, modifier = Modifier.size(22.dp))
                Text(a.label, style = Libre.type.caption, color = color, maxLines = 1)
            }
        }
    }
}
