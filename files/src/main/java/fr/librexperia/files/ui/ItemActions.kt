package fr.librexperia.files.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import fr.librexperia.design.Libre
import fr.librexperia.design.glass
import fr.librexperia.files.FilesViewModel
import fr.librexperia.files.core.FileKind
import fr.librexperia.files.core.FileOps
import fr.librexperia.files.core.Formats
import fr.librexperia.files.data.FileItem
import fr.librexperia.files.data.TagStore
import fr.librexperia.files.data.Volumes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Dialogues ouverts depuis les menus d'un élément (un par écran). */
@Stable
class ItemDialogs {
    var menuFor by mutableStateOf<List<FileItem>?>(null)
    var renaming by mutableStateOf<FileItem?>(null)
    var tagging by mutableStateOf<List<FileItem>?>(null)
    var info by mutableStateOf<FileItem?>(null)
    /** Éléments à copier (false) ou à déplacer (true) via la feuille de destination. */
    var transfer by mutableStateOf<Pair<List<FileItem>, Boolean>?>(null)
}

@Composable
fun rememberItemDialogs() = remember { ItemDialogs() }

fun shareFiles(context: Context, vm: FilesViewModel, items: List<FileItem>) {
    val files = items.filter { !it.isDir }.map { it.file }
    if (files.isEmpty()) { vm.toast("Les dossiers ne peuvent pas être partagés : compressez-les d'abord."); return }
    runCatching { context.startActivity(vm.repo.shareIntent(files)) }.onFailure { vm.toast("Aucune app ne peut recevoir ce partage.") }
}

fun openWith(context: Context, vm: FilesViewModel, item: FileItem) {
    runCatching {
        context.startActivity(android.content.Intent.createChooser(vm.repo.viewIntent(item.file), "Ouvrir avec").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure { vm.toast("Aucune app ne sait ouvrir ce fichier.") }
}

/** Actions d'un ou plusieurs éléments, groupées pour le menu contextuel. */
fun itemActions(
    context: Context,
    vm: FilesViewModel,
    items: List<FileItem>,
    dialogs: ItemDialogs,
    showReveal: Boolean,
    afterChange: () -> Unit = {},
): List<List<SheetAction>> {
    val single = items.singleOrNull()
    val open = buildList {
        if (single != null) {
            add(SheetAction(if (single.isDir) "Ouvrir" else "Aperçu", FilesIcons.Eye) { vm.open(single) })
            if (!single.isDir && single.kind != FileKind.Apk) add(SheetAction("Ouvrir avec…", FilesIcons.Open) { openWith(context, vm, single) })
            if (showReveal) add(SheetAction("Afficher dans le dossier", FilesIcons.Browse) { vm.reveal(single) })
        }
    }
    val edit = buildList {
        add(SheetAction("Copier", FilesIcons.Copy) { vm.copy(items); afterChange() })
        add(SheetAction("Copier vers…", FilesIcons.Duplicate) { dialogs.transfer = items to false })
        add(SheetAction("Déplacer…", FilesIcons.Browse) { dialogs.transfer = items to true })
        add(SheetAction("Dupliquer", FilesIcons.Duplicate) { vm.duplicate(items); afterChange() })
        if (single != null) add(SheetAction("Renommer", FilesIcons.Rename) { dialogs.renaming = single })
    }
    val more = buildList {
        add(SheetAction("Tags…", FilesIcons.Tag) { dialogs.tagging = items })
        if (single != null && single.isDir) {
            val fav = vm.tags.isFavorite(single.path)
            add(SheetAction(if (fav) "Retirer des favoris" else "Ajouter aux favoris", if (fav) FilesIcons.StarFilled else FilesIcons.Star) { vm.setFavorite(single.path, !fav) })
        }
        if (single != null && single.extension == "zip") add(SheetAction("Décompresser", FilesIcons.Unzip) { vm.extract(single) })
        add(SheetAction("Compresser", FilesIcons.Zip) { vm.compress(items); afterChange() })
        if (items.any { !it.isDir }) add(SheetAction("Partager", FilesIcons.Share) { shareFiles(context, vm, items) })
        if (single != null) add(SheetAction("Infos", FilesIcons.Info) { dialogs.info = single })
    }
    val danger = listOf(SheetAction("Supprimer", FilesIcons.Trash, destructive = true) { vm.moveToTrash(items); afterChange() })
    return listOf(open, edit, more, danger)
}

/** Affiche le menu contextuel et les dialogues liés (renommer, tags, infos). */
@Composable
fun ItemDialogsHost(vm: FilesViewModel, dialogs: ItemDialogs, showReveal: Boolean = false, afterChange: () -> Unit = {}) {
    val context = LocalContext.current
    dialogs.menuFor?.let { items ->
        ActionSheet(
            onDismiss = { dialogs.menuFor = null },
            groups = itemActions(context, vm, items, dialogs, showReveal, afterChange),
            header = {
                val single = items.singleOrNull()
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (single != null) FileIcon(single, 44.dp) else FileIcon(items.first(), 44.dp)
                    Column {
                        Text(single?.name ?: Formats.selectedCount(items.size), style = Libre.type.bodyStrong, color = Libre.colors.textPrimary, maxLines = 2)
                        if (single != null) Text(subtitleFor(single), style = Libre.type.footnote, color = Libre.colors.textSecondary)
                    }
                }
            },
        )
    }
    dialogs.renaming?.let { item ->
        NamePrompt(
            title = "Renommer", initial = item.name, confirmLabel = "OK", keepExtension = !item.isDir,
            onConfirm = { vm.rename(item, it); dialogs.renaming = null },
            onDismiss = { dialogs.renaming = null },
        )
    }
    dialogs.tagging?.let { items -> TagPicker(vm, items.map { it.path }, onDismiss = { dialogs.tagging = null }) }
    dialogs.info?.let { item -> InfoDialog(vm, item, onDismiss = { dialogs.info = null }) }
    dialogs.transfer?.let { (items, move) ->
        DestinationPicker(vm, items, move, onDismiss = { dialogs.transfer = null; afterChange() })
    }
}

/** Choix des tags d'un ou plusieurs éléments ; reste ouvert pour en cocher plusieurs. */
@Composable
fun TagPicker(vm: FilesViewModel, paths: List<String>, onDismiss: () -> Unit) {
    var tick by remember { mutableStateOf(0) }
    var creating by remember { mutableStateOf(false) }
    val tags = remember(tick, vm.version) { vm.tags.tags() }
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.width(310.dp).glass(RoundedCornerShape(24.dp), barGlass())) {
            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Tags", style = Libre.type.headline, color = Libre.colors.textPrimary, modifier = Modifier.weight(1f))
                Text("OK", style = Libre.type.bodyStrong, color = Libre.colors.accent, modifier = Modifier.clickable(role = Role.Button, onClick = onDismiss).padding(10.dp))
            }
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                tags.forEach { t ->
                    val on = remember(tick, vm.version, t.id) { paths.all { p -> vm.tags.tagsOf(p).any { it.id == t.id } } }
                    Row(
                        Modifier.fillMaxWidth().clickable(role = Role.Checkbox) { vm.setTag(paths, t.id, !on); tick++ }.padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        TagDot(t.color, 14.dp)
                        Text(t.name, style = Libre.type.body, color = Libre.colors.textPrimary, modifier = Modifier.weight(1f))
                        if (on) Icon(FilesIcons.Check, contentDescription = "Coché", tint = Libre.colors.accent, modifier = Modifier.size(18.dp))
                    }
                }
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { creating = true }.padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(fr.librexperia.design.LibreIcons.Plus, contentDescription = null, tint = Libre.colors.accent, modifier = Modifier.size(16.dp))
                    Text("Nouveau tag…", style = Libre.type.body, color = Libre.colors.accent)
                }
            }
        }
    }
    if (creating) {
        NamePrompt(
            title = "Nouveau tag", initial = "", confirmLabel = "Créer", keepExtension = false,
            onConfirm = { name ->
                val color = TagStore.PALETTE[vm.tags.tags().size % TagStore.PALETTE.size]
                vm.addTag(name, color)
                vm.tags.tags().lastOrNull()?.let { vm.setTag(paths, it.id, true) }
                creating = false
                tick++
            },
            onDismiss = { creating = false },
        )
    }
}

