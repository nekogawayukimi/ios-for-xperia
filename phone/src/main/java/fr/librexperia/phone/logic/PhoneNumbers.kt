package fr.librexperia.phone.logic

/**
 * Outils de numéros de téléphone, sans dépendance Android (testables en JVM).
 * Les numéros français sont ramenés à la forme nationale : +33 6…, 0033 6… et 06… sont égaux.
 */
object PhoneNumbers {
    /** Garde chiffres, « + », « * » et « # » ; retire espaces, points, tirets et parenthèses. */
    fun clean(raw: String): String = buildString {
        raw.forEachIndexed { i, c ->
            when {
                c.isDigit() -> append(c)
                c == '+' && isEmpty() && i == raw.indexOfFirst { !it.isWhitespace() } -> append(c)
                c == '*' || c == '#' -> append(c)
            }
        }
    }

    /**
     * Chaîne à composer : comme [clean], en gardant les pauses « , » (2 s) et les attentes « ; »
     * qui envoient les chiffres suivants en tonalités une fois l'appel établi.
     */
    fun dialable(raw: String): String = buildString {
        raw.forEachIndexed { i, c ->
            when {
                c.isDigit() || c == '*' || c == '#' || c == ',' || c == ';' -> append(c)
                c == '+' && isEmpty() && i == raw.indexOfFirst { !it.isWhitespace() } -> append(c)
            }
        }
    }

    /**
     * Forme nationale française pour comparer des numéros :
     * « +33 1 62 … », « 0033 162 … » et « 0162 … » donnent « 0162… ».
     * Les numéros étrangers gardent leur indicatif sous la forme « +44… ».
     */
    fun normalize(raw: String): String {
        val c = clean(raw)
        return when {
            c.startsWith("+33") -> "0" + c.removePrefix("+33").trimLeadingZero()
            c.startsWith("0033") -> "0" + c.removePrefix("0033").trimLeadingZero()
            c.startsWith("00") && c.length > 4 -> "+" + c.removePrefix("00")
            else -> c
        }
    }

    private fun String.trimLeadingZero() = if (startsWith("0")) drop(1) else this

    /** Vrai si deux numéros désignent la même ligne (forme nationale, ou 9 derniers chiffres). */
    fun same(a: String, b: String): Boolean {
        val na = normalize(a)
        val nb = normalize(b)
        if (na.isEmpty() || nb.isEmpty()) return false
        if (na == nb) return true
        val da = na.filter { it.isDigit() }
        val db = nb.filter { it.isDigit() }
        return da.length >= 9 && db.length >= 9 && da.takeLast(9) == db.takeLast(9)
    }

    /**
     * Mise en forme d'affichage : « 06 12 34 56 78 » pour un numéro français à 10 chiffres,
     * « +33 6 12 34 56 78 » pour la forme internationale ; les autres numéros restent tels quels.
     * Accepte une saisie partielle (clavier) : « 0612345 » → « 06 12 34 5 ».
     */
    fun format(raw: String): String {
        val c = clean(raw)
        if (c.isEmpty()) return ""
        if (raw.contains(',') || raw.contains(';')) {
            val i = raw.indexOfFirst { it == ',' || it == ';' }
            return format(raw.substring(0, i)) + raw.substring(i).filter { it.isDigit() || it == ',' || it == ';' || it == '*' || it == '#' }
        }
        if (c.contains('*') || c.contains('#')) return c
        return when {
            c.startsWith("+33") && c.length <= 12 -> {
                val rest = c.removePrefix("+33")
                if (rest.isEmpty()) "+33" else "+33 " + rest.take(1) + rest.drop(1).chunked(2).joinToString(" ", prefix = if (rest.length > 1) " " else "")
            }
            c.startsWith("0") && !c.startsWith("00") && c.length <= 10 -> c.chunked(2).joinToString(" ")
            else -> c
        }
    }

    /** Numéros d'urgence européens et français : toujours composables. */
    val EMERGENCY = setOf("112", "15", "17", "18", "114", "115", "119", "191", "196", "197")

    fun isEmergency(raw: String): Boolean = clean(raw) in EMERGENCY

    /** Initiales d'un nom (« Sarah Martin » → « SM »), ou chaîne vide. */
    fun initials(name: String?): String {
        if (name.isNullOrBlank()) return ""
        val words = name.trim().split(Regex("\\s+")).filter { w -> w.firstOrNull()?.isLetter() == true }
        return when {
            words.isEmpty() -> ""
            words.size == 1 -> words[0].take(1).uppercase()
            else -> (words[0].take(1) + words[1].take(1)).uppercase()
        }
    }
}
