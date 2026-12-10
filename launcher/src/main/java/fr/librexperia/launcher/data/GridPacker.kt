package fr.librexperia.launcher.data

/** Case de départ d'un élément dans la grille d'une page. */
data class Cell(val col: Int, val row: Int)

/**
 * Rangement d'une page comme sur iOS : les éléments sont posés dans l'ordre de la
 * liste, chacun à la première place libre (lecture ligne par ligne) où il tient.
 */
object GridPacker {

    class Result(val placements: Map<String, Cell>, val overflow: List<HomeItem>)

    fun pack(items: List<HomeItem>, cols: Int, rows: Int): Result {
        val taken = Array(rows) { BooleanArray(cols) }
        val placements = LinkedHashMap<String, Cell>()
        val overflow = mutableListOf<HomeItem>()
        for (item in items) {
            val w = item.spanX.coerceIn(1, cols)
            val h = item.spanY.coerceIn(1, rows)
            val cell = firstFree(taken, cols, rows, w, h)
            if (cell == null) {
                overflow += item
                continue
            }
            for (r in cell.row until cell.row + h) for (c in cell.col until cell.col + w) taken[r][c] = true
            placements[item.id] = cell
        }
        return Result(placements, overflow)
    }

    private fun firstFree(taken: Array<BooleanArray>, cols: Int, rows: Int, w: Int, h: Int): Cell? {
        for (r in 0..rows - h) for (c in 0..cols - w) {
            var ok = true
            loop@ for (rr in r until r + h) for (cc in c until c + w) if (taken[rr][cc]) { ok = false; break@loop }
            if (ok) return Cell(c, r)
        }
        return null
    }

    fun fits(items: List<HomeItem>, cols: Int, rows: Int): Boolean = pack(items, cols, rows).overflow.isEmpty()

    /** Élément occupant la case (col, row), s'il y en a un. */
    fun occupant(items: List<HomeItem>, placements: Map<String, Cell>, col: Int, row: Int, cols: Int, rows: Int): HomeItem? =
        items.firstOrNull { item ->
            val c = placements[item.id] ?: return@firstOrNull false
            col in c.col until c.col + item.spanX.coerceIn(1, cols) && row in c.row until c.row + item.spanY.coerceIn(1, rows)
        }

    /**
     * Index d'insertion pour un dépôt sur la case (col, row) : avant l'élément qui
     * l'occupe, sinon après tous les éléments placés avant cette case.
     */
    fun insertionIndex(items: List<HomeItem>, placements: Map<String, Cell>, col: Int, row: Int, cols: Int, rows: Int): Int {
        occupant(items, placements, col, row, cols, rows)?.let { return items.indexOf(it) }
        val target = row * cols + col
        return items.count { item -> placements[item.id]?.let { it.row * cols + it.col < target } ?: false }
    }

    /**
     * Répartit les pages pour que tout tienne : ce qui déborde d'une page passe en tête
     * de la suivante (créée au besoin). Les pages vides sont retirées.
     */
    fun normalize(pages: List<List<HomeItem>>, cols: Int, rows: Int): List<List<HomeItem>> {
        val out = mutableListOf<List<HomeItem>>()
        var carry = emptyList<HomeItem>()
        var i = 0
        while (i < pages.size || carry.isNotEmpty()) {
            val page = carry + pages.getOrElse(i) { emptyList() }
            val res = pack(page, cols, rows)
            val kept = page.filter { it.id in res.placements }
            out += kept
            carry = res.overflow
            // Un élément plus grand que la grille entière ne peut jamais tenir : on l'abandonne.
            if (kept.isEmpty() && carry.isNotEmpty()) carry = carry.drop(1)
            i++
        }
        return out.compactPages()
    }
}
