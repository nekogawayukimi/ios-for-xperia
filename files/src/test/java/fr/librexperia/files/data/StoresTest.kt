package fr.librexperia.files.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.TimeUnit

class StoresTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun trashRestoreAndPurge() {
        val vol = tmp.newFolder("vol")
        val store = TrashStore { listOf(vol) }
        val doc = File(vol, "Documents/Contrat.pdf").apply { parentFile!!.mkdirs(); writeText("x") }
        val e = store.trash(doc)
        assertFalse(doc.exists())
        assertEquals(1, store.count())
        assertTrue(store.isTrashPath(e.trashPath))
        // Un nouveau fichier prend le nom entre-temps : la restauration renomme.
        doc.writeText("y")
        val restored = store.restore(e)
        assertEquals("Contrat 2.pdf", restored.name)
        assertEquals(0, store.count())

        val old = store.trash(File(vol, "Documents/Contrat.pdf"), now = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(31))
        assertEquals(1, store.purge())
        assertFalse(File(old.trashPath).exists())
    }

    @Test fun tagsFollowMoves() {
        val f = File(tmp.root, "tags.json")
        val tags = TagStore(f)
        tags.setTag("/s/Docs/a.pdf", "rouge", true)
        tags.setFavorite("/s/Docs", true)
        tags.onMoved("/s/Docs", "/s/Papiers")
        val reloaded = TagStore(f)
        assertEquals("Important", reloaded.tagsOf("/s/Papiers/a.pdf").single().name)
        assertTrue(reloaded.isFavorite("/s/Papiers"))
        reloaded.onDeleted("/s/Papiers")
        assertTrue(reloaded.tagsOf("/s/Papiers/a.pdf").isEmpty())
    }

    @Test fun openedHistoryFollowsMovesAndForgetsMissingFiles() {
        val a = tmp.newFile("a.txt")
        val store = OpenedStore(File(tmp.root, "opened.json"), max = 2)
        store.record(a.absolutePath, at = 10)
        store.record("/n/existe/pas.pdf", at = 20)
        assertEquals(setOf(a.absolutePath), store.all().keys)
        val moved = File(tmp.root, "b.txt")
        assertTrue(a.renameTo(moved))
        store.onMoved(a.absolutePath, moved.absolutePath)
        assertEquals(10L, OpenedStore(File(tmp.root, "opened.json")).all()[moved.absolutePath])
    }

    @Test fun tagColorChange() {
        val tags = TagStore(File(tmp.root, "t.json"))
        tags.setColor("rouge", 0xFF000000)
        assertEquals(0xFF000000, TagStore(File(tmp.root, "t.json")).tag("rouge")?.color)
    }
}
