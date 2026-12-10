package fr.librexperia.files.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fr.librexperia.design.Libre
import fr.librexperia.design.SearchField
import fr.librexperia.files.FilesViewModel
import fr.librexperia.files.core.Formats
import fr.librexperia.files.core.Sorting
import fr.librexperia.files.data.FileItem
import fr.librexperia.files.data.FilesPrefsSnapshot
import fr.librexperia.files.data.TrashStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class FeedKind { Recents, Shared }

/** Onglets Récents et Partagés : fichiers groupés par période (maquette « Fichiers – Récents »). */
@Composable
fun FeedScreen(vm: FilesViewModel, kind: FeedKind) {
    val all by produceState<List<FileItem>?>(null, vm.version, kind) {
        value = withContext(Dispatchers.IO) { if (kind == FeedKind.Recents) vm.repo.recents(vm.opened.all()) else vm.repo.shared() }
    }
    var query by rememberSaveable(kind) { mutableStateOf("") }
    val dialogs = rememberItemDialogs()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> vm.importUris(uris) }
    val filtered = remember(all, query) {
        val q = query.trim().lowercase()
        all.orEmpty().filter { q.isEmpty() || it.name.lowercase().contains(q) }
    }
    val groups = remember(filtered) { filtered.groupBy { Formats.period(it.modified) }.toSortedMap() }
    val sel = rememberSelection(kind)
    SelectionEffects(vm, sel)
    var menu by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            ScreenHeader(
                title = when {
                    sel.active -> Formats.selectedCount(sel.paths.size)
                    kind == FeedKind.Recents -> "Récents"
                    else -> "Partagés"
                },
                leading = if (sel.active) { { SelectAllButton(sel, filtered) } } else null,
                actions = {
                    if (!sel.active) {
                        if (kind == FeedKind.Shared) GlassIconButton(FilesIcons.Download, "Importer depuis un service", { runCatching { picker.launch(arrayOf("*/*")) } })
                        if (kind == FeedKind.Recents) GlassIconButton(FilesIcons.More, "Options", { menu = true })
                    }
                    if (filtered.isNotEmpty() || sel.active) SelectToggleButton(sel)
                },
            ) {
                SearchField(query, { query = it }, "Rechercher", Modifier.fillMaxWidth(), glassStyle = barGlass())
            }
        }
        when {
            all == null -> item { Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Libre.colors.textSecondary) } }
            filtered.isEmpty() && query.isNotBlank() -> item { EmptyState(fr.librexperia.design.LibreIcons.Search, "Aucun résultat", "Rien ne correspond à « $query ».") }
            filtered.isEmpty() && kind == FeedKind.Recents -> item { EmptyState(FilesIcons.Recents, "Aucun fichier récent", "Les fichiers que vous créez ou téléchargez apparaîtront ici.") }
            filtered.isEmpty() -> item {
                EmptyState(
                    FilesIcons.Shared, "Rien de partagé pour l'instant",
                    "Les fichiers reçus par Bluetooth, Quick Share, messageries ou « Enregistrer dans Fichiers » apparaissent ici.",
                )
            }
            else -> groups.forEach { (period, list) ->
                item(key = "h:${period.name}") { SectionTitle(period.title) }
                itemsIndexed(list, key = { _, it -> "${period.name}:${it.path}" }) { i, item ->
                    Box(Modifier.padding(horizontal = 16.dp).clip(rowShape(i, list.size)).background(Libre.colors.cell)) {
                        FileListRow(
                            item, vm.tags.tagsOf(item.path), sel.active, item.path in sel.paths, vm.pick != null && !vm.accepts(item),
                            onClick = { clickItem(vm, sel, item, filtered) },
                            onLongClick = { longClickItem(vm, sel, dialogs, item) },
                            subtitle = "${Formats.relative(item.modified)} · ${folderLabel(item)} · ${Formats.size(item.size)}",
                            divider = i < list.lastIndex,
                        )
                    }
                }
            }
        }
        item { BottomSpacer() }
    }
    SelectionActionsBar(vm, sel, filtered, dialogs)
    }
    ItemDialogsHost(vm, dialogs, showReveal = true, afterChange = { sel.end() })
    if (menu) {
        ActionSheet(
            onDismiss = { menu = false },
            groups = listOf(listOf(SheetAction("Effacer l'historique des fichiers ouverts", FilesIcons.Restore) { vm.clearOpenedHistory() })),
        )
    }
}

/** Nom lisible du dossier parent (« Téléchargements » pour Download, etc.). */
fun folderLabel(item: FileItem): String = when (val n = File(item.parentPath).name) {
    "Download" -> "Téléchargements"
    "Documents" -> "Documents"
    "Pictures" -> "Images"
    "Screenshots" -> "Captures"
    "Camera" -> "Appareil photo"
    "Movies" -> "Vidéos"
    "Music" -> "Musique"
    "Recordings" -> "Enregistrements"
    "0" -> "Sur ce téléphone"
    else -> n
}

