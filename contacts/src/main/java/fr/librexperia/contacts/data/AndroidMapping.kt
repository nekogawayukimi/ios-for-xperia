package fr.librexperia.contacts.data

import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Relation
import android.provider.ContactsContract.CommonDataKinds.Website
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import fr.librexperia.contacts.logic.AddressKind
import fr.librexperia.contacts.logic.DateKind
import fr.librexperia.contacts.logic.RelationKind
import fr.librexperia.contacts.logic.WebsiteKind
import fr.librexperia.contacts.logic.EmailKind
import fr.librexperia.contacts.logic.PhoneKind

/** Correspondances entre les types de champs du projet et ceux de ContactsContract. */
object AndroidMapping {
    fun phoneKind(type: Int): PhoneKind = when (type) {
        Phone.TYPE_MOBILE -> PhoneKind.MOBILE
        Phone.TYPE_HOME -> PhoneKind.HOME
        Phone.TYPE_WORK -> PhoneKind.WORK
        Phone.TYPE_MAIN -> PhoneKind.MAIN
        Phone.TYPE_WORK_MOBILE -> PhoneKind.WORK_MOBILE
        Phone.TYPE_FAX_WORK -> PhoneKind.FAX_WORK
        Phone.TYPE_FAX_HOME -> PhoneKind.FAX_HOME
        Phone.TYPE_PAGER, Phone.TYPE_WORK_PAGER -> PhoneKind.PAGER
        Phone.TYPE_CUSTOM -> PhoneKind.CUSTOM
        else -> PhoneKind.OTHER
    }

    fun phoneType(kind: PhoneKind): Int = when (kind) {
        PhoneKind.MOBILE -> Phone.TYPE_MOBILE
        PhoneKind.HOME -> Phone.TYPE_HOME
        PhoneKind.WORK -> Phone.TYPE_WORK
        PhoneKind.MAIN -> Phone.TYPE_MAIN
        PhoneKind.WORK_MOBILE -> Phone.TYPE_WORK_MOBILE
        PhoneKind.FAX_WORK -> Phone.TYPE_FAX_WORK
        PhoneKind.FAX_HOME -> Phone.TYPE_FAX_HOME
        PhoneKind.PAGER -> Phone.TYPE_PAGER
        PhoneKind.OTHER -> Phone.TYPE_OTHER
        PhoneKind.CUSTOM -> Phone.TYPE_CUSTOM
    }

    fun emailKind(type: Int): EmailKind = when (type) {
        Email.TYPE_HOME -> EmailKind.HOME
        Email.TYPE_WORK -> EmailKind.WORK
        Email.TYPE_MOBILE -> EmailKind.MOBILE
        Email.TYPE_CUSTOM -> EmailKind.CUSTOM
        else -> EmailKind.OTHER
    }

    fun emailType(kind: EmailKind): Int = when (kind) {
        EmailKind.HOME -> Email.TYPE_HOME
        EmailKind.WORK -> Email.TYPE_WORK
        EmailKind.MOBILE -> Email.TYPE_MOBILE
        EmailKind.OTHER -> Email.TYPE_OTHER
        EmailKind.CUSTOM -> Email.TYPE_CUSTOM
    }

    fun addressKind(type: Int): AddressKind = when (type) {
        StructuredPostal.TYPE_HOME -> AddressKind.HOME
        StructuredPostal.TYPE_WORK -> AddressKind.WORK
        StructuredPostal.TYPE_CUSTOM -> AddressKind.CUSTOM
        else -> AddressKind.OTHER
    }

    fun addressType(kind: AddressKind): Int = when (kind) {
        AddressKind.HOME -> StructuredPostal.TYPE_HOME
        AddressKind.WORK -> StructuredPostal.TYPE_WORK
        AddressKind.OTHER -> StructuredPostal.TYPE_OTHER
        AddressKind.CUSTOM -> StructuredPostal.TYPE_CUSTOM
    }
}

/** Types des sites web, relations et dates. */
object AndroidMapping2 {
    fun websiteKind(type: Int): WebsiteKind = when (type) {
        Website.TYPE_HOMEPAGE -> WebsiteKind.HOMEPAGE
        Website.TYPE_HOME -> WebsiteKind.HOME
        Website.TYPE_WORK -> WebsiteKind.WORK
        Website.TYPE_BLOG -> WebsiteKind.BLOG
        Website.TYPE_PROFILE -> WebsiteKind.PROFILE
        Website.TYPE_CUSTOM -> WebsiteKind.CUSTOM
        else -> WebsiteKind.OTHER
    }

    fun websiteType(kind: WebsiteKind): Int = when (kind) {
        WebsiteKind.HOMEPAGE -> Website.TYPE_HOMEPAGE
        WebsiteKind.HOME -> Website.TYPE_HOME
        WebsiteKind.WORK -> Website.TYPE_WORK
        WebsiteKind.BLOG -> Website.TYPE_BLOG
        WebsiteKind.PROFILE -> Website.TYPE_PROFILE
        WebsiteKind.OTHER -> Website.TYPE_OTHER
        WebsiteKind.CUSTOM -> Website.TYPE_CUSTOM
    }

    private val relations = listOf(
        RelationKind.ASSISTANT to Relation.TYPE_ASSISTANT,
        RelationKind.BROTHER to Relation.TYPE_BROTHER,
        RelationKind.CHILD to Relation.TYPE_CHILD,
        RelationKind.DOMESTIC_PARTNER to Relation.TYPE_DOMESTIC_PARTNER,
        RelationKind.FATHER to Relation.TYPE_FATHER,
        RelationKind.FRIEND to Relation.TYPE_FRIEND,
        RelationKind.MANAGER to Relation.TYPE_MANAGER,
        RelationKind.MOTHER to Relation.TYPE_MOTHER,
        RelationKind.PARENT to Relation.TYPE_PARENT,
        RelationKind.PARTNER to Relation.TYPE_PARTNER,
        RelationKind.REFERRED_BY to Relation.TYPE_REFERRED_BY,
        RelationKind.RELATIVE to Relation.TYPE_RELATIVE,
        RelationKind.SISTER to Relation.TYPE_SISTER,
        RelationKind.SPOUSE to Relation.TYPE_SPOUSE,
        RelationKind.CUSTOM to Relation.TYPE_CUSTOM,
    )

    fun relationKind(type: Int): RelationKind = relations.firstOrNull { it.second == type }?.first ?: RelationKind.CUSTOM

    fun relationType(kind: RelationKind): Int = relations.first { it.first == kind }.second

    fun dateKind(type: Int): DateKind = when (type) {
        Event.TYPE_ANNIVERSARY -> DateKind.ANNIVERSARY
        Event.TYPE_CUSTOM -> DateKind.CUSTOM
        else -> DateKind.OTHER
    }

    fun dateType(kind: DateKind): Int = when (kind) {
        DateKind.ANNIVERSARY -> Event.TYPE_ANNIVERSARY
        DateKind.OTHER -> Event.TYPE_OTHER
        DateKind.CUSTOM -> Event.TYPE_CUSTOM
    }
}
