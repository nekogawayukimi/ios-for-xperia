package fr.librexperia.messages.transport

/**
 * Emplacement réservé au RCS.
 *
 * Décision du 10/12/2026 : SMS et MMS en v1, pas de passerelle Google Messages. Aucune
 * API RCS n'est ouverte aux apps SMS tierces sur Android 14. Le jour où une API
 * officielle existe, cette classe devra :
 *  - renvoyer `true` dans [isAvailable] quand le service RCS est enregistré ;
 *  - vérifier dans [supports] la capacité RCS de chaque destinataire ;
 *  - envoyer dans [send] puis écrire le message dans le fournisseur de messages.
 * Le routeur la consulte déjà en premier : rien d'autre ne sera à changer dans l'app.
 */
class RcsTransport : MessageTransport {
    override val kind = TransportKind.Rcs
    override fun isAvailable(): Boolean = false
    override fun supports(message: OutgoingMessage, policy: RoutingPolicy): Boolean = false
    override suspend fun send(message: OutgoingMessage): SendResult =
        SendResult.Failed(kind, "RCS non disponible sur cet appareil")
}
