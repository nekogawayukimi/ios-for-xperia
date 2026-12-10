package fr.librexperia.files.data

import fr.librexperia.files.core.FileOps
import fr.librexperia.files.core.Names
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Corbeille « Supprimés récemment » : chaque volume (mémoire interne, carte microSD) a son
 * dossier caché `.LibreCorbeille` à sa racine, pour qu'une suppression soit un simple
 * renommage instantané. L'index vit dans ce dossier : il survit à une réinstallation et
 * suit la carte microSD d'un téléphone à l'autre. Les éléments sont effacés après 30 jours.
 */
class TrashStore(private val roots: () -> List<File>) {
    data class Entry(
        val id: String,
        val name: String,
        val originalPath: String,
        val trashPath: String,
        val deletedAt: Long,
        val isDir: Boolean,
        val size: Long,
    ) {
        /** Jours restants avant effacement définitif. */
        fun daysLeft(now: Long = System.currentTimeMillis()): Int =
            (RETENTION_DAYS - TimeUnit.MILLISECONDS.toDays(now - deletedAt)).toInt().coerceAtLeast(0)
    }

    private fun dirOf(root: File) = File(root, DIR_NAME)
    private fun indexOf(root: File) = File(dirOf(root), "index.json")

    fun rootOf(file: File): File? {
        val p = file.absolutePath
        return roots().filter { p == it.absolutePath || p.startsWith(it.absolutePath.trimEnd('/') + "/") }
            .maxByOrNull { it.absolutePath.length }
    }

    fun isTrashPath(path: String) = path.contains("/$DIR_NAME/") || path.endsWith("/$DIR_NAME")

    private fun read(root: File): MutableList<Entry> {
        val f = indexOf(root)
        if (!f.exists()) return mutableListOf()
        return runCatching {
            val arr = JSONArray(f.readText())
            MutableList(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                Entry(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    originalPath = o.getString("original"),
                    trashPath = File(dirOf(root), o.getString("id")).absolutePath,
                    deletedAt = o.getLong("deletedAt"),
                    isDir = o.optBoolean("isDir"),
                    size = o.optLong("size"),
                )
            }
        }.getOrElse { mutableListOf() }
    }

    private fun write(root: File, entries: List<Entry>) {
        val arr = JSONArray()
        entries.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id).put("name", it.name).put("original", it.originalPath)
                    .put("deletedAt", it.deletedAt).put("isDir", it.isDir).put("size", it.size),
            )
        }
        val dir = dirOf(root)
        dir.mkdirs()
        val tmp = File(dir, "index.json.tmp")
        tmp.writeText(arr.toString())
        if (!tmp.renameTo(indexOf(root))) {
            indexOf(root).writeText(arr.toString())
            tmp.delete()
        }
    }

    @Synchronized
    fun entries(): List<Entry> = roots().flatMap { root ->
        read(root).filter { File(it.trashPath).exists() }
    }.sortedByDescending { it.deletedAt }

    @Synchronized
    fun count(): Int = entries().size

    /** Met [file] à la corbeille de son volume. */
    @Synchronized
    fun trash(file: File, now: Long = System.currentTimeMillis()): Entry {
        if (!file.exists()) throw FileOps.OpException("« ${file.name} » n'existe plus.")
        val root = rootOf(file) ?: throw FileOps.OpException("Emplacement sans corbeille.")
        if (isTrashPath(file.absolutePath)) throw FileOps.OpException("Déjà dans Supprimés récemment.")
        val dir = dirOf(root)
        if (!dir.isDirectory && !dir.mkdirs()) throw FileOps.OpException("Corbeille inaccessible.")
        File(dir, ".nomedia").takeIf { !it.exists() }?.runCatching { createNewFile() }
        val id = "$now-${(Math.random() * 1_000_000).toInt()}"
        val target = File(dir, id)
        val (size, _) = FileOps.measure(file)
        val isDir = file.isDirectory
        if (!file.renameTo(target)) {
            // Rare (même volume) : copie puis suppression.
            val copied = FileOps.copyInto(file, dir)
            if (!copied.renameTo(target)) throw FileOps.OpException("Impossible de supprimer « ${file.name} ».")
            file.deleteRecursively()
        }
        val entry = Entry(id, file.name, file.absolutePath, target.absolutePath, now, isDir, size)
        write(root, read(root).apply { add(entry) })
        return entry
    }

    /** Remet l'élément à son emplacement d'origine (renommé si le nom est repris entre-temps). */
    @Synchronized
    fun restore(entry: Entry): File {
        val src = File(entry.trashPath)
        if (!src.exists()) throw FileOps.OpException("« ${entry.name} » n'est plus dans la corbeille.")
        val original = File(entry.originalPath)
        val parent = original.parentFile ?: throw FileOps.OpException("Dossier d'origine inconnu.")
        if (!parent.isDirectory && !parent.mkdirs()) throw FileOps.OpException("Impossible de recréer le dossier d'origine.")
        val target = File(parent, Names.unique(entry.name, parent.list()?.toSet() ?: emptySet()))
        if (!src.renameTo(target)) {
            val copied = FileOps.copyInto(src, parent)
            src.deleteRecursively()
            forget(entry)
            return copied
        }
        forget(entry)
        return target
    }

    @Synchronized
    fun deleteForever(entry: Entry) {
        File(entry.trashPath).deleteRecursively()
        forget(entry)
    }

    @Synchronized
    fun empty() {
        entries().forEach { deleteForever(it) }
    }

    /** Efface ce qui a plus de 30 jours et les fichiers orphelins. Retourne le nombre d'éléments effacés. */
    @Synchronized
    fun purge(now: Long = System.currentTimeMillis()): Int {
        var n = 0
        for (root in roots()) {
            val dir = dirOf(root)
            if (!dir.isDirectory) continue
            val all = read(root)
            val (old, keep) = all.partition { now - it.deletedAt > TimeUnit.DAYS.toMillis(RETENTION_DAYS.toLong()) }
            old.forEach { File(it.trashPath).deleteRecursively(); n++ }
            val alive = keep.filter { File(it.trashPath).exists() }
            if (alive.size != all.size) write(root, alive)
            // Fichiers présents dans le dossier mais absents de l'index (index perdu) : gardés 30 jours
            // d'après leur date de modification.
            val known = alive.mapTo(HashSet()) { it.id }
            dir.listFiles()?.forEach { f ->
                if (f.name == "index.json" || f.name == ".nomedia" || f.name in known) return@forEach
                if (now - f.lastModified() > TimeUnit.DAYS.toMillis(RETENTION_DAYS.toLong())) { f.deleteRecursively(); n++ }
            }
        }
        return n
    }

    private fun forget(entry: Entry) {
        val root = rootOf(File(entry.trashPath)) ?: return
        write(root, read(root).filterNot { it.id == entry.id })
    }

    companion object {
        const val DIR_NAME = ".LibreCorbeille"
        const val RETENTION_DAYS = 30
    }
}
