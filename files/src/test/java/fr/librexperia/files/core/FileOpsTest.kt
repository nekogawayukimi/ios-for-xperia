package fr.librexperia.files.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FileOpsTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun tree(): File {
        val root = tmp.newFolder("Projet")
        File(root, "a.txt").writeText("bonjour")
        File(root, "sous").mkdirs()
        File(root, "sous/b.txt").writeText("salut")
        return root
    }

    @Test fun copyRenamesOnConflict() {
        val src = tree()
        val dest = tmp.newFolder("Dest")
        File(dest, "Projet").mkdirs()
        val copy = FileOps.copyInto(src, dest)
        assertEquals("Projet 2", copy.name)
        assertEquals("salut", File(copy, "sous/b.txt").readText())
        assertTrue(File(src, "a.txt").exists())
    }

    @Test(expected = FileOps.OpException::class)
    fun copyIntoItselfIsRefused() {
        val src = tree()
        FileOps.copyInto(src, File(src, "sous"))
    }

    @Test fun moveAndRename() {
        val src = tree()
        val dest = tmp.newFolder("Dest")
        val moved = FileOps.moveInto(File(src, "a.txt"), dest)
        assertFalse(File(src, "a.txt").exists())
        val renamed = FileOps.rename(moved, "A.txt")
        assertEquals("A.txt", renamed.name)
        assertEquals("bonjour", renamed.readText())
    }

    @Test fun duplicateAndMeasure() {
        val src = tree()
        val dup = FileOps.duplicate(File(src, "a.txt"))
        assertEquals("a 2.txt", dup.name)
        val (size, count) = FileOps.measure(src)
        assertEquals(3, count)
        assertEquals(19L, size)
    }

    @Test fun zipRoundTrip() {
        val src = tree()
        val zip = ZipTools.compress(listOf(src), tmp.root)
        assertEquals("Projet.zip", zip.name)
        assertTrue(ZipTools.list(zip).any { it.name == "Projet/sous/b.txt" })
        val out = ZipTools.extract(zip)
        assertEquals("salut", File(out, "Projet/sous/b.txt").readText())
    }

    @Test(expected = FileOps.OpException::class)
    fun zipSlipIsRefused() {
        val zip = File(tmp.root, "mal.zip")
        java.util.zip.ZipOutputStream(zip.outputStream()).use {
            it.putNextEntry(java.util.zip.ZipEntry("../evade.txt"))
            it.write(1)
            it.closeEntry()
        }
        ZipTools.extract(zip)
    }
}
