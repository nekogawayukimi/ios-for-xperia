package fr.librexperia.privacy.filter

/** Raison d'une décision, affichée dans le journal. */
enum class Verdict { Blocked, Allowed, Protected, UserBlocked, UserAllowed, Paused }

data class Decision(val verdict: Verdict, val category: TrackerCategory? = null, val rule: String? = null) {
    val blocked: Boolean get() = verdict == Verdict.Blocked || verdict == Verdict.UserBlocked
}

/**
 * Décide si un nom de domaine doit être bloqué. Logique pure (testée en JVM).
 *
 * Ordre : 1) règles de l'utilisateur (la plus précise gagne, « autoriser » en cas d'égalité) ;
 * 2) listes intégrées (la plus précise gagne entre domaine protégé et domaine de pistage,
 * « protégé » en cas d'égalité) ; seules les catégories activées bloquent.
 */
class DomainFilter(
    blockRules: List<BlockRule> = DomainLists.blockRules,
    protectedDomains: List<String> = DomainLists.protectedDomains,
    private val enabled: Set<TrackerCategory> = TrackerCategory.entries.filter { it.defaultOn }.toSet(),
    userAllow: Set<String> = emptySet(),
    userBlock: Set<String> = emptySet(),
) {
    private val block: Map<String, TrackerCategory> = blockRules.associate { normalize(it.domain) to it.category }
    private val protect: Set<String> = protectedDomains.mapTo(HashSet()) { normalize(it) }
    private val uAllow: Set<String> = userAllow.mapTo(HashSet()) { normalize(it) }
    private val uBlock: Set<String> = userBlock.mapTo(HashSet()) { normalize(it) }

    fun decide(rawHost: String): Decision {
        val host = normalize(rawHost)
        if (host.isEmpty()) return Decision(Verdict.Allowed)
        val suffixes = suffixesOf(host)
        for (s in suffixes) {
            if (s in uAllow) return Decision(Verdict.UserAllowed, rule = s)
            if (s in uBlock) return Decision(Verdict.UserBlocked, block[s], rule = s)
        }
        for (s in suffixes) {
            if (s in protect) return Decision(Verdict.Protected, rule = s)
            val c = block[s]
            if (c != null && c in enabled) return Decision(Verdict.Blocked, c, s)
        }
        return Decision(Verdict.Allowed)
    }

    /** Catégorie de pistage connue pour ce domaine, même si elle est désactivée. */
    fun categoryOf(rawHost: String): TrackerCategory? {
        for (s in suffixesOf(normalize(rawHost))) {
            if (s in protect) return null
            block[s]?.let { return it }
        }
        return null
    }

    companion object {
        fun normalize(host: String): String = host.trim().trimEnd('.').lowercase()

        /** « a.b.c.com » → [a.b.c.com, b.c.com, c.com, com], du plus précis au plus large. */
        fun suffixesOf(host: String): List<String> {
            if (host.isEmpty()) return emptyList()
            val out = ArrayList<String>(6)
            var i = 0
            out += host
            while (true) {
                val dot = host.indexOf('.', i)
                if (dot < 0 || dot == host.length - 1) break
                out += host.substring(dot + 1)
                i = dot + 1
            }
            return out
        }

        /** Validation légère d'un domaine saisi par l'utilisateur. */
        fun isValidDomain(input: String): Boolean {
            val d = normalize(input)
            if (d.length !in 3..253 || '.' !in d) return false
            return d.split('.').all { label ->
                label.length in 1..63 && label.first() != '-' && label.last() != '-' &&
                    label.all { it in 'a'..'z' || it in '0'..'9' || it == '-' || it == '_' }
            }
        }
    }
}
