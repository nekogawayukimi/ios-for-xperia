package fr.librexperia.contacts.data

import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import fr.librexperia.contacts.logic.AddressKind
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
