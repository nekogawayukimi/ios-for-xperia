package fr.librexperia.messages.transport

/**
 * Couche d'envoi indépendante du protocole.
 *
 * L'interface ne sait rien des API Android : SMS, MMS et, plus tard, RCS en sont des
 * implémentations. Le choix du transport est fait par [TransportRouter] selon le
 * contenu du message et la disponibilité de chaque transport. Pour brancher le RCS
 * dès qu'Android ouvrira une API aux apps SMS tierces, il suffira de fournir une
 * implémentation de [MessageTransport] de type [TransportKind.Rcs] et de l'enregistrer
 * en tête de la liste du routeur (voir RcsTransport).
 */
enum class TransportKind { Rcs, Sms, Mms }

/** Pièce jointe à envoyer : [uri] est une URI de contenu lisible par l'app. */
data class OutgoingAttachment(
    val uri: String,
    val mimeType: String,
    val sizeBytes: Long,
    val name: String? = null,
) {
    val isImage: Boolean get() = mimeType.startsWith("image/")
    val isVideo: Boolean get() = mimeType.startsWith("video/")
}

/** Message à envoyer, tel que saisi dans la conversation. */
data class OutgoingMessage(
    val recipients: List<String>,
    val text: String,
    val attachments: List<OutgoingAttachment> = emptyList(),
    /** Identifiant d'abonnement (SIM) d'Android ; -1 = SIM par défaut du système. */
    val subscriptionId: Int = -1,
    val subject: String? = null,
    /** Fil Android existant, s'il est connu. */
    val threadId: Long? = null,
) {
    val isGroup: Boolean get() = recipients.size > 1
}

sealed interface SendResult {
    /** Le message est enregistré et confié au réseau ; l'état final arrive plus tard. */
    data class Queued(val transport: TransportKind, val messageUri: String?) : SendResult

    /** Échec immédiat (aucune SIM, pièce jointe trop lourde, etc.). */
    data class Failed(val transport: TransportKind?, val reason: String) : SendResult
}

interface MessageTransport {
    val kind: TransportKind

    /** Le transport est-il utilisable maintenant (service présent, connecté, autorisé) ? */
    fun isAvailable(): Boolean

    /** Ce transport sait-il porter ce message, selon les [RoutingPolicy] de l'utilisateur ? */
    fun supports(message: OutgoingMessage, policy: RoutingPolicy): Boolean

    suspend fun send(message: OutgoingMessage): SendResult
}

/** Préférences qui influencent le choix entre SMS et MMS. */
data class RoutingPolicy(
    /** Conversations de groupe en MMS (une seule conversation partagée) plutôt qu'en SMS séparés. */
    val groupAsMms: Boolean = true,
    /** Au-delà de ce nombre de segments SMS, passer en MMS (0 = jamais). */
    val maxSmsSegments: Int = 0,
)

/** Règles pures (testées) partagées par les transports SMS et MMS. */
object RoutingRules {
    /** Vrai si le message ne peut pas partir en simple SMS. */
    fun needsMms(message: OutgoingMessage, policy: RoutingPolicy, smsSegments: Int): Boolean =
        message.attachments.isNotEmpty() ||
            !message.subject.isNullOrBlank() ||
            (message.isGroup && policy.groupAsMms) ||
            (policy.maxSmsSegments > 0 && smsSegments > policy.maxSmsSegments)
}

/**
 * Choisit le transport : le premier de [transports] (ordre de préférence) qui est
 * disponible et qui accepte le message. L'ordre conseillé est RCS, SMS, MMS.
 */
class TransportRouter(
    private val transports: List<MessageTransport>,
    private val policy: () -> RoutingPolicy,
) {
    fun choose(message: OutgoingMessage): MessageTransport? {
        val p = policy()
        return transports.firstOrNull { it.isAvailable() && it.supports(message, p) }
    }

    suspend fun send(message: OutgoingMessage): SendResult {
        if (message.recipients.isEmpty()) return SendResult.Failed(null, "Aucun destinataire")
        if (message.text.isBlank() && message.attachments.isEmpty()) return SendResult.Failed(null, "Message vide")
        val t = choose(message) ?: return SendResult.Failed(null, "Aucun moyen d'envoi disponible")
        return t.send(message)
    }

    /** Transport qui serait utilisé, pour l'affichage (« SMS », « MMS »). */
    fun preview(message: OutgoingMessage): TransportKind? = choose(message)?.kind
}
