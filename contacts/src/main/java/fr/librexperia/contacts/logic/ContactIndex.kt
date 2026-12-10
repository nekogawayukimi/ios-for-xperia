package fr.librexperia.contacts.logic

import java.text.Normalizer

/** Ordre de tri de la liste (réglage de l'app). */
enum class SortOrder { FirstName, LastName }

/** Ordre d'affichage du nom dans la liste. */
enum class DisplayOrder { FirstLast, LastFirst }

/**
 * Résumé d'un contact pour la liste et la recherche. Aucun type Android ici,
 * pour que le tri, la recherche et les doublons soient testés sur la JVM.
 */
data class ContactSummary(
    val id: Long,
    val lookupKey: String,
    val displayName: String,
    val givenName: String = "",
    val familyName: String = "",
    val organization: String = "",
    val photoUri: String? = null,
    val starred: Boolean = false,
    val phones: List<String> = emptyList(),
    val emails: List<String> = emptyList(),
    val nickname: String = "",
    /** Comptes (« type|nom ») des contacts bruts réunis dans cette fiche. */
    val accountKeys: Set<String> = emptySet(),
    /** Listes (groupes Android) dont la fiche fait partie. */
    val groupIds: Set<Long> = emptySet(),
)

/** Filtre de la liste, choisi dans l'écran « Listes ». */
sealed interface ListFilter {
    data object All : ListFilter
    data object Favorites : ListFilter
    data class Account(val key: String, val label: String) : ListFilter
    data class Group(val id: Long, val title: String) : ListFilter

    fun accepts(c: ContactSummary): Boolean = when (this) {
        All -> true
        Favorites -> c.starred
        is Account -> key in c.accountKeys
        is Group -> id in c.groupIds
    }
}

data class ContactSection(val letter: String, val contacts: List<ContactSummary>)

object ContactText {
    private val marks = Regex("\\p{Mn}+")

    /** Minuscules sans accents (« Bensaïd » → « bensaid », « Œuvre » → « oeuvre »). */
    fun fold(s: String): String {
        val lig = s.replace("œ", "oe").replace("Œ", "Oe").replace("æ", "ae").replace("Æ", "Ae").replace("ß", "ss")
        return Normalizer.normalize(lig, Normalizer.Form.NFD).replace(marks, "").lowercase()
    }

    fun digits(s: String): String = s.filter { it in '0'..'9' }

    /**
     * Forme comparable d'un numéro : chiffres seuls, indicatif français ramené
     * au 0 (+33 6… et 0033 6… deviennent 06…).
     */
    fun normalizePhone(raw: String): String {
        val trimmed = raw.trim()
        var d = digits(trimmed)
        if (trimmed.startsWith("+33") && d.startsWith("33")) d = "0" + d.removePrefix("33")
        else if (d.startsWith("0033")) d = "0" + d.removePrefix("0033")
        return d
    }

    /** Vrai si deux numéros désignent la même ligne (comparaison des 9 derniers chiffres). */
    fun samePhone(a: String, b: String): Boolean {
        val x = normalizePhone(a)
        val y = normalizePhone(b)
        if (x.length < 6 || y.length < 6) return x.isNotEmpty() && x == y
        val n = minOf(9, x.length, y.length)
        return x.takeLast(n) == y.takeLast(n)
    }

    /** Initiales affichées dans l'avatar : « SM » pour Sarah Martin, « M » pour Maman. */
    fun initials(given: String, family: String, display: String): String {
        val g = given.trim().firstOrNull { it.isLetterOrDigit() }
        val f = family.trim().firstOrNull { it.isLetterOrDigit() }
        if (g != null || f != null) return listOfNotNull(g, f).joinToString("").uppercase()
        val words = display.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val letters = words.mapNotNull { w -> w.firstOrNull { it.isLetterOrDigit() } }
        return when {
            letters.isEmpty() -> ""
            letters.size == 1 -> letters[0].uppercase()
            else -> (letters.first().toString() + letters.last()).uppercase()
        }
    }
}

object ContactIndex {
    const val OTHER_SECTION = "#"

    /** Clé de tri : le nom de famille d'abord en tri « Nom », le nom affiché sinon. */
    fun sortKey(c: ContactSummary, order: SortOrder): String {
        val name = when (order) {
            SortOrder.LastName ->
                if (c.familyName.isNotBlank()) "${c.familyName} ${c.givenName}" else c.displayName
            SortOrder.FirstName ->
                if (c.givenName.isNotBlank()) "${c.givenName} ${c.familyName}" else c.displayName
        }
        return ContactText.fold(name.ifBlank { c.organization }).trim()
    }

