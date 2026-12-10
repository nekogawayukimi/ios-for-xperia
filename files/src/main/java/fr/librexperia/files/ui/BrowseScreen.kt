package fr.librexperia.files.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import fr.librexperia.design.IconTile
import fr.librexperia.design.Libre
import fr.librexperia.design.SearchField
import fr.librexperia.design.ThemeMode
import fr.librexperia.files.FilesViewModel
import fr.librexperia.files.Route
import fr.librexperia.files.core.Formats
import fr.librexperia.files.data.FileItem
import fr.librexperia.files.data.FilesPrefsSnapshot
import fr.librexperia.files.data.TagStore
import fr.librexperia.files.data.ViewMode
import fr.librexperia.files.data.Volume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

private data class BrowseData(
    val volumes: List<Volume> = emptyList(),
    val trashCount: Int = 0,
    val favorites: List<String> = emptyList(),
    val tags: List<Pair<TagStore.Tag, Int>> = emptyList(),
)

/** Onglet Parcourir : emplacements, favoris et tags (maquette « Fichiers – Parcourir »). */
@Composable
fun BrowseScreen(vm: FilesViewModel, prefs: FilesPrefsSnapshot, themeMode: ThemeMode) {
    val data by produceState(BrowseData(), vm.version) {
        value = withContext(Dispatchers.IO) {
            BrowseData(
                volumes = vm.repo.volumes(),
                trashCount = runCatching { vm.trash.count() }.getOrDefault(0),
                favorites = vm.tags.favorites(),
                tags = vm.tags.tags().map { it to vm.tags.countWith(it.id) },
            )
        }
    }
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<FileItem>?>(null) }
    LaunchedEffect(query, vm.version) {
        if (query.isBlank()) { results = null; return@LaunchedEffect }
        delay(250)
        results = withContext(Dispatchers.IO) { vm.repo.searchEverywhere(query) }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> vm.importUris(uris) }
    val dialogs = rememberItemDialogs()
    var menuOpen by remember { mutableStateOf(false) }
    var tagMenu by remember { mutableStateOf<TagStore.Tag?>(null) }
    var renamingTag by remember { mutableStateOf<TagStore.Tag?>(null) }
    var favMenu by remember { mutableStateOf<String?>(null) }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            ScreenHeader(
                title = "Parcourir",
                actions = { GlassIconButton(FilesIcons.More, "Options", { menuOpen = true }) },
            ) {
                SearchField(query, { query = it }, "Rechercher", Modifier.fillMaxWidth(), glassStyle = barGlass())
            }
        }
        val r = results
        if (r != null) {
            if (r.isEmpty()) item { EmptyState(fr.librexperia.design.LibreIcons.Search, "Aucun résultat", "Aucun fichier ne correspond à « $query ».") }
            else fileItems(
                vm, r, ViewMode.List, false, emptyList(),
                onClick = { vm.open(it) }, onLongClick = { dialogs.menuFor = listOf(it) },
                subtitle = { "${File(it.parentPath).name} · ${subtitleFor(it)}" },
            )
        } else {
            item { SectionTitle("Emplacements") }
            item {
                Cells {
                    data.volumes.forEach { v ->
                        FileCellRow(
                            title = v.label,
                            leading = { IconTile(if (v.primary) FilesIcons.Phone else FilesIcons.SdCard, if (v.primary) Color(0xFF6E7380) else Color(0xFF2EA866)) },
                            value = "${Formats.size(v.free)} libres",
                            chevron = true,
                            dividerInset = 58.dp,
                        ) { vm.push(Route.Folder(v.root.absolutePath)) }
                    }
                    FileCellRow(
                        title = "Google Drive et autres services",
                        subtitle = "Choisir un document à enregistrer ici",
                        leading = { IconTile(FilesIcons.Cloud, Color(0xFF2F7BF6)) },
                        chevron = true,
                        dividerInset = 58.dp,
                    ) { runCatching { picker.launch(arrayOf("*/*")) }.onFailure { vm.toast("Le sélecteur de documents est indisponible.") } }
                    FileCellRow(
                        title = "Supprimés récemment",
                        leading = { IconTile(FilesIcons.Trash, Color(0xFF8E8F98)) },
                        value = if (data.trashCount > 0) data.trashCount.toString() else null,
                        chevron = true,
                        divider = false,
                    ) { vm.push(Route.Trash) }
                }
            }
            if (data.favorites.isNotEmpty()) {
                item { SectionTitle("Favoris") }
                item {
                    Cells {
                        data.favorites.forEachIndexed { i, p ->
                            FileCellRow(
                                title = File(p).name.ifEmpty { p },
                                leading = { IconTile(FilesIcons.FolderFilled, Color(0xFF3D8BFF)) },
                                chevron = true,
                                divider = i < data.favorites.lastIndex,
                                dividerInset = 58.dp,
                                onLongClick = { favMenu = p },
                            ) { vm.push(Route.Folder(p)) }
                        }
                    }
                }
            }
            item { SectionTitle("Tags") }
            item {
                Cells {
                    data.tags.forEachIndexed { i, (t, n) ->
                        FileCellRow(
                            title = t.name,
                            leading = { TagDot(t.color, 14.dp) },
                            value = if (n > 0) n.toString() else null,
                            chevron = true,
                            divider = i < data.tags.lastIndex,
                            dividerInset = 42.dp,
                            onLongClick = { tagMenu = t },
                        ) { vm.push(Route.TagList(t.id)) }
                    }
                }
            }
            item {
                Text(
                    "Appui long sur un tag ou un favori pour le modifier.",
                    style = Libre.type.footnote, color = Libre.colors.textTertiary,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 12.dp),
                )
            }
        }
        item { Spacer(Modifier.height(BottomBarSpace)) }
    }

    ItemDialogsHost(vm, dialogs, showReveal = true)
    if (menuOpen) {
        ActionSheet(
            onDismiss = { menuOpen = false },
            groups = listOf(
                listOf(
                    SheetAction("Apparence sombre", FilesIcons.Moon, checked = themeMode == ThemeMode.Dark) { vm.setTheme(ThemeMode.Dark) },
                    SheetAction("Apparence claire", checked = themeMode == ThemeMode.Light) { vm.setTheme(ThemeMode.Light) },
                    SheetAction("Comme le système", checked = themeMode == ThemeMode.System) { vm.setTheme(ThemeMode.System) },
                ),
                listOf(SheetAction("Afficher les fichiers masqués", FilesIcons.Eye, checked = prefs.showHidden) { vm.setShowHidden(!prefs.showHidden) }),
            ),
        )
    }
    tagMenu?.let { t ->
        ActionSheet(
            onDismiss = { tagMenu = null },
            groups = listOf(
                listOf(SheetAction("Renommer le tag", FilesIcons.Rename) { renamingTag = t }),
                listOf(SheetAction("Supprimer le tag", FilesIcons.Trash, destructive = true) { vm.deleteTag(t.id) }),
            ),
        )
    }
    renamingTag?.let { t ->
        NamePrompt(
            title = "Renommer le tag", initial = t.name, confirmLabel = "OK", keepExtension = false,
            onConfirm = { vm.renameTag(t.id, it); renamingTag = null }, onDismiss = { renamingTag = null },
        )
    }
    favMenu?.let { p ->
        ActionSheet(
            onDismiss = { favMenu = null },
            groups = listOf(listOf(SheetAction("Retirer des favoris", FilesIcons.Star, destructive = true) { vm.setFavorite(p, false) })),
        )
    }
}
