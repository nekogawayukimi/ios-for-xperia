package fr.librexperia.launcher.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Élément posé sur l'écran d'accueil : une app, un dossier ou un widget. */
sealed interface HomeItem {
    val id: String

    /** Taille en cases de la grille (1 × 1 pour une app ou un dossier). */
    val spanX: Int get() = 1
    val spanY: Int get() = 1

    data class App(val key: AppKey) : HomeItem {
        override val id: String get() = "app:" + key.encode()
    }

    data class Folder(override val id: String, val name: String, val apps: List<AppKey>) : HomeItem

    /** Widget Android hébergé par le launcher ([provider] : composant aplati). */
    data class Widget(
        val appWidgetId: Int,
        val provider: String,
        override val spanX: Int,
        override val spanY: Int,
    ) : HomeItem {
        override val id: String get() = "widget:$appWidgetId"
    }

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
    /** Widgets de la page « Aujourd'hui », de haut en bas. */
    val today: List<HomeItem.Widget> = emptyList(),
) {
    /** Identifiants de tous les widgets posés (accueil et Aujourd'hui). */
    fun widgetIds(): Set<Int> = buildSet {
        pages.flatten().forEach { if (it is HomeItem.Widget) add(it.appWidgetId) }
        today.forEach { add(it.appWidgetId) }
    }

    fun allKeys(): Set<AppKey> = buildSet {
        addAll(dock)
        pages.flatten().forEach { item ->
            when (item) {
                is HomeItem.App -> add(item.key)
                is HomeItem.Folder -> addAll(item.apps)
                is HomeItem.Widget -> {}
            }
        }
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("version", 2)
        put("dock", JSONArray(dock.map { it.encode() }))
        put("pages", JSONArray(pages.map { page -> JSONArray(page.map { it.toJson() }) }))
        put("today", JSONArray(today.map { it.toJson() }))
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
                    is HomeItem.Widget -> item
                }
            }
        }
        return copy(pages = newPages.compactPages(), dock = dock.filter { it !in keys })
    }

    /** Ajoute une app à la première place libre (nouvelle page si besoin). */
    fun withAppAppended(key: AppKey, cols: Int, rows: Int): HomeLayout {
        val idx = pages.indexOfFirst { GridPacker.fits(it + HomeItem.App(key), cols, rows) }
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
            is HomeItem.Widget -> JSONObject().put("type", "widget").put("appWidgetId", appWidgetId)
                .put("provider", provider).put("spanX", spanX).put("spanY", spanY)
        }

        private fun widgetFromJson(it: JSONObject): HomeItem.Widget? {
            val id = it.optInt("appWidgetId", -1)
            if (id < 0) return null
            return HomeItem.Widget(id, it.optString("provider"), it.optInt("spanX", 2).coerceIn(1, 8), it.optInt("spanY", 2).coerceIn(1, 10))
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
                        "widget" -> widgetFromJson(it)
                        else -> null
                    }
                }
            }
            val todayJson = o.optJSONArray("today") ?: JSONArray()
            val today = (0 until todayJson.length()).mapNotNull { widgetFromJson(todayJson.getJSONObject(it)) }
            return HomeLayout(pages.ifEmpty { listOf(emptyList()) }, dock.take(4), today)
        }
    }
}

/** Supprime les pages vides (en gardant au moins une page). */
fun List<List<HomeItem>>.compactPages(): List<List<HomeItem>> = filter { it.isNotEmpty() }.ifEmpty { listOf(emptyList()) }