/** Éléments portant un tag. */
@Composable
fun TagScreen(vm: FilesViewModel, tagId: String, prefs: FilesPrefsSnapshot, backLabel: String, onBack: () -> Unit) {
    val tag = remember(tagId, vm.version) { vm.tags.tag(tagId) }
    val items by produceState<List<FileItem>?>(null, tagId, vm.version) {
        value = withContext(Dispatchers.IO) { vm.tags.pathsWith(tagId).map { FileItem.of(File(it)) } }
    }
    val dialogs = rememberItemDialogs()
    val shown = remember(items, prefs.sort) { Sorting.sort(items.orEmpty(), prefs.sort) }
    val sel = rememberSelection(tagId)
    SelectionEffects(vm, sel)
    val columns = gridColumns()
    Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            ScreenHeader(
                title = if (sel.active) Formats.selectedCount(sel.paths.size) else tag?.name ?: "Tag",
                backLabel = backLabel, onBack = onBack,
                leading = if (sel.active) { { SelectAllButton(sel, shown) } } else null,
                actions = { if (shown.isNotEmpty() || sel.active) SelectToggleButton(sel) },
                titleAccessory = { if (tag != null && !sel.active) TagDot(tag.color, 18.dp) },
            ) {
                SortChips(prefs.sort) { vm.setSort(it) }
            }
        }
        if (items != null && shown.isEmpty()) {
            item { EmptyState(FilesIcons.Tag, "Aucun élément", "Ajoutez ce tag depuis le menu d'un fichier (appui long › Tags).") }
        } else {
            fileItems(vm, shown, prefs.viewMode, sel, dialogs, columns)
        }
        item { BottomSpacer() }
    }
    SelectionActionsBar(vm, sel, shown, dialogs)
    }
    ItemDialogsHost(vm, dialogs, showReveal = true, afterChange = { sel.end() })
}

/** « Supprimés récemment » : récupérer ou supprimer définitivement ; effacement auto après 30 jours. */
@Composable
fun TrashScreen(vm: FilesViewModel, backLabel: String, onBack: () -> Unit) {
    val entries by produceState<List<TrashStore.Entry>?>(null, vm.version) {
        value = withContext(Dispatchers.IO) { runCatching { vm.trash.entries() }.getOrDefault(emptyList()) }
    }
    var menu by remember { mutableStateOf(false) }
    var entryMenu by remember { mutableStateOf<TrashStore.Entry?>(null) }
    var confirmForever by remember { mutableStateOf<List<TrashStore.Entry>?>(null) }
    val list = entries.orEmpty()

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            ScreenHeader(
                title = "Supprimés récemment", backLabel = backLabel, onBack = onBack,
                actions = { if (list.isNotEmpty()) GlassIconButton(FilesIcons.More, "Options", { menu = true }) },
            ) {
                Text(
                    "Les éléments sont supprimés définitivement après ${TrashStore.RETENTION_DAYS} jours.",
                    style = Libre.type.footnote, color = Libre.colors.textSecondary,
                )
            }
        }
        if (entries != null && list.isEmpty()) {
            item { EmptyState(FilesIcons.Trash, "Aucun élément", "Les fichiers supprimés restent ici 30 jours avant d'être effacés.") }
        }
        itemsIndexed(list, key = { _, e -> e.id }) { i, e ->
            val item = FileItem(e.trashPath, e.name, e.isDir, e.size, e.deletedAt)
            Box(Modifier.padding(horizontal = 16.dp).padding(top = if (i == 0) 12.dp else 0.dp).clip(rowShape(i, list.size)).background(Libre.colors.cell)) {
                val days = e.daysLeft()
                FileListRow(
                    item, emptyList(), false, false, false,
                    onClick = { entryMenu = e }, onLongClick = { entryMenu = e },
                    subtitle = (if (days <= 1) "Moins d'un jour" else "$days jours") + " · " + Formats.size(e.size),
                    divider = i < list.lastIndex,
                )
            }
        }
        item { BottomSpacer() }
    }

    if (menu) {
        ActionSheet(
            onDismiss = { menu = false },
            groups = listOf(
                listOf(SheetAction("Tout récupérer", FilesIcons.Restore) { vm.restore(list) }),
                listOf(SheetAction("Tout supprimer", FilesIcons.Trash, destructive = true) { confirmForever = list }),
            ),
        )
    }
    entryMenu?.let { e ->
        ActionSheet(
            onDismiss = { entryMenu = null },
            header = {
                Text(e.name, style = Libre.type.bodyStrong, color = Libre.colors.textPrimary, maxLines = 2)
            },
            groups = listOf(
                listOf(SheetAction("Récupérer", FilesIcons.Restore) { vm.restore(listOf(e)) }),
                listOf(SheetAction("Supprimer définitivement", FilesIcons.Trash, destructive = true) { confirmForever = listOf(e) }),
            ),
        )
    }
    confirmForever?.let { targets ->
        LibreAlert(
            title = if (targets.size == 1) "Supprimer « ${targets[0].name} » ?" else "Supprimer ${targets.size} éléments ?",
            message = "Cette action est irréversible.",
            confirmLabel = "Supprimer", destructive = true,
            onConfirm = {
                if (targets.size == list.size) vm.emptyTrash() else vm.deleteForever(targets)
                confirmForever = null
            },
            onDismiss = { confirmForever = null },
        )
    }
}

@Suppress("unused")
private val keepTextAlign = TextAlign.Center
