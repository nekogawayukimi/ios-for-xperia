package fr.librexperia.contacts.vcard

import fr.librexperia.contacts.logic.AddressField
import fr.librexperia.contacts.logic.AddressKind
import fr.librexperia.contacts.logic.Birthday
import fr.librexperia.contacts.logic.EmailField
import fr.librexperia.contacts.logic.EmailKind
import fr.librexperia.contacts.logic.PhoneField
import fr.librexperia.contacts.logic.PhoneKind
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VCardTest {
    @Test
    fun lectureVCard3() {
        val text = """
            BEGIN:VCARD
            VERSION:3.0
            N:Martin;Sarah;;;
            FN:Sarah Martin
            ORG:Atelier\, Vélo;Accueil
            TEL;TYPE=CELL:06 12 34 56 78
            TEL;TYPE=WORK,VOICE:01 02 03 04 05
            item1.EMAIL;TYPE=INTERNET,HOME:sarah.martin@exemple.fr
            ADR;TYPE=HOME:;;12 rue des Lilas;Paris;;75011;France
            BDAY:1990-03-14
            NOTE:Première ligne\nSeconde ligne
            END:VCARD
        """.trimIndent()
        val c = VCard.parse(text).single()
        assertEquals("Sarah", c.givenName)
        assertEquals("Martin", c.familyName)
        assertEquals("Sarah Martin", c.displayName)
        assertEquals("Atelier, Vélo, Accueil", c.organization)
        assertEquals(listOf(PhoneField("06 12 34 56 78", PhoneKind.MOBILE), PhoneField("01 02 03 04 05", PhoneKind.WORK)), c.phones)
        assertEquals(listOf(EmailField("sarah.martin@exemple.fr", EmailKind.HOME)), c.emails)
        assertEquals(AddressField(street = "12 rue des Lilas", postcode = "75011", city = "Paris", country = "France", kind = AddressKind.HOME), c.addresses.single())
        assertEquals(Birthday(1990, 3, 14), c.birthday)
        assertEquals("Première ligne\nSeconde ligne", c.note)
    }

    @Test
    fun lectureVCard21QuotedPrintableEtPliage() {
        val text = "BEGIN:VCARD\r\n" +
            "VERSION:2.1\r\n" +
            "N;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:Bensa=C3=AF=\r\n" +
            "d;Nadia;;;\r\n" +
            "TEL;CELL;VOICE:+33698765432\r\n" +
            "TEL;HOME:0102030405\r\n" +
            "NOTE:Une note tr\r\n" +
            " ès longue\r\n" +
            "END:VCARD\r\n" +
            "BEGIN:VCARD\r\n" +
            "VERSION:2.1\r\n" +
            "FN:Maman\r\n" +
            "TEL:0611111111\r\n" +
            "BDAY:--0314\r\n" +
            "END:VCARD\r\n"
        val list = VCard.parse(text)
        assertEquals(2, list.size)
        assertEquals("Bensaïd", list[0].familyName)
        assertEquals("Nadia", list[0].givenName)
        assertEquals(PhoneKind.MOBILE, list[0].phones[0].kind)
        assertEquals(PhoneKind.HOME, list[0].phones[1].kind)
        assertEquals("Une note très longue", list[0].note)
        assertEquals("Maman", list[1].displayName)
        assertEquals(Birthday(null, 3, 14), list[1].birthday)
    }

    @Test
    fun allerRetour() {
        val original = VCardContact(
            givenName = "Léa",
            familyName = "Dubois",
            formattedName = "Léa Dubois",
            organization = "Mairie; service état civil",
            phones = listOf(PhoneField("06 00 00 00 01", PhoneKind.MOBILE), PhoneField("01 00 00 00 02", PhoneKind.FAX_WORK)),
            emails = listOf(EmailField("lea@exemple.fr", EmailKind.WORK)),
            addresses = listOf(AddressField(street = "1 place de la Mairie", postcode = "69001", city = "Lyon", kind = AddressKind.WORK)),
            birthday = Birthday(null, 12, 25),
            note = "Ligne 1\nLigne 2, avec virgule ; et point-virgule \\ et barre",
            photo = byteArrayOf(1, 2, 3, 4, 5),
        )
        val text = VCard.write(original)
        assertTrue(text.lines().all { it.removeSuffix("\r").toByteArray().size <= 75 })
        val back = VCard.parse(text).single()
        assertEquals(original.copy(photo = null), back.copy(photo = null))
        assertArrayEquals(original.photo, back.photo)
    }

    @Test
    fun pliageDesLonguesLignes() {
        val long = "é".repeat(200)
        val text = VCard.write(VCardContact(formattedName = "X", note = long))
        assertTrue(text.split("\r\n").all { it.toByteArray().size <= 75 })
        assertEquals(long, VCard.parse(text).single().note)
    }

    @Test
    fun carteVideIgnoree() {
        assertTrue(VCard.parse("BEGIN:VCARD\nVERSION:3.0\nEND:VCARD\n").isEmpty())
    }

    @Test
    fun bomUtf8() {
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "BEGIN:VCARD\nFN:Zoé\nEND:VCARD".toByteArray()
        assertEquals("Zoé", VCard.parse(bytes).single().displayName)
    }
}
