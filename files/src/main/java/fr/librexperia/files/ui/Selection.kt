package fr.librexperia.files.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import fr.librexperia.files.FilesViewModel
import fr.librexperia.files.data.FileItem

/** Sélection multiple d'un écran (mode « Sélectionner »). */
@Stable
class Selection {
    var active by mutableStateOf(false)
    val paths = mutableStateListOf<String>()

    fun toggle(path: String) { if (path in paths) paths.remove(path) else paths.add(path) }
    fun start(path: String? = null) { active = true; if (path != null && path !in paths) paths.add(path) }
    fun end() { active = false; paths.clear() }
}

@Composable
fun rememberSelection(key: Any?): Selection = remember(key) { Selection() }

/** Cache la barre d'onglets pendant la sélection ; le geste retour quitte la sélection. */
@Composable
fun SelectionEffects(vm: FilesViewModel, sel: Selection) {
    LaunchedEffect(sel.active) { vm.hideTabBar = sel.active }
    DisposableEffect(sel) { onDispose { vm.hideTabBar = false } }
    BackHandler(sel.active) { sel.end() }
}

/** Clic sur un élément : bascule dans la sélection, sinon ouvre (aperçu avec balayage dans [siblings]). */
fun clickItem(vm: FilesViewModel, sel: Selection, item: FileItem, siblings: List<FileItem>) {
    if (sel.active) sel.toggle(item.path) else vm.open(item, siblings)
}

/** Appui long : ajoute à la sélection en cours, sinon ouvre le menu contextuel. */
fun longClickItem(vm: FilesViewModel, sel: Selection, dialogs: ItemDialogs, item: FileItem) {
    if (vm.pick != null) {
        if (vm.pick?.multiple == true && !item.isDir) sel.start(item.path)
        return
    }
    if (sel.active) { if (item.path !in sel.paths) sel.paths.add(item.path) } else dialogs.menuFor = listOf(item)
}

/** Bouton « Tout sélectionner / Tout désélectionner » à gauche de l'en-tête. */
@Composable
fun SelectAllButton(sel: Selection, all: List<FileItem>) {
    val every = all.isNotEmpty() && all.all { it.path in sel.paths }
    GlassTextButton(if (every) "Tout désélectionner" else "Tout sélectionner", {
        if (every) sel.paths.clear() else { sel.paths.clear(); sel.paths.addAll(all.map { it.path }) }
    }, bold = false)
}

/** Bouton « Sélectionner / OK » à droite de l'en-tête. */
@Composable
fun SelectToggleButton(sel: Selection) {
    GlassTextButton(if (sel.active) "OK" else "Sélectionner", { if (sel.active) sel.end() else sel.start() })
}

/** Barre d'actions de la sélection : partager, copier, déplacer, tags, compresser, supprimer. */
@Composable
fun BoxScope.SelectionActionsBar(vm: FilesViewModel, sel: Selection, shown: List<FileItem>, dialogs: ItemDialogs) {
    if (!sel.active) return
    val context = LocalContext.current
    val chosen = shown.filter { it.path in sel.paths }
    if (vm.pick != null) {
        SelectionBar(
            enabled = chosen.isNotEmpty(),
            modifier = Modifier.align(Alignment.BottomCenter),
            actions = listOf(SelectionAction(FilesIcons.Check, if (chosen.isEmpty()) "Choisir" else "Choisir (${chosen.size})") { vm.choose(chosen) }),
        )
        return
    }
    SelectionBar(
        enabled = chosen.isNotEmpty(),
        modifier = Modifier.align(Alignment.BottomCenter),
        actions = listOf(
            SelectionAction(FilesIcons.Share, "Partager") { shareFiles(context, vm, chosen) },
            SelectionAction(FilesIcons.Copy, "Copier") { dialogs.transfer = chosen to false },
            SelectionAction(FilesIcons.Browse, "Déplacer") { dialogs.transfer = chosen to true },
            SelectionAction(FilesIcons.Tag, "Tags") { dialogs.tagging = chosen },
            SelectionAction(FilesIcons.Zip, "Compresser") { vm.compress(chosen); sel.end() },
            SelectionAction(FilesIcons.Trash, "Supprimer", destructive = true) { vm.moveToTrash(chosen); sel.end() },
        ),
    )
}
