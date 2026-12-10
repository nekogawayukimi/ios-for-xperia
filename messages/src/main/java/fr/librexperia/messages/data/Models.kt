package fr.librexperia.messages.data

import androidx.compose.runtime.Immutable
import fr.librexperia.messages.util.PhoneNumbers

@Immutable
data class Participant(
    val address: String,
    val name: String? = null,
    val photoUri: String? = null,
    val contactId: Long? = null,
) {
    val displayName: String get() = name ?: PhoneNumbers.display(address)
    val isKnown: Boolean get() = contactId != null
}

@Immutable
data class Conversation(
    val threadId: Long,
    val participants: List<Participant>,
    val snippet: String,
    val date: Long,
    val unread: Boolean,
    val hasError: Boolean,
    val hasAttachment: Boolean,
    val pinned: Boolean,
    val muted: Boolean = false,
    /** Nom donné localement à un groupe. */
    val customName: String? = null,
    /** Brouillon non envoyé. */
    val draft: String? = null,
) {
    val isGroup: Boolean get() = participants.size > 1
    val title: String
        get() = when {
            !customName.isNullOrBlank() -> customName
            participants.isEmpty() -> "Inconnu"
            participants.size == 1 -> participants[0].displayName
            else -> participants.joinToString(", ") { it.name?.substringBefore(' ') ?: PhoneNumbers.display(it.address) }
        }
    val isKnown: Boolean get() = participants.any { it.isKnown }
    val canReply: Boolean get() = participants.isNotEmpty() && participants.none { PhoneNumbers.isNoReply(it.address) }
}

enum class Box { Inbox, Sent, Outbox, Failed, Queued, Draft }

enum class Delivery { None, Pending, Delivered, Failed }

@Immutable
data class MessagePart(
    val uri: String,
    val mimeType: String,
    val name: String?,
) {
    val isImage: Boolean get() = mimeType.startsWith("image/")
    val isVideo: Boolean get() = mimeType.startsWith("video/")
    val isAudio: Boolean get() = mimeType.startsWith("audio/")
    val isVCard: Boolean get() = mimeType.contains("vcard", ignoreCase = true)
}

@Immutable
data class Message(
    val id: Long,
    val isMms: Boolean,
    val threadId: Long,
    /** Expéditeur pour un message reçu, destinataire principal pour un message envoyé. */
    val address: String,
    val body: String,
    val date: Long,
    val box: Box,
    val delivery: Delivery,
    val subId: Int,
    val read: Boolean,
    val parts: List<MessagePart> = emptyList(),
    val subject: String? = null,
    /** MMS annoncé mais pas encore téléchargé. */
    val pendingDownload: PendingMms? = null,
) {
    val isIncoming: Boolean get() = box == Box.Inbox
    val isFailed: Boolean get() = box == Box.Failed || delivery == Delivery.Failed
    val isSending: Boolean get() = box == Box.Outbox || box == Box.Queued
    /** Clé stable entre SMS et MMS (leurs identifiants se chevauchent). */
    val key: String get() = (if (isMms) "m" else "s") + id
    val uri: String get() = (if (isMms) "content://mms/" else "content://sms/") + id
}

@Immutable
data class PendingMms(
    val contentLocation: String,
    val transactionId: String?,
    val sizeBytes: Long,
    val expirySeconds: Long?,
    val downloading: Boolean,
)

/** Résultat de recherche dans le texte des messages. */
@Immutable
data class SearchHit(val conversation: Conversation, val message: Message)
