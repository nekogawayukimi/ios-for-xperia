package fr.librexperia.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GridPackerTest {
    private fun app(n: Int) = HomeItem.App(AppKey("p$n", "c$n", 0))
    private fun widget(id: Int, x: Int, y: Int) = HomeItem.Widget(id, "p/c", x, y)

    @Test
    fun smallWidgetLeavesRoomForIconsBeside() {
        val items = listOf(widget(1, 2, 2)) + (1..4).map(::app)
        val res = GridPacker.pack(items, 4, 6)
        assertEquals(Cell(0, 0), res.placements["widget:1"])
        assertEquals(Cell(2, 0), res.placements[app(1).id])
        assertEquals(Cell(3, 0), res.placements[app(2).id])
        assertEquals(Cell(2, 1), res.placements[app(3).id])
        assertEquals(Cell(3, 1), res.placements[app(4).id])
        assertTrue(res.overflow.isEmpty())
    }

    @Test
    fun overflowGoesToNextPage() {
        val page = listOf(widget(1, 4, 4)) + (1..9).map(::app)
        val pages = GridPacker.normalize(listOf(page), 4, 6)
        assertEquals(2, pages.size)
        assertEquals(9, pages[0].size)
        assertEquals(listOf(app(9)), pages[1])
    }

    @Test
    fun fitsChecksSpace() {
        assertTrue(GridPacker.fits((1..24).map(::app), 4, 6))
        assertFalse(GridPacker.fits((1..25).map(::app), 4, 6))
    }

    @Test
    fun insertionIndexOnEmptyCellCountsItemsBefore() {
        val items = listOf(app(1), app(2))
        val res = GridPacker.pack(items, 4, 6)
        assertEquals(2, GridPacker.insertionIndex(items, res.placements, 0, 3, 4, 6))
        assertEquals(1, GridPacker.insertionIndex(items, res.placements, 1, 0, 4, 6))
    }

    @Test
    fun widgetRoundTripsThroughJson() {
        val l = HomeLayout(pages = listOf(listOf(widget(7, 4, 2), app(1))), today = listOf(widget(8, 2, 2)))
        assertEquals(l, HomeLayout.fromJson(l.toJson()))
    }
}