    fun sectionOf(sortKey: String): String {
        val ch = sortKey.firstOrNull { !it.isWhitespace() } ?: return OTHER_SECTION
        val folded = ContactText.fold(ch.toString()).firstOrNull() ?: return OTHER_SECTION
        return if (folded in 'a'..'z') folded.uppercaseChar().toString() else OTHER_SECTION
    }

    /** Liste triée et découpée par lettre ; la section « # » (chiffres, symboles) est en dernier. */
    fun sections(contacts: List<ContactSummary>, order: SortOrder): List<ContactSection> {
        val keyed = contacts.map { it to sortKey(it, order) }
        val sorted = keyed.sortedWith(
            compareBy<Pair<ContactSummary, String>>({ sectionOf(it.second) == OTHER_SECTION }, { it.second }, { it.first.id }),
        )
        return sorted
            .groupBy({ sectionOf(it.second) }, { it.first })
            .map { (letter, list) -> ContactSection(letter, list) }
    }

    /**
     * Recherche instantanée : chaque mot tapé doit commencer un mot du nom, du
     * surnom ou de l'entreprise, ou figurer dans un e-mail ; une saisie de chiffres
     * cherche dans les numéros (sans tenir compte des espaces ni de +33).
     */
    fun filter(contacts: List<ContactSummary>, query: String): List<ContactSummary> {
        val q = query.trim()
        if (q.isEmpty()) return contacts
        return contacts.filter { matches(it, q) }
    }

    fun matches(c: ContactSummary, query: String): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return true
        val looksLikePhone = q.all { it.isDigit() || it in " +-.()" } && ContactText.digits(q).length >= 2
        if (looksLikePhone) {
            val qd = ContactText.normalizePhone(q)
            val qRaw = ContactText.digits(q)
            if (c.phones.any { p ->
                    val n = ContactText.normalizePhone(p)
                    n.contains(qd) || ContactText.digits(p).contains(qRaw)
                }
            ) return true
        }
        val tokens = ContactText.fold(q).split(Regex("\\s+")).filter { it.isNotEmpty() }
        val words = (
            wordsOf(c.displayName) + wordsOf(c.givenName) + wordsOf(c.familyName) + wordsOf(c.organization) + wordsOf(c.nickname)
            ).toSet()
        val mails = c.emails.map { ContactText.fold(it) }
        return tokens.all { t -> words.any { it.startsWith(t) } || mails.any { it.contains(t) } }
    }

    private fun wordsOf(s: String): List<String> =
        ContactText.fold(s).split(Regex("[\\s\\-'’.,]+")).filter { it.isNotEmpty() }

    /**
     * Groupes de doublons probables : même nom (sans accents ni casse) ou numéro
     * en commun. Les groupes sont disjoints (union-find) et triés par nom.
     */
    fun duplicateGroups(contacts: List<ContactSummary>): List<List<ContactSummary>> {
        val parent = IntArray(contacts.size) { it }
        fun find(i: Int): Int {
            var x = i
            while (parent[x] != x) {
                parent[x] = parent[parent[x]]
                x = parent[x]
            }
            return x
        }
        fun union(a: Int, b: Int) {
            val ra = find(a)
            val rb = find(b)
            if (ra != rb) parent[maxOf(ra, rb)] = minOf(ra, rb)
        }

        val byName = HashMap<String, Int>()
        val byPhone = HashMap<String, Int>()
        contacts.forEachIndexed { i, c ->
            val name = ContactText.fold(c.displayName).replace(Regex("\\s+"), " ").trim()
            if (name.isNotEmpty() && name.any { it.isLetter() }) {
                byName[name]?.let { union(it, i) } ?: run { byName[name] = i }
            }
            c.phones.map { ContactText.normalizePhone(it) }.filter { it.length >= 8 }.distinct().forEach { p ->
                val key = p.takeLast(9)
                byPhone[key]?.let { union(it, i) } ?: run { byPhone[key] = i }
            }
        }
        return contacts.indices
            .groupBy { find(it) }
            .values
            .filter { it.size > 1 }
            .map { idx -> idx.map { contacts[it] } }
            .sortedBy { ContactText.fold(it.first().displayName) }
    }

    /** Nom affiché selon l'ordre choisi, avec la partie mise en gras (nom de famille, comme la maquette). */
    fun displayParts(c: ContactSummary, order: DisplayOrder): Pair<String, String> {
        if (c.givenName.isBlank() && c.familyName.isBlank()) {
            return (c.displayName.ifBlank { c.organization }) to ""
        }
        return when (order) {
            DisplayOrder.FirstLast -> c.givenName.trim() to c.familyName.trim()
            DisplayOrder.LastFirst -> c.familyName.trim() to c.givenName.trim()
        }
    }
}
