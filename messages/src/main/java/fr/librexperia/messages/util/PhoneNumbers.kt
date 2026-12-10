package fr.librexperia.messages.util

/** Outils de numéros de téléphone (France par défaut). */
object PhoneNumbers {
    /** Garde chiffres et « + » initial ; « 0033 » devient « +33 ». */
    fun normalize(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.any { it.isLetter() } && !trimmed.contains('@')) return trimmed // expéditeur alphanumérique
        if (trimmed.contains('@')) return trimmed.lowercase()
        val digits = trimmed.filterIndexed { i, c -> c.isDigit() || (c == '+' && i == 0) }
        return if (digits.startsWith("00")) "+" + digits.drop(2) else digits
    }

    /** Deux numéros désignent-ils la même ligne (« 06… » et « +336… ») ? */
    fun same(a: String, b: String): Boolean {
        val na = normalize(a)
        val nb = normalize(b)
        if (na == nb) return true
        val da = na.filter { it.isDigit() }
        val db = nb.filter { it.isDigit() }
        if (da.length < 7 || db.length < 7) return false
        val n = minOf(9, da.length, db.length)
        return da.takeLast(n) == db.takeLast(n)
    }

    /** Clé stable pour regrouper (9 derniers chiffres, ou texte en minuscules). */
    fun key(raw: String): String {
        val n = normalize(raw)
        val d = n.filter { it.isDigit() }
        return if (d.length >= 7 && n.none { it.isLetter() }) d.takeLast(9) else n.lowercase()
    }

    /** Expéditeur auquel on ne peut pas répondre (nom de service, numéro court). */
    fun isNoReply(raw: String): Boolean {
        val n = normalize(raw)
        if (n.contains('@')) return false
        if (n.any { it.isLetter() }) return true
        return n.filter { it.isDigit() }.length in 1..6
    }

    /** Affichage lisible : « +33612345678 » → « 06 12 34 56 78 ». */
    fun display(raw: String): String {
        val n = normalize(raw)
        if (n.any { it.isLetter() } || n.contains('@')) return raw.trim()
        val national = when {
            n.startsWith("+33") && n.length == 12 -> "0" + n.drop(3)
            n.length == 10 && n.startsWith("0") -> n
            else -> return if (n.startsWith("+") && n.length > 6) groupInternational(n) else n
        }
        return national.chunked(2).joinToString(" ")
    }

    private fun groupInternational(n: String): String {
        val cc = n.drop(1).take(if (n.getOrNull(1) == '1' || n.getOrNull(1) == '7') 1 else 2)
        val rest = n.drop(1 + cc.length)
        return "+$cc " + rest.chunked(2).joinToString(" ")
    }

    /** Initiales pour l'avatar (« Sarah Martin » → « SM »). */
    fun initials(name: String): String {
        val words = name.trim().split(Regex("\\s+")).filter { w -> w.firstOrNull()?.isLetter() == true }
        return when {
            words.isEmpty() -> ""
            words.size == 1 -> words[0].take(1).uppercase()
            else -> (words[0].take(1) + words.last().take(1)).uppercase()
        }
    }
}
