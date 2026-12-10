package fr.librexperia.launcher.data

/** Opérations pures sur la disposition (glisser-déposer, dossiers, retrait). */
object LayoutOps {

    /** Retire un élément (par id) des pages et du dock. */
    fun remove(layout: HomeLayout, id: String): HomeLayout = layout.copy(
        pages = layout.pages.map { p -> p.filterNot { it.id == id } },
        dock = layout.dock.filterNot { "app:" + it.encode() == id },
        today = layout.today.filterNot { it.id == id },
    )

    /** Remet chaque page dans la grille (débordements vers la page suivante). */
    fun normalize(layout: HomeLayout, cols: Int, rows: Int): HomeLayout =
        layout.copy(pages = GridPacker.normalize(layout.pages, cols, rows))

    /** Pose un widget en haut de la page [page] (comme sur iOS) ; le reste glisse vers la suite. */
    fun addWidget(layout: HomeLayout, widget: HomeItem.Widget, page: Int, cols: Int, rows: Int): HomeLayout {
        val pages = layout.pages.toMutableList()
        while (pages.size <= page) pages += emptyList<HomeItem>()
        pages[page] = listOf(widget) + pages[page]
        return normalize(layout.copy(pages = pages), cols, rows)
    }

    /** Ajoute un widget en haut de la page « Aujourd'hui ». */
    fun addTodayWidget(layout: HomeLayout, widget: HomeItem.Widget): HomeLayout =
        layout.copy(today = listOf(widget) + layout.today.filterNot { it.id == widget.id })

    /** Change la taille d'un widget, où qu'il soit. */
    fun resizeWidget(layout: HomeLayout, id: String, spanX: Int, spanY: Int, cols: Int, rows: Int): HomeLayout {
        fun HomeItem.resized(): HomeItem = if (this is HomeItem.Widget && this.id == id) copy(spanX = spanX, spanY = spanY) else this
        return normalize(
            layout.copy(
                pages = layout.pages.map { p -> p.map { it.resized() } },
                today = layout.today.map { it.resized() as HomeItem.Widget },
            ),
            cols, rows,
        )
    }

    /** Pose [item] à la place [index] de la page [page] (page nouvelle si page == nombre de pages). */
    fun placeOnPage(layout: HomeLayout, item: HomeItem, page: Int, index: Int): HomeLayout {
        val base = remove(layout, item.id)
        val pages = base.pages.toMutableList()
        while (pages.size <= page) pages += emptyList<HomeItem>()
        val target = pages[page].toMutableList()
        target.add(index.coerceIn(0, target.size), item)
        pages[page] = target
        return base.copy(pages = pages.compactPages())
    }

    /** Pose une app dans le dock (4 places au plus). */
    fun placeInDock(layout: HomeLayout, item: HomeItem.App, index: Int): HomeLayout {
        val base = remove(layout, item.id)
        if (base.dock.size >= 4) return layout
        val dock = base.dock.toMutableList()
        dock.add(index.coerceIn(0, dock.size), item.key)
        return base.copy(dock = dock, pages = base.pages.compactPages())
    }

    /**
     * Dépose [dragged] sur [targetId] : crée un dossier (app sur app) ou ajoute
     * l'app au dossier visé. Un dossier ne peut pas entrer dans un dossier.
     */
    fun dropOnto(layout: HomeLayout, dragged: HomeItem, targetId: String, nameFor: (List<AppKey>) -> String): HomeLayout {
        val draggedKeys = when (dragged) {
            is HomeItem.App -> listOf(dragged.key)
            is HomeItem.Folder, is HomeItem.Widget -> return layout
        }
        val base = remove(layout, dragged.id)
        val pages = base.pages.map { page ->
            page.map { item ->
                if (item.id != targetId) item
                else when (item) {
                    is HomeItem.App -> {
                        val keys = listOf(item.key) + draggedKeys
                        HomeItem.Folder(HomeItem.newFolderId(), nameFor(keys), keys)
                    }
                    is HomeItem.Folder -> item.copy(apps = item.apps + draggedKeys.filter { it !in item.apps })
                    is HomeItem.Widget -> return layout
                }
            }
        }
        val found = pages.flatten().any { it.id == targetId || (it is HomeItem.Folder && it.apps.containsAll(draggedKeys)) }
        return if (found) base.copy(pages = pages.compactPages()) else layout
    }

    /** Retire une app d'un dossier et la pose juste après lui. */
    fun takeOutOfFolder(layout: HomeLayout, folderId: String, key: AppKey): HomeLayout {
        val pages = layout.pages.map { page ->
            val out = mutableListOf<HomeItem>()
            for (item in page) {
                if (item is HomeItem.Folder && item.id == folderId) {
                    val left = item.apps - key
                    when (left.size) {
                        0 -> {}
                        1 -> out += HomeItem.App(left.first())
                        else -> out += item.copy(apps = left)
                    }
                    out += HomeItem.App(key)
                } else out += item
            }
            out
        }
        return layout.copy(pages = pages)
    }

    fun renameFolder(layout: HomeLayout, folderId: String, name: String): HomeLayout = layout.copy(
        pages = layout.pages.map { p -> p.map { if (it is HomeItem.Folder && it.id == folderId) it.copy(name = name.ifBlank { "Dossier" }) else it } },
    )

    /** Retire de l'accueil (l'app reste dans la Bibliothèque). Un dossier retiré libère ses apps. */
    fun removeFromHome(layout: HomeLayout, item: HomeItem): HomeLayout = remove(layout, item.id).let { it.copy(pages = it.pages.compactPages()) }

    /** Ajoute une app à l'accueil depuis la Bibliothèque. */
    fun addToHome(layout: HomeLayout, key: AppKey, cols: Int, rows: Int): HomeLayout =
        if (key in layout.allKeys()) layout else layout.withAppAppended(key, cols, rows)
}
