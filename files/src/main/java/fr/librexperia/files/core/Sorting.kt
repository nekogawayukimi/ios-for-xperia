package fr.librexperia.files.core

import java.text.Collator
import java.util.Locale

enum class SortKey(val label: String) { Name("Nom"), Date("Date"), Size("Taille"), Type("Type") }

data class SortOrder(val key: SortKey = SortKey.Name, val ascending: Boolean = true)

/** Élément minimal pour trier : implémenté par FileItem. */
interface Sortable {
    val name: String
    val isDir: Boolean
    val size: Long
    val modified: Long
}

object Sorting {
    private val collator: Collator = Collator.getInstance(Locale.FRENCH).apply { strength = Collator.SECONDARY }

    /** Compare « Photo 2 » avant « Photo 10 » (ordre naturel), sans tenir compte des accents ni de la casse. */
    fun compareNames(a: String, b: String): Int {
        val ca = chunks(a)
        val cb = chunks(b)
        for (i in 0 until minOf(ca.size, cb.size)) {
            val x = ca[i]
            val y = cb[i]
            val nx = x.toBigIntegerOrNull()
            val ny = y.toBigIntegerOrNull()
            val r = if (nx != null && ny != null) nx.compareTo(ny) else collator.compare(x, y)
            if (r != 0) return r
        }
        return ca.size.compareTo(cb.size)
    }

    private fun chunks(s: String): List<String> = Regex("\\d+|\\D+").findAll(s).map { it.value }.toList()

    fun <T : Sortable> sort(items: List<T>, order: SortOrder, foldersFirst: Boolean = true): List<T> {
        val byName = Comparator<T> { a, b -> compareNames(a.name, b.name) }
        val primary: Comparator<T> = when (order.key) {
            SortKey.Name -> byName
            SortKey.Date -> compareBy<T> { it.modified }.then(byName)
            SortKey.Size -> compareBy<T> { if (it.isDir) -1L else it.size }.then(byName)
            SortKey.Type -> compareBy<T> { FileKind.extensionOf(it.name) }.then(byName)
        }
        val directed = if (order.ascending) primary else primary.reversed()
        val cmp = if (foldersFirst) compareBy<T> { !it.isDir }.then(directed) else directed
        return items.sortedWith(cmp)
    }

    /** Sens par défaut quand on choisit un critère : les plus récents et les plus gros d'abord. */
    fun defaultAscending(key: SortKey) = key == SortKey.Name || key == SortKey.Type
}
