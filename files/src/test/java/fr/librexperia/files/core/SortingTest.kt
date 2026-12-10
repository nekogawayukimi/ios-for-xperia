package fr.librexperia.files.core

import org.junit.Assert.assertEquals
import org.junit.Test

class SortingTest {
    data class I(override val name: String, override val isDir: Boolean = false, override val size: Long = 0, override val modified: Long = 0) : Sortable

    @Test fun naturalOrderAndAccents() {
        val sorted = Sorting.sort(listOf(I("Photo 10.jpg"), I("photo 2.jpg"), I("Été.png"), I("Zèbre"), I("Dossier", isDir = true)), SortOrder())
        assertEquals(listOf("Dossier", "Été.png", "photo 2.jpg", "Photo 10.jpg", "Zèbre"), sorted.map { it.name })
    }

    @Test fun bySizeDescending() {
        val sorted = Sorting.sort(listOf(I("a", size = 1), I("b", size = 30), I("c", size = 5)), SortOrder(SortKey.Size, ascending = false))
        assertEquals(listOf("b", "c", "a"), sorted.map { it.name })
    }

    @Test fun byDateNewestFirst() {
        val sorted = Sorting.sort(listOf(I("a", modified = 1), I("b", modified = 3), I("D", isDir = true, modified = 0)), SortOrder(SortKey.Date, false))
        assertEquals(listOf("D", "b", "a"), sorted.map { it.name })
    }
}
