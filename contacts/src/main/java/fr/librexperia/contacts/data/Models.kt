package fr.librexperia.contacts.data

import fr.librexperia.contacts.logic.AddressField
import fr.librexperia.contacts.logic.Birthday
import fr.librexperia.contacts.logic.EmailField
import fr.librexperia.contacts.logic.PhoneField
import java.util.UUID

/** Référence stable d'un contact (clé de recherche Android) ou de « Ma fiche ». */
data class ContactRef(val id: Long, val lookupKey: String, val isProfile: Boolean = false)

/** Compte dans lequel un contact est enregistré (Google, téléphone, SIM…). */
data class ContactAccount(val type: String?, val name: String?, val label: String, val kind: Kind) {
    enum class Kind { Phone, Google, Sim, Other }

    val key: String get() = "${type.orEmpty()}|${name.orEmpty()}"

    companion object {
        val Phone = ContactAccount(null, null, "Téléphone", Kind.Phone)
    }
}

/** Une ligne de données Android modifiable (téléphone, e-mail…), avec son identifiant. */
data class Item<T>(
    val value: T,
    val dataId: Long? = null,
    val rawContactId: Long? = null,
    val key: String = UUID.randomUUID().toString(),
)

data class RawInfo(val id: Long, val account: ContactAccount)

data class ContactDetail(
    val ref: ContactRef,
    val displayName: String,
    val starred: Boolean,
    val photoUri: String?,
    val thumbnailUri: String?,
    val customRingtone: String?,
    val rawContacts: List<RawInfo>,
    /** Contact brut principal : celui qui porte le nom, sinon le premier. Les ajouts y sont écrits. */
    val primaryRawId: Long?,
    val nameDataId: Long? = null,
    val givenName: String = "",
    val familyName: String = "",
    val middleName: String = "",
    val prefix: String = "",
    val suffix: String = "",
    val orgDataId: Long? = null,
    val organization: String = "",
    val jobTitle: String = "",
    val nicknameDataId: Long? = null,
    val nickname: String = "",
    val noteDataId: Long? = null,
    val note: String = "",
    val birthdayDataId: Long? = null,
    val birthday: Birthday? = null,
    val photoDataId: Long? = null,
    val phones: List<Item<PhoneField>> = emptyList(),
    val emails: List<Item<EmailField>> = emptyList(),
    val addresses: List<Item<AddressField>> = emptyList(),
) {
    val accounts: List<ContactAccount> get() = rawContacts.map { it.account }.distinct()
}

/** Changement de photo demandé dans l'écran de modification. */
sealed interface PhotoChange {
    data object Unchanged : PhotoChange
    data object Remove : PhotoChange
    class Set(val jpeg: ByteArray) : PhotoChange
}

/** État de l'écran de modification (création ou modification). */
data class ContactDraft(
    val givenName: String = "",
    val familyName: String = "",
    val organization: String = "",
    val jobTitle: String = "",
    val nickname: String = "",
    val phones: List<Item<PhoneField>> = emptyList(),
    val emails: List<Item<EmailField>> = emptyList(),
    val addresses: List<Item<AddressField>> = emptyList(),
    val birthday: Birthday? = null,
    val note: String = "",
    val photo: PhotoChange = PhotoChange.Unchanged,
    val account: ContactAccount = ContactAccount.Phone,
) {
    val isEmpty: Boolean
        get() = givenName.isBlank() && familyName.isBlank() && organization.isBlank() && nickname.isBlank() &&
            phones.none { it.value.number.isNotBlank() } && emails.none { it.value.address.isNotBlank() }

    companion object {
        fun from(d: ContactDetail) = ContactDraft(
            givenName = d.givenName.ifBlank { if (d.familyName.isBlank() && d.organization.isBlank()) d.displayName else "" },
            familyName = d.familyName,
            organization = d.organization,
            jobTitle = d.jobTitle,
            nickname = d.nickname,
            phones = d.phones,
            emails = d.emails,
            addresses = d.addresses,
            birthday = d.birthday,
            note = d.note,
            account = d.accounts.firstOrNull() ?: ContactAccount.Phone,
        )
    }
}
