package fr.librexperia.messages.util

/**
 * Repère un code de vérification dans un SMS (« Votre code est 482910 », « G-123456 »,
 * « code : 482 910 »). Retourne null si le message ne parle pas de code.
 */
object OtpExtractor {
    private val KEYWORDS = listOf(
        "code", "vérification", "verification", "otp", "passcode", "pin", "authentification",
        "authentication", "confirmation", "sécurité", "security", "connexion", "login", "2fa",
        "mot de passe", "password", "identifiant", "valider", "validation", "one-time", "usage unique",
    )

    // 4 à 8 chiffres, éventuellement préfixés (G-123456) ou coupés en deux groupes (482 910 / 482-910).
    private val CANDIDATE = Regex("""(?<![\d.,/:€$])(?:[A-Z]{1,3}-)?(\d{3,4}[ -]\d{3,4}|\d{4,8})(?![\d.,/:]?\d)(?!\s?(?:€|eur|euros?|%|h\d|min))""", RegexOption.IGNORE_CASE)

    fun extract(body: String): String? {
        val lower = body.lowercase()
        if (KEYWORDS.none { lower.contains(it) }) return null
        val keywordPos = KEYWORDS.mapNotNull { k -> lower.indexOf(k).takeIf { it >= 0 } }.minOrNull() ?: 0
        return CANDIDATE.findAll(body)
            .map { it.groupValues[1].replace(" ", "").replace("-", "") to it.range.first }
            .filter { (code, _) -> code.length in 4..8 }
            .filterNot { (code, _) -> looksLikeYear(code) && body.length > 40 }
            .minByOrNull { (_, at) -> kotlin.math.abs(at - keywordPos) }
            ?.first
    }

    private fun looksLikeYear(code: String) = code.length == 4 && code.toInt() in 1990..2099
}
