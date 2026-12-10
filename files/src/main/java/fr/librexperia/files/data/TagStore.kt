package fr.librexperia.files.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Tags de couleur et favoris, enregistrés en JSON dans le stockage privé de l'app. */
class TagStore(private val file: File) {
    data class Tag(val id: String, val name: String, val color: Long)

    private val tags = mutableListOf<Tag>()
    private val assignments = LinkedHashMap<String, MutableSet<String>>()
    private val favorites = mutableListOf<String>()
    private var loaded = false

    @Synchronized
    private fun ensure() {
        if (loaded) return
        loaded = true
        if (!file.exists()) {
            tags += DEFAULT_TAGS
            return
        }
        runCatching {
            val o = JSONObject(file.readText())
            o.optJSONArray("tags")?.let { a ->
                for (i in 0 until a.length()) {
                    val t = a.getJSONObject(i)
                    tags += Tag(t.getString("id"), t.getString("name"), t.getLong("color"))
                }
            }
            o.optJSONObject("assign")?.let { m ->
                m.keys().forEach { path ->
                    val a = m.getJSONArray(path)
                    assignments[path] = MutableList(a.length()) { a.getString(it) }.toMutableSet()
                }
            }
            o.optJSONArray("favorites")?.let { a -> for (i in 0 until a.length()) favorites += a.getString(i) }
        }.onFailure {
            tags.clear(); assignments.clear(); favorites.clear()
            tags += DEFAULT_TAGS
        }
    }

    private fun save() {
        val o = JSONObject()
        o.put("tags", JSONArray().apply { tags.forEach { put(JSONObject().put("id", it.id).put("name", it.name).put("color", it.color)) } })
        o.put("assign", JSONObject().apply { assignments.forEach { (k, v) -> if (v.isNotEmpty()) put(k, JSONArray(v.toList())) } })
        o.put("favorites", JSONArray(favorites))
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(o.toString())
        if (!tmp.renameTo(file)) { file.writeText(o.toString()); tmp.delete() }
    }

    @Synchronized fun tags(): List<Tag> { ensure(); return tags.toList() }

    @Synchronized fun tag(id: String): Tag? { ensure(); return tags.firstOrNull { it.id == id } }

    @Synchronized fun tagsOf(path: String): List<Tag> {
        ensure()
        val ids = assignments[path] ?: return emptyList()
        return tags.filter { it.id in ids }
    }

    @Synchronized fun setTag(path: String, tagId: String, on: Boolean) {
        ensure()
        val set = assignments.getOrPut(path) { LinkedHashSet() }
        if (on) set += tagId else set -= tagId
        if (set.isEmpty()) assignments.remove(path)
        save()
    }

    /** Chemins portant ce tag et qui existent encore. */
    @Synchronized fun pathsWith(tagId: String): List<String> {
        ensure()
        return assignments.filter { tagId in it.value }.keys.filter { File(it).exists() }
    }

    @Synchronized fun countWith(tagId: String): Int = pathsWith(tagId).size

    @Synchronized fun renameTag(id: String, name: String) {
        ensure()
        val i = tags.indexOfFirst { it.id == id }
        if (i >= 0 && name.isNotBlank()) { tags[i] = tags[i].copy(name = name.trim()); save() }
    }

    @Synchronized fun setColor(id: String, color: Long) {
        ensure()
        val i = tags.indexOfFirst { it.id == id }
        if (i >= 0) { tags[i] = tags[i].copy(color = color); save() }
    }

    @Synchronized fun addTag(name: String, color: Long): Tag {
        ensure()
        val t = Tag("t${System.currentTimeMillis()}", name.trim(), color)
        tags += t
        save()
        return t
    }

    @Synchronized fun deleteTag(id: String) {
        ensure()
        tags.removeAll { it.id == id }
        assignments.values.forEach { it.remove(id) }
        assignments.entries.removeAll { it.value.isEmpty() }
        save()
    }

    @Synchronized fun favorites(): List<String> { ensure(); return favorites.filter { File(it).isDirectory } }

    @Synchronized fun isFavorite(path: String): Boolean { ensure(); return path in favorites }

    @Synchronized fun setFavorite(path: String, on: Boolean) {
        ensure()
        favorites.remove(path)
        if (on) favorites += path
        save()
    }

    /** Favoris proposés au premier lancement (Téléchargements, DCIM, Documents). */
    @Synchronized fun seedFavorites(paths: List<String>) {
        ensure()
        if (file.exists()) return
        favorites += paths.filter { File(it).isDirectory }
        save()
    }

    /** Suit un renommage ou un déplacement : tags et favoris passent au nouveau chemin. */
    @Synchronized fun onMoved(oldPath: String, newPath: String) {
        ensure()
        val prefix = oldPath.trimEnd('/') + "/"
        fun remap(p: String) = when {
            p == oldPath -> newPath
            p.startsWith(prefix) -> newPath.trimEnd('/') + "/" + p.removePrefix(prefix)
            else -> p
        }
        val moved = assignments.entries.toList()
        assignments.clear()
        moved.forEach { (k, v) -> assignments.getOrPut(remap(k)) { LinkedHashSet() }.addAll(v) }
        for (i in favorites.indices) favorites[i] = remap(favorites[i])
        save()
    }

    /** Retire tags et favoris d'un élément supprimé (et de son contenu). */
    @Synchronized fun onDeleted(path: String) {
        ensure()
        val prefix = path.trimEnd('/') + "/"
        assignments.keys.removeAll { it == path || it.startsWith(prefix) }
        favorites.removeAll { it == path || it.startsWith(prefix) }
        save()
    }

    companion object {
        val PALETTE: List<Long> = listOf(0xFFFF5A55, 0xFFFF9F43, 0xFFFFD45C, 0xFF34C77B, 0xFF3D8BFF, 0xFFAF6BF2, 0xFF8E8F98)
        val DEFAULT_TAGS = listOf(
            Tag("rouge", "Important", PALETTE[0]),
            Tag("orange", "Factures", PALETTE[1]),
            Tag("jaune", "Jaune", PALETTE[2]),
            Tag("vert", "Perso", PALETTE[3]),
            Tag("bleu", "Travail", PALETTE[4]),
            Tag("violet", "Violet", PALETTE[5]),
            Tag("gris", "Gris", PALETTE[6]),
        )
    }
}