/** Fiche « Infos » : type, taille (calculée pour un dossier), dates, emplacement, tags. */
@Composable
fun InfoDialog(vm: FilesViewModel, item: FileItem, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var measured by remember { mutableStateOf<Pair<Long, Int>?>(null) }
    LaunchedEffect(item.path) { measured = withContext(Dispatchers.IO) { runCatching { FileOps.measure(item.file) }.getOrNull() } }
    val volume = remember(item.path) { Volumes.of(context, item.path) }
    val where = remember(item.path) {
        val parent = item.parentPath
        if (volume == null) parent else volume.label + parent.removePrefix(volume.root.absolutePath).replace("/", " › ")
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.width(320.dp).glass(RoundedCornerShape(24.dp), barGlass()).padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FileIcon(item, 84.dp)
            Text(item.name, style = Libre.type.headline, color = Libre.colors.textPrimary, textAlign = TextAlign.Center)
            Text(item.kind.label + if (item.extension.isNotEmpty() && !item.isDir) " (.${item.extension})" else "", style = Libre.type.footnote, color = Libre.colors.textSecondary)
            Box(Modifier.fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
            val m = measured
            InfoLine("Taille", when {
                m == null -> "Calcul…"
                item.isDir -> "${Formats.size(m.first)} · ${m.second} fichier${if (m.second > 1) "s" else ""}"
                else -> "${Formats.size(m.first)} (${"%,d".format(m.first).replace(',', ' ')} octets)"
            })
            InfoLine("Modifié", Formats.full(item.modified))
            InfoLine("Emplacement", where)
            val tags = vm.tags.tagsOf(item.path)
            if (tags.isNotEmpty()) InfoLine("Tags", tags.joinToString(", ") { it.name })
            Text(
                "OK", style = Libre.type.bodyStrong, color = Libre.colors.accent,
                modifier = Modifier.padding(top = 4.dp).clickable(role = Role.Button, onClick = onDismiss).padding(horizontal = 24.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, style = Libre.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = Libre.colors.textSecondary, modifier = Modifier.width(92.dp))
        Text(value, style = Libre.type.footnote, color = Libre.colors.textPrimary, modifier = Modifier.weight(1f))
    }
}
