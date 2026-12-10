package fr.librexperia.messages.util

/** Détection des messages faits uniquement d'émojis (affichés en grand, sans bulle). */
object Emoji {
    private fun isEmojiBase(cp: Int): Boolean =
        cp in 0x1F000..0x1FAFF || cp in 0x2600..0x27BF || cp in 0x2B00..0x2BFF ||
            cp in 0x2190..0x21FF || cp in 0x2300..0x23FF || cp in 0x2900..0x297F ||
            cp == 0x00A9 || cp == 0x00AE || cp == 0x203C || cp == 0x2049 || cp == 0x2122 || cp == 0x2139 ||
            cp == 0x3030 || cp == 0x303D || cp == 0x3297 || cp == 0x3299

    private fun isModifier(cp: Int): Boolean =
        cp == 0xFE0F || cp == 0xFE0E || cp == 0x20E3 || cp in 0x1F3FB..0x1F3FF || cp in 0xE0020..0xE007F

    private fun isRegional(cp: Int) = cp in 0x1F1E6..0x1F1FF

    /**
     * Nombre d'émojis si le texte n'est fait que d'émojis (espaces ignorés), sinon 0.
     * Les séquences (ZWJ, couleurs de peau, drapeaux, touches 1️⃣) comptent pour un.
     */
    fun count(text: String): Int {
        val cps = text.codePoints().toArray().filterNot { Character.isWhitespace(it) }
        if (cps.isEmpty()) return 0
        var i = 0
        var n = 0
        while (i < cps.size) {
            val cp = cps[i]
            val keycapBase = (cp in '0'.code..'9'.code || cp == '#'.code || cp == '*'.code) &&
                cps.drop(i + 1).take(2).contains(0x20E3)
            if (!isEmojiBase(cp) && !keycapBase) return 0
            i++
            if (isRegional(cp) && i < cps.size && isRegional(cps[i])) i++
            while (i < cps.size) {
                when {
                    isModifier(cps[i]) -> i++
                    cps[i] == 0x200D && i + 1 < cps.size -> i += 2
                    else -> break
                }
            }
            n++
        }
        return n
    }

    /** Vrai pour 1 à 3 émojis seuls, comme sur l'équivalent iOS. */
    fun isBig(text: String): Boolean = count(text) in 1..3
}
