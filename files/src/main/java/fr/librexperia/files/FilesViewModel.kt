package fr.librexperia.files

import android.app.Application
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.librexperia.data.LibreSettings
import fr.librexperia.design.ThemeMode
import fr.librexperia.files.core.FileOps
import fr.librexperia.files.core.SortOrder
import fr.librexperia.files.core.ZipTools
import fr.librexperia.files.data.FileItem
import fr.librexperia.files.data.FileRepository
import fr.librexperia.files.data.FilesPrefs
import fr.librexperia.files.data.Importer
import fr.librexperia.files.data.OpenedStore
import fr.librexperia.files.data.TagStore
import fr.librexperia.files.data.TrashStore
import fr.librexperia.files.data.ViewMode
import fr.librexperia.files.data.Volumes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class Tab(val label: String) { Recents("Récents"), Shared("Partagés"), Browse("Parcourir") }

sealed interface Route {
    data object Root : Route
    data class Folder(val path: String) : Route
    data class TagList(val tagId: String) : Route
    data object Trash : Route
}

/** Aperçu ouvert : la liste dans laquelle on peut balayer et la position de départ. */
data class PreviewRequest(val items: List<FileItem>, val index: Int) {
    val current: FileItem? get() = items.getOrNull(index)
}

/** Mode « choisir un fichier » pour une autre app (ACTION_GET_CONTENT). */
data class PickMode(val mimeTypes: List<String>, val multiple: Boolean)

/** Presse-papiers interne : copier/couper puis coller dans un autre dossier. */
data class Clip(val paths: List<String>, val cut: Boolean)

class FilesViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx = app
    val trash = TrashStore { Volumes.list(app).map { it.root } }
    val tags = TagStore(File(app.filesDir, "tags.json"))
    val repo = FileRepository(app, trash)
    val prefs = FilesPrefs(app)
    val settings = LibreSettings(app)

    var tab by mutableStateOf(Tab.Browse)
        private set
    private val stacks: Map<Tab, SnapshotStateList<Route>> = Tab.entries.associateWith { mutableStateListOf<Route>(Route.Root) }
    val stack: SnapshotStateList<Route> get() = stacks.getValue(tab)

    /** Incrémenté après chaque changement : les écrans rechargent leur contenu. */
    var version by mutableIntStateOf(0)
        private set
    var clip by mutableStateOf<Clip?>(null)
    var busy by mutableStateOf<String?>(null)
        private set
    var preview by mutableStateOf<PreviewRequest?>(null)
    val opened = OpenedStore(File(app.filesDir, "opened.json"))
    var hideTabBar by mutableStateOf(false)

    /** Non nul quand l'app a été ouverte par une autre pour choisir un fichier. */
    var pick by mutableStateOf<PickMode?>(null)
    var onPicked: ((List<FileItem>) -> Unit)? = null
    var onPickCancelled: (() -> Unit)? = null

    fun accepts(item: FileItem): Boolean {
        val p = pick ?: return true
        if (item.isDir) return false
        val mime = repo.mime(item.file)
        return p.mimeTypes.isEmpty() || p.mimeTypes.any { pattern ->
            pattern == "*/*" || pattern == mime || (pattern.endsWith("/*") && mime.startsWith(pattern.removeSuffix("*")))
        }
    }

    fun choose(items: List<FileItem>) {
        val ok = items.filter { accepts(it) }
        if (ok.isEmpty()) { toast("Ce type de fichier n'est pas accepté ici."); return }
        ok.forEach { recordOpened(it.path) }
        onPicked?.invoke(ok)
    }

    init {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { tags.seedFavorites(repo.defaultFavorites()) }
            runCatching { trash.purge() }
            withContext(Dispatchers.Main) { bump() }
        }
    }

    fun bump() { version++ }

    fun selectTab(t: Tab) {
        if (t == tab) {
            val s = stacks.getValue(t)
            while (s.size > 1) s.removeAt(s.lastIndex)
        }
        tab = t
        hideTabBar = false
    }

    fun push(route: Route) { stack.add(route) }

    fun back(): Boolean {
        if (preview != null) { preview = null; return true }
        if (stack.size > 1) { stack.removeAt(stack.lastIndex); hideTabBar = false; return true }
        return false
    }

    fun open(item: FileItem) = open(item, listOf(item))

    /** Ouvre [item] ; dans l'aperçu, on balaie entre les fichiers de [siblings]. */
    fun open(item: FileItem, siblings: List<FileItem>) {
        if (item.isDir) { push(Route.Folder(item.path)); return }
        if (pick != null) { choose(listOf(item)); return }
        showPreview(item, siblings)
    }

    private fun showPreview(item: FileItem, siblings: List<FileItem>) {
        val files = siblings.filter { !it.isDir }.ifEmpty { listOf(item) }
        val index = files.indexOfFirst { it.path == item.path }
        preview = if (index >= 0) PreviewRequest(files, index) else PreviewRequest(listOf(item), 0)
        recordOpened(item.path)
    }

    fun recordOpened(path: String) {
        viewModelScope.launch(Dispatchers.IO) { runCatching { opened.record(path) } }
    }

    /** Retire des fichiers de l'aperçu ouvert (après suppression) ; le ferme s'il n'en reste aucun. */
    private fun dropFromPreview(paths: Set<String>) {
        val p = preview ?: return
        val left = p.items.filter { it.path !in paths }
        preview = if (left.isEmpty()) null else PreviewRequest(left, p.index.coerceAtMost(left.lastIndex))
    }

    /** Ouvre le dossier qui contient [item] dans l'onglet Parcourir. */
    fun reveal(item: FileItem) {
        preview = null
        tab = Tab.Browse
        val s = stacks.getValue(Tab.Browse)
        s.clear()
        s.add(Route.Root)
        s.add(Route.Folder(item.parentPath))
    }

    fun toast(msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

    private fun run(label: String, done: String? = null, block: suspend () -> Unit) {
        viewModelScope.launch {
            busy = label
            try {
                withContext(Dispatchers.IO) { block() }
                if (done != null) toast(done)
            } catch (e: Exception) {
                toast(e.message ?: "L'opération a échoué.")
            } finally {
                busy = null
                bump()
            }
        }
    }

    // --- Préférences ---

    fun setViewMode(mode: ViewMode) = viewModelScope.launch { prefs.setViewMode(mode) }
    fun setSort(order: SortOrder) = viewModelScope.launch { prefs.setSort(order) }
    fun setShowHidden(on: Boolean) = viewModelScope.launch { prefs.setShowHidden(on); bump() }
    fun setTheme(mode: ThemeMode) = viewModelScope.launch { settings.setThemeMode(mode) }

    // --- Opérations ---

    fun moveToTrash(items: List<FileItem>) {
        val n = items.size
        run("Suppression…", if (n == 1) "« ${items[0].name} » est dans Supprimés récemment." else "$n éléments placés dans Supprimés récemment.") {
            items.forEach {
                trash.trash(it.file)
                tags.onDeleted(it.path)
            }
            repo.notifyChanged(*items.map { it.file }.toTypedArray())
        }
        dropFromPreview(items.mapTo(HashSet()) { it.path })
    }

    fun rename(item: FileItem, newName: String) = run("Renommage…") {
        val target = FileOps.rename(item.file, newName.trim())
        tags.onMoved(item.path, target.absolutePath)
        opened.onMoved(item.path, target.absolutePath)
        repo.notifyChanged(item.file, target)
    }

    fun newFolder(dir: File, name: String) = run("Création…") { FileOps.createFolder(dir, name.trim()) }

    fun duplicate(items: List<FileItem>) = run("Duplication…") {
        items.forEach { repo.notifyChanged(FileOps.duplicate(it.file)) }
    }

    fun compress(items: List<FileItem>) = run("Compression…") {
        val dest = items.first().file.parentFile ?: throw FileOps.OpException("Dossier inaccessible.")
        val zip = ZipTools.compress(items.map { it.file }, dest)
        repo.notifyChanged(zip)
        withContext(Dispatchers.Main) { toast("« ${zip.name} » créé.") }
    }

    fun extract(item: FileItem) = run("Décompression…") {
        val out = ZipTools.extract(item.file)
        withContext(Dispatchers.Main) {
            toast("Décompressé dans « ${out.name} ».")
            if (preview?.current?.path == item.path) {
                preview = null
                if (tab == Tab.Browse) push(Route.Folder(out.absolutePath))
            }
        }
    }

    fun copy(items: List<FileItem>) {
        clip = Clip(items.map { it.path }, cut = false)
    }

    fun cut(items: List<FileItem>) {
        clip = Clip(items.map { it.path }, cut = true)
    }

    fun paste(destDir: File) {
        val c = clip ?: return
        run(if (c.cut) "Déplacement…" else "Copie…", if (c.cut) "Déplacé." else "Copié.") {
            for (p in c.paths) {
                val src = File(p)
                if (c.cut) {
                    val target = FileOps.moveInto(src, destDir)
                    tags.onMoved(src.absolutePath, target.absolutePath)
                    opened.onMoved(src.absolutePath, target.absolutePath)
                    repo.notifyChanged(src, target)
                } else {
                    repo.notifyChanged(FileOps.copyInto(src, destDir))
                }
            }
            withContext(Dispatchers.Main) { clip = null }
        }
    }

    /** Copie ou déplace [items] dans [dest] (feuille « Copier vers… » / « Déplacer vers… »). */
    fun transfer(items: List<FileItem>, dest: File, move: Boolean) {
        val n = items.size
        val where = dest.name.ifEmpty { "la destination" }
        run(if (move) "Déplacement…" else "Copie…", (if (n == 1) "« ${items[0].name} » " else "$n éléments ") + (if (move) "déplacé" else "copié") + (if (n > 1) "s" else "") + " dans « $where ».") {
            for (it in items) {
                val src = it.file
                if (move) {
                    val target = FileOps.moveInto(src, dest)
                    tags.onMoved(src.absolutePath, target.absolutePath)
                    opened.onMoved(src.absolutePath, target.absolutePath)
                    repo.notifyChanged(src, target)
                } else {
                    repo.notifyChanged(FileOps.copyInto(src, dest))
                }
            }
        }
    }

    fun clearOpenedHistory() {
        viewModelScope.launch(Dispatchers.IO) { opened.clear(); withContext(Dispatchers.Main) { bump() } }
    }

    fun setTagColor(id: String, color: Long) { tags.setColor(id, color); bump() }

    fun setFavorite(path: String, on: Boolean) {
        tags.setFavorite(path, on)
        toast(if (on) "Ajouté aux favoris." else "Retiré des favoris.")
        bump()
    }

    fun setTag(paths: List<String>, tagId: String, on: Boolean) {
        paths.forEach { tags.setTag(it, tagId, on) }
        bump()
    }

    fun renameTag(id: String, name: String) { tags.renameTag(id, name); bump() }
    fun addTag(name: String, color: Long) { tags.addTag(name, color); bump() }
    fun deleteTag(id: String) { tags.deleteTag(id); bump() }

    fun restore(entries: List<TrashStore.Entry>) = run("Récupération…", if (entries.size == 1) "« ${entries[0].name} » récupéré." else "${entries.size} éléments récupérés.") {
        entries.forEach { repo.notifyChanged(trash.restore(it)) }
    }

    fun deleteForever(entries: List<TrashStore.Entry>) = run("Suppression définitive…") {
        entries.forEach { trash.deleteForever(it) }
    }

    fun emptyTrash() = run("Suppression définitive…", "Supprimés récemment est vide.") { trash.empty() }

    /** Copie des documents choisis dans le sélecteur système (Google Drive, autres services). */
    fun importUris(uris: List<Uri>, dest: File = repo.receivedDir()) {
        if (uris.isEmpty()) return
        run("Importation…") {
            val files = Importer.import(ctx, uris, dest)
            repo.notifyChanged(*files.toTypedArray())
            withContext(Dispatchers.Main) {
                toast(if (files.size == 1) "« ${files[0].name} » enregistré dans Reçus." else "${files.size} fichiers enregistrés dans Reçus.")
                if (files.size == 1) showPreview(FileItem.of(files[0]), listOf(FileItem.of(files[0]))) else {
                    tab = Tab.Browse
                    push(Route.Folder(dest.absolutePath))
                }
            }
        }
    }
}
