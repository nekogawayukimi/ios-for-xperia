package fr.librexperia.launcher.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Élément posé sur l'écran d'accueil : une app ou un dossier. */
sealed interface HomeItem {
    val id: String

    data class App(val key: AppKey) : HomeItem {
        override val id: String get() = "app:" + key.encode()
    }

    data class Folder(override val id: String, val name: String, val apps: List<AppKey>) : HomeItem

    companion object {
        fun newFolderId() = "folder:" + UUID.randomUUID().toString().take(8)
    }
}

/**
 * Disposition de l'accueil : des pages d'éléments rangés dans l'ordre de lecture
 * (comme sur iOS, sans trous), plus un dock de 4 apps au plus.
 */
data class HomeLayout(
    val pages: List<List<HomeItem>> = listOf(emptyList()),
    val dock: List<AppKey> = emptyList(),
) {
    fun allKeys(): Set<AppKey> = buildSet {
        addAll(dock)
        pages.flatten().forEach { item ->
            when (item) {
                is HomeItem.App -> add(item.key)
                is HomeItem.Folder -> addAll(item.apps)
            }
        }
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("version", 1)
        put("dock", JSONArray(dock.map { it.encode() }))
        put("pages", JSONArray(pages.map { page -> JSONArray(page.map { it.toJson() }) }))
    }

    /** Retire des apps (désinstallées) partout ; les dossiers vides ou à une app sont simplifiés. */
    fun without(keys: Set<AppKey>): HomeLayout {
        if (keys.isEmpty()) return this
        val newPages = pages.map { page ->
            page.mapNotNull { item ->
                when (item) {
                    is HomeItem.App -> item.takeIf { it.key !in keys }
                    is HomeItem.Folder -> {
                        val left = item.apps.filter { it !in keys }
                        when (left.size) {
                            0 -> null
                            1 -> HomeItem.App(left.first())
                            else -> item.copy(apps = left)
                        }
                    }
                }
            }
        }
        return copy(pages = newPages.compactPages(), dock = dock.filter { it !in keys })
    }

    /** Ajoute une app à la première place libre (nouvelle page si besoin). */
    fun withAppAppended(key: AppKey, capacity: Int): HomeLayout {
        val idx = pages.indexOfFirst { it.size < capacity }
        val newPages = if (idx >= 0) {
            pages.mapIndexed { i, p -> if (i == idx) p + HomeItem.App(key) else p }
        } else {
            pages + listOf(listOf(HomeItem.App(key)))
        }
        return copy(pages = newPages)
    }

    companion object {
        private fun HomeItem.toJson(): JSONObject = when (this) {
            is HomeItem.App -> JSONObject().put("type", "app").put("key", key.encode())
            is HomeItem.Folder -> JSONObject().put("type", "folder").put("id", id).put("name", name)
                .put("apps", JSONArray(apps.map { it.encode() }))
        }

        fun fromJson(o: JSONObject): HomeLayout {
            val dock = o.optJSONArray("dock")?.let { a -> (0 until a.length()).mapNotNull { AppKey.decode(a.getString(it)) } }.orEmpty()
            val pagesJson = o.optJSONArray("pages") ?: JSONArray()
            val pages = (0 until pagesJson.length()).map { pi ->
                val arr = pagesJson.getJSONArray(pi)
                (0 until arr.length()).mapNotNull { ii ->
                    val it = arr.getJSONObject(ii)
                    when (it.optString("type")) {
                        "app" -> AppKey.decode(it.getString("key"))?.let { k -> HomeItem.App(k) }
                        "folder" -> {
                            val apps = it.getJSONArray("apps").let { a -> (0 until a.length()).mapNotNull { j -> AppKey.decode(a.getString(j)) } }
                            HomeItem.Folder(it.optString("id").ifEmpty { HomeItem.newFolderId() }, it.optString("name", "Dossier"), apps)
                        }
                        else -> null
                    }
                }
            }
            return HomeLayout(pages.ifEmpty { listOf(emptyList()) }, dock.take(4))
        }
    }
}

/** Supprime les pages vides (en gardant au moins une page). */
fun List<List<HomeItem>>.compactPages(): List<List<HomeItem>> = filter { it.isNotEmpty() }.ifEmpty { listOf(emptyList()) }
