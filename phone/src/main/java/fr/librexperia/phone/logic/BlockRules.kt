package fr.librexperia.phone.logic

import org.json.JSONArray
import org.json.JSONObject

/** Type de série bloquée. */
enum class RuleKind { StartsWith, Contains, Range }

/**
 * Série de numéros bloqués. [value] et [valueEnd] sont stockés sous forme nationale
 * (« 0162 », ou bornes de plage « 0162000000 » à « 0162999999 »).
 */
data class BlockRule(
    val id: String,
    val kind: RuleKind,
    val value: String,
    val valueEnd: String = "",
    val keepTrace: Boolean = true,
    val applyToSms: Boolean = true,
    val enabled: Boolean = true,
) {
    fun matches(number: String): Boolean {
        if (!enabled) return false
        val n = PhoneNumbers.normalize(number)
        if (n.isEmpty()) return false
        return when (kind) {
            RuleKind.StartsWith -> value.isNotEmpty() && n.startsWith(PhoneNumbers.normalize(value))
            RuleKind.Contains -> {
                val v = PhoneNumbers.clean(value)
                v.isNotEmpty() && (n.contains(v) || PhoneNumbers.clean(number).contains(v))
            }
            RuleKind.Range -> inRange(n, PhoneNumbers.normalize(value), PhoneNumbers.normalize(valueEnd))
        }
    }

    /** Libellé affiché : « 0162* », « contient 7845 », « 01 62 00 00 00 → 01 62 99 99 99 ». */
    fun display(): String = when (kind) {
        RuleKind.StartsWith -> PhoneNumbers.format(value) + " *"
        RuleKind.Contains -> "… $value …"
        RuleKind.Range -> PhoneNumbers.format(value) + " → " + PhoneNumbers.format(valueEnd)
    }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("kind", kind.name).put("value", value).put("valueEnd", valueEnd)
        .put("keepTrace", keepTrace).put("applyToSms", applyToSms).put("enabled", enabled)

    companion object {
        private fun inRange(n: String, start: String, end: String): Boolean {
            if (start.isEmpty() || end.isEmpty()) return false
            if (n.length != start.length || n.length != end.length) return false
            if (n.any { !it.isDigit() } || start.any { !it.isDigit() } || end.any { !it.isDigit() }) return false
            val lo = minOf(start, end)
            val hi = maxOf(start, end)
            // Même longueur : la comparaison de chaînes de chiffres suit l'ordre numérique.
            return n in lo..hi
        }

        fun fromJson(o: JSONObject): BlockRule? = runCatching {
            BlockRule(
                id = o.getString("id"),
                kind = RuleKind.valueOf(o.getString("kind")),
                value = o.optString("value"),
                valueEnd = o.optString("valueEnd"),
                keepTrace = o.optBoolean("keepTrace", true),
                applyToSms = o.optBoolean("applyToSms", true),
                enabled = o.optBoolean("enabled", true),
            )
        }.getOrNull()

        fun listToJson(rules: List<BlockRule>): String = JSONArray().apply { rules.forEach { put(it.toJson()) } }.toString()

        fun listFromJson(json: String?): List<BlockRule> {
            if (json.isNullOrBlank()) return emptyList()
            return runCatching {
                val a = JSONArray(json)
                (0 until a.length()).mapNotNull { fromJson(a.getJSONObject(it)) }
            }.getOrDefault(emptyList())
        }
    }
}

/** Préfixes réservés par l'ARCEP au démarchage téléphonique (décision 2022-1583). */
object ArcepPrefixes {
    val METROPOLE = listOf("0162", "0163", "0270", "0271", "0377", "0378", "0424", "0425", "0568", "0569", "0948", "0949")
    val OUTRE_MER = listOf("09475", "09476", "09477", "09478", "09479")
    val ALL = METROPOLE + OUTRE_MER

    fun matches(number: String): String? {
        val n = PhoneNumbers.normalize(number)
        return ALL.firstOrNull { n.startsWith(it) }
    }
}

/** Décision du filtre pour un appel ou un SMS entrant. */
sealed interface BlockDecision {
    data object Allow : BlockDecision
    data class Block(val reason: String, val ruleId: String?, val keepTrace: Boolean) : BlockDecision
}

/** Réglages du filtre, indépendants d'Android. */
data class BlockConfig(
    val rules: List<BlockRule> = emptyList(),
    val blockArcep: Boolean = false,
    val blockHidden: Boolean = false,
    val blockSms: Boolean = false,
) {
    /**
     * [number] null ou vide = numéro masqué. [isContact] : les contacts ne sont jamais bloqués.
     * [forSms] : seules les règles qui s'appliquent aux SMS comptent, si l'option est activée.
     */
    fun decide(number: String?, isContact: Boolean, forSms: Boolean = false): BlockDecision {
        if (isContact) return BlockDecision.Allow
        if (forSms && !blockSms) return BlockDecision.Allow
        if (number.isNullOrBlank()) {
            return if (blockHidden && !forSms) BlockDecision.Block("Numéro masqué", ARCEP_HIDDEN, true) else BlockDecision.Allow
        }
        if (PhoneNumbers.isEmergency(number)) return BlockDecision.Allow
        if (blockArcep) {
            ArcepPrefixes.matches(number)?.let { return BlockDecision.Block("Démarchage ($it)", ARCEP_ID, true) }
        }
        rules.firstOrNull { (!forSms || it.applyToSms) && it.matches(number) }?.let {
            return BlockDecision.Block("Série ${it.display()}", it.id, it.keepTrace)
        }
        return BlockDecision.Allow
    }

    companion object {
        const val ARCEP_ID = "arcep"
        const val ARCEP_HIDDEN = "hidden"
    }
}
