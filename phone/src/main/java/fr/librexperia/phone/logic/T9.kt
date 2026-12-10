package fr.librexperia.phone.logic

import java.text.Normalizer

/** Lettres du clavier et recherche de contacts pendant la saisie d'un numéro. */
object T9 {
    val LETTERS = mapOf(
        '2' to "ABC", '3' to "DEF", '4' to "GHI", '5' to "JKL",
        '6' to "MNO", '7' to "PQRS", '8' to "TUV", '9' to "WXYZ",
    )

    private val reverse: Map<Char, Char> = buildMap {
        LETTERS.forEach { (digit, letters) -> letters.forEach { put(it, digit) } }
    }

    private fun strip(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").uppercase()

    /** « Léa Dubois » → liste de mots en chiffres : ["532", "382647"]. */
    fun digitsOfName(name: String): List<String> =
        strip(name).split(Regex("[^A-Z0-9]+")).filter { it.isNotEmpty() }.map { w ->
            w.map { c -> if (c.isDigit()) c else reverse[c] ?: '?' }.joinToString("")
        }

    /** Vrai si la saisie correspond au début d'un mot du nom, ou au nom entier sans espaces. */
    fun nameMatches(name: String, typed: String): Boolean {
        if (typed.length < 2 || typed.any { !it.isDigit() }) return false
        val words = digitsOfName(name)
        return words.any { it.startsWith(typed) } || words.joinToString("").startsWith(typed)
    }

    data class Candidate(val name: String, val number: String, val label: String? = null)

    /**
     * Suggestions pendant la saisie : numéro qui contient la saisie (forme nationale)
     * puis noms qui correspondent en T9. Les meilleures correspondances d'abord.
     */
    fun suggest(typed: String, candidates: List<Candidate>, limit: Int = 3): List<Candidate> {
        val q = PhoneNumbers.clean(typed)
        if (q.length < 2) return emptyList()
        val nq = PhoneNumbers.normalize(q)
        val scored = candidates.mapNotNull { c ->
            val n = PhoneNumbers.normalize(c.number)
            when {
                n == nq -> 0 to c
                n.startsWith(nq) -> 1 to c
                nq.length >= 3 && n.contains(nq) -> 2 to c
                nameMatches(c.name, q) -> 3 to c
                else -> null
            }
        }
        return scored.sortedWith(compareBy({ it.first }, { it.second.name })).map { it.second }
            .distinctBy { PhoneNumbers.normalize(it.number) }.take(limit)
    }
}
