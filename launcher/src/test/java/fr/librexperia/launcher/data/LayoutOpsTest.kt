package fr.librexperia.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutOpsTest {
    private fun k(n: String) = AppKey("pkg.$n", "pkg.$n.Main", 0)
    private fun app(n: String) = HomeItem.App(k(n))

    private val layout = HomeLayout(
        pages = listOf(listOf(app("a"), app("b"), app("c")), listOf(app("d"))),
        dock = listOf(k("x"), k("y")),
    )

    @Test fun deplacerDansLaPage() {
        val l = LayoutOps.placeOnPage(layout, app("a"), 0, 2)
        assertEquals(listOf("b", "c", "a"), l.pages[0].map { (it as HomeItem.App).key.packageName.removePrefix("pkg.") })
    }

    @Test fun nouvellePage() {
        val l = LayoutOps.placeOnPage(layout, app("d"), 2, 0)
        // La page 2 vidée disparaît, l'app arrive sur la nouvelle page.
        assertEquals(2, l.pages.size)
        assertEquals("pkg.d", (l.pages[1][0] as HomeItem.App).key.packageName)
    }

    @Test fun creerDossier() {
        val l = LayoutOps.dropOnto(layout, app("b"), app("a").id) { "Dossier" }
        val folder = l.pages[0][0] as HomeItem.Folder
        assertEquals(listOf(k("a"), k("b")), folder.apps)
        assertEquals(2, l.pages[0].size)
    }

    @Test fun dockPlein() {
        val full = layout.copy(dock = listOf(k("1"), k("2"), k("3"), k("4")))
        assertEquals(full, LayoutOps.placeInDock(full, app("a"), 0))
    }

    @Test fun versLeDock() {
        val l = LayoutOps.placeInDock(layout, app("a"), 1)
        assertEquals(listOf(k("x"), k("a"), k("y")), l.dock)
        assertTrue(l.pages[0].none { it.id == app("a").id })
    }

    @Test fun desinstallation() {
        val withFolder = LayoutOps.dropOnto(layout, app("b"), app("a").id) { "D" }
        val l = withFolder.without(setOf(k("a")))
        // Dossier réduit à une app : redevient une icône simple.
        assertEquals(app("b"), l.pages[0][0])
    }

    @Test fun jsonAllerRetour() {
        val withFolder = LayoutOps.dropOnto(layout, app("b"), app("a").id) { "Travail" }
        assertEquals(withFolder, HomeLayout.fromJson(withFolder.toJson()))
    }
}
