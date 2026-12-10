package fr.librexperia.files.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Fichiers ouverts dans l'app (comme les Récents de référence, qui listent aussi ce qu'on a
 * consulté). Les 200 derniers, en JSON dans le stockage privé.
 */
class OpenedStore(private val file: File, private val max: Int = 200) {
    private val entries = LinkedHashMap<String, Long>()
    private var loaded = false

    @Synchronized
    private fun ensure() {
        if (loaded) return
        loaded = true
        runCatching {
            val a = JSONArray(file.readText())
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                entries[o.getString("p")] = o.getLong("t")
            }
        }
    }

    private fun save() {
        val a = JSONArray()
        entries.entries.sortedByDescending { it.value }.take(max).forEach { a.put(JSONObject().put("p", it.key).put("t", it.value)) }
        file.parentFile?.mkdirs()
        file.writeText(a.toString())
    }

    @Synchronized
    fun record(path: String, at: Long = System.currentTimeMillis()) {
        ensure()
        entries.remove(path)
        entries[path] = at
        if (entries.size > max) {
            entries.entries.sortedBy { it.value }.take(entries.size - max).forEach { entries.remove(it.key) }
        }
        save()
    }

    /** Chemin → date de dernière ouverture, pour les fichiers qui existent encore. */
    @Synchronized
    fun all(): Map<String, Long> {
        ensure()
        return entries.filterKeys { File(it).isFile }
    }

    @Synchronized
    fun onMoved(oldPath: String, newPath: String) {
        ensure()
        val prefix = oldPath.trimEnd('/') + "/"
        val moved = entries.entries.filter { it.key == oldPath || it.key.startsWith(prefix) }
        if (moved.isEmpty()) return
        moved.forEach { (k, v) ->
            entries.remove(k)
            entries[if (k == oldPath) newPath else newPath.trimEnd('/') + "/" + k.removePrefix(prefix)] = v
        }
        save()
    }

    @Synchronized
    fun clear() { ensure(); entries.clear(); save() }
}
