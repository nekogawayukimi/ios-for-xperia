package fr.librexperia.phone.logic

/**
 * Codes de services supplémentaires GSM (norme 3GPP TS 22.030) envoyés à l'opérateur
 * en les « composant ». L'API directe d'Android pour le renvoi est réservée aux apps système.
 */
object GsmCodes {
    enum class Forward(val sc: String, val label: String) {
        Always("21", "Toujours"),
        Busy("67", "Si occupé"),
        NoReply("61", "Si pas de réponse"),
        Unreachable("62", "Si injoignable"),
    }

    /** Active (et enregistre) un renvoi : « **21*0612345678# », avec délai pour « pas de réponse ». */
    fun enableForward(kind: Forward, number: String, delaySeconds: Int? = null): String {
        val n = PhoneNumbers.clean(number).filter { it.isDigit() || it == '+' }
        require(n.isNotEmpty()) { "numéro vide" }
        val delay = if (kind == Forward.NoReply && delaySeconds != null) "**${delaySeconds.coerceIn(5, 30) / 5 * 5}" else ""
        return "**${kind.sc}*$n$delay#"
    }

    fun disableForward(kind: Forward): String = "##${kind.sc}#"

    fun queryForward(kind: Forward): String = "*#${kind.sc}#"

    /** Annule tous les renvois (inconditionnels et conditionnels). */
    const val CANCEL_ALL = "##002#"

    /** Annule seulement les renvois conditionnels. */
    const val CANCEL_CONDITIONAL = "##004#"

    const val CALL_WAITING_ON = "*43#"
    const val CALL_WAITING_OFF = "#43#"
    const val CALL_WAITING_QUERY = "*#43#"

    /** Délais acceptés par les réseaux pour « si pas de réponse » (pas de 5 s). */
    val NO_REPLY_DELAYS = listOf(5, 10, 15, 20, 25, 30)

    /** Vrai si la saisie du clavier est un code de service (MMI/USSD) plutôt qu'un numéro. */
    fun isServiceCode(typed: String): Boolean {
        val c = typed.trim()
        return c.endsWith("#") && (c.startsWith("*") || c.startsWith("#"))
    }
}
