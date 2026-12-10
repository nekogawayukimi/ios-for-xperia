package fr.librexperia.contacts.data

import fr.librexperia.contacts.logic.AddressField
import fr.librexperia.contacts.logic.Birthday
import fr.librexperia.contacts.logic.DateField
import fr.librexperia.contacts.logic.EmailField
import fr.librexperia.contacts.logic.PhoneField
import fr.librexperia.contacts.logic.RelationField
import fr.librexperia.contacts.logic.WebsiteField
import java.util.UUID

/** Référence stable d'un contact (clé de recherche Android) ou de « Ma fiche ». */
data class ContactRef(val id: Long, val lookupKey: String, val isProfile: Boolean = false)

/** Compte dans lequel un contact est enregistré (Google, téléphone, SIM…). */
data class ContactAccount(val type: String?, val name: String?, val label: String, val kind: Kind) {
    enum class Kind { Phone, Google, Sim, Other }

    val key: String get() = keyOf(type, name)

    companion object {
        val Phone = ContactAccount(null, null, "Téléphone", Kind.Phone)

        fun keyOf(type: String?, name: String?) = "${type.orEmpty()}|${name.orEmpty()}"
    }
}

/** Liste de contacts (groupe Android) d'un compte. */
data class ContactGroup(
    val id: Long,
    val title: String,
    val account: ContactAccount,
    val count: Int,
    val readOnly: Boolean,
)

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
    val phoneticGivenName: String = "",
    val phoneticFamilyName: String = "",
    val orgDataId: Long? = null,
    val organization: String = "",
    val department: String = "",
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
    val websites: List<Item<WebsiteField>> = emptyList(),
    val relations: List<Item<RelationField>> = emptyList(),
    val dates: List<Item<DateField>> = emptyList(),
    val groupIds: Set<Long> = emptySet(),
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
    val prefix: String = "",
    val givenName: String = "",
    val middleName: String = "",
    val familyName: String = "",
    val suffix: String = "",
    val phoneticGivenName: String = "",
    val phoneticFamilyName: String = "",
    val nickname: String = "",
    val organization: String = "",
    val department: String = "",
    val jobTitle: String = "",
    val phones: List<Item<PhoneField>> = emptyList(),
    val emails: List<Item<EmailField>> = emptyList(),
    val addresses: List<Item<AddressField>> = emptyList(),
    val websites: List<Item<WebsiteField>> = emptyList(),
    val relations: List<Item<RelationField>> = emptyList(),
    val dates: List<Item<DateField>> = emptyList(),
    val birthday: Birthday? = null,
    val note: String = "",
    val photo: PhotoChange = PhotoChange.Unchanged,
    val account: ContactAccount = ContactAccount.Phone,
) {
    val isEmpty: Boolean
        get() = givenName.isBlank() && familyName.isBlank() && organization.isBlank() && nickname.isBlank() &&
            phones.none { it.value.number.isNotBlank() } && emails.none { it.value.address.isNotBlank() }

    val hasStructuredNameExtras: Boolean
        get() = listOf(prefix, middleName, suffix, phoneticGivenName, phoneticFamilyName).any { it.isNotBlank() }

    companion object {
        fun from(d: ContactDetail) = ContactDraft(
            prefix = d.prefix,
            givenName = d.givenName.ifBlank {
                if (d.familyName.isBlank() && d.organization.isBlank() && d.nickname.isBlank()) d.displayName else ""
            },
            middleName = d.middleName,
            familyName = d.familyName,
            suffix = d.suffix,
            phoneticGivenName = d.phoneticGivenName,
            phoneticFamilyName = d.phoneticFamilyName,
            nickname = d.nickname,
            organization = d.organization,
            department = d.department,
            jobTitle = d.jobTitle,
            phones = d.phones,
            emails = d.emails,
            addresses = d.addresses,
            websites = d.websites,
            relations = d.relations,
            dates = d.dates,
            birthday = d.birthday,
            note = d.note,
            account = d.accounts.firstOrNull() ?: ContactAccount.Phone,
        )
    }
}
