package fr.librexperia.files.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import fr.librexperia.design.IconTile
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.glass
import fr.librexperia.files.FilesViewModel
import fr.librexperia.files.core.FileOps
import fr.librexperia.files.core.Formats
import fr.librexperia.files.core.Sorting
import fr.librexperia.files.data.FileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Feuille « Copier vers… / Déplacer vers… » : on navigue dans les dossiers (emplacements,
 * favoris, sous-dossiers), on peut en créer un, puis on valide « Copier ici » / « Déplacer ici ».
 */
@Composable
fun DestinationPicker(vm: FilesViewModel, items: List<FileItem>, move: Boolean, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val volumes = remember { vm.repo.volumes() }
    val sources = remember(items) { items.map { File(it.path) } }
    var current by remember { mutableStateOf<String?>(items.firstOrNull()?.parentPath) }
    var refresh by remember { mutableIntStateOf(0) }
    var creating by remember { mutableStateOf(false) }
    val folders by produceState<List<FileItem>?>(null, current, refresh) {
        val c = current
        value = if (c == null) emptyList() else withContext(Dispatchers.IO) {
            vm.repo.list(File(c), showHidden = false).filter { it.isDir }
                .let { list -> Sorting.sort(list, fr.librexperia.files.core.SortOrder()) }
        }
    }
    val volumeOf = { path: String -> volumes.filter { path == it.root.absolutePath || path.startsWith(it.root.absolutePath + "/") }.maxByOrNull { it.root.absolutePath.length } }
    val cur = current
    val curVolume = cur?.let(volumeOf)
    val title = when {
        cur == null -> "Emplacements"
        curVolume != null && curVolume.root.absolutePath == cur -> curVolume.label
        else -> File(cur).name
    }
    val parent: String? = when {
        cur == null -> null
        curVolume != null && curVolume.root.absolutePath == cur -> null
        else -> File(cur).parent
    }
    // On ne peut ni déplacer un dossier dans lui-même, ni « déplacer » au même endroit.
    val invalid = cur == null || sources.any { it.isDirectory && FileOps.isInside(File(cur), it) } ||
        (move && sources.all { it.parent == cur })

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Libre.colors.background).windowInsetsPadding(WindowInsets.safeDrawing)) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                    GlassTextButton("Annuler", onDismiss, bold = false)
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (move) "Déplacer" else "Copier", style = Libre.type.headline, color = Libre.colors.textPrimary)
                        Text(
                            if (items.size == 1) items[0].name else Formats.itemCount(items.size),
                            style = Libre.type.caption, color = Libre.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(96.dp))
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (cur != null) {
                        val backLabel = parent?.let { p -> volumeOf(p)?.takeIf { it.root.absolutePath == p }?.label ?: File(p).name } ?: "Emplacements"
                        GlassTextButton(backLabel, { current = parent }, leading = LibreIcons.ChevronLeft)
                    }
                }
                Text(
                    title, style = Libre.type.title, color = Libre.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
                LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                    if (cur == null) {
                        item { SectionTitle("Emplacements") }
                        item {
                            Cells {
                                volumes.forEachIndexed { i, v ->
                                    FileCellRow(
                                        title = v.label,
                                        leading = { IconTile(if (v.primary) FilesIcons.Phone else FilesIcons.SdCard, if (v.primary) Color(0xFF6E7380) else Color(0xFF2EA866)) },
                                        value = "${Formats.size(v.free)} libres", chevron = true, divider = i < volumes.lastIndex, dividerInset = 58.dp,
                                    ) { current = v.root.absolutePath }
                                }
                            }
                        }
                        val favs = vm.tags.favorites()
                        if (favs.isNotEmpty()) {
                            item { SectionTitle("Favoris") }
                            item {
                                Cells {
                                    favs.forEachIndexed { i, p ->
                                        FileCellRow(
                                            title = File(p).name, leading = { IconTile(FilesIcons.FolderFilled, Color(0xFF3D8BFF)) },
                                            chevron = true, divider = i < favs.lastIndex, dividerInset = 58.dp,
                                        ) { current = p }
                                    }
                                }
                            }
                        }
                    } else {
                        val list = folders
                        when {
                            list == null -> item { Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Libre.colors.textSecondary) } }
                            list.isEmpty() -> item {
                                Text(
                                    "Aucun sous-dossier.", style = Libre.type.callout, color = Libre.colors.textSecondary,
                                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                )
                            }
                            else -> itemsIndexed(list, key = { _, it -> it.path }) { i, f ->
                                val blocked = sources.any { it.absolutePath == f.path }
                                Box(Modifier.padding(horizontal = 16.dp).clip(rowShape(i, list.size)).background(Libre.colors.cell)) {
                                    FileCellRow(
                                        title = f.name,
                                        subtitle = subtitleFor(f),
                                        leading = { FileIcon(f, 36.dp) },
                                        chevron = !blocked,
                                        divider = i < list.lastIndex,
                                        titleColor = if (blocked) Libre.colors.textTertiary else Libre.colors.textPrimary,
                                        dividerInset = 64.dp,
                                    ) { if (!blocked) current = f.path }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(24.dp)) }
                }
                Row(
                    Modifier.padding(12.dp).fillMaxWidth().glass(RoundedCornerShape(30.dp), barGlass()).padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        Modifier.height(44.dp).clip(CircleShape).clickable(enabled = cur != null, role = Role.Button) { creating = true }.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(FilesIcons.FolderPlus, contentDescription = null, tint = if (cur != null) Libre.colors.accent else Libre.colors.textTertiary, modifier = Modifier.size(20.dp))
                        Text("Nouveau dossier", style = Libre.type.callout, color = if (cur != null) Libre.colors.accent else Libre.colors.textTertiary)
                    }
                    Spacer(Modifier.weight(1f))
                    Row(
                        Modifier.height(44.dp).clip(CircleShape)
                            .background(if (invalid) Libre.colors.fill else Libre.colors.accent)
                            .clickable(enabled = !invalid, role = Role.Button) {
                                vm.transfer(items, File(cur!!), move)
                                onDismiss()
                            }
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (move) "Déplacer ici" else "Copier ici",
                            style = Libre.type.bodyStrong.copy(fontWeight = FontWeight.SemiBold),
                            color = if (invalid) Libre.colors.textTertiary else Color.White,
                        )
                    }
                }
            }
        }
    }
    if (creating && cur != null) {
        NamePrompt(
            title = "Nouveau dossier", initial = "Nouveau dossier", confirmLabel = "Créer", keepExtension = false,
            onConfirm = { name ->
                creating = false
                scope.launch {
                    val made = withContext(Dispatchers.IO) { runCatching { FileOps.createFolder(File(cur), name) } }
                    made.onSuccess { current = it.absolutePath; refresh++ }.onFailure { vm.toast(it.message ?: "Impossible de créer le dossier.") }
                }
            },
            onDismiss = { creating = false },
        )
    }
}
