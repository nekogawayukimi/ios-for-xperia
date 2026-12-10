package fr.librexperia.contacts.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactIndexTest {
    private fun c(id: Long, given: String, family: String, phones: List<String> = emptyList(), display: String? = null, org: String = "", emails: List<String> = emptyList()) =
        ContactSummary(
            id = id,
            lookupKey = "k$id",
            displayName = display ?: listOf(given, family).filter { it.isNotBlank() }.joinToString(" "),
            givenName = given,
            familyName = family,
            organization = org,
            phones = phones,
            emails = emails,
        )

    private val sample = listOf(
        c(1, "Sarah", "Martin", listOf("06 12 34 56 78"), emails = listOf("sarah.martin@exemple.fr")),
        c(2, "Nadia", "Bensaïd"),
        c(3, "Léa", "Dubois"),
        c(4, "", "", display = "Maman", phones = listOf("+33 6 98 76 54 32")),
        c(5, "Élodie", "Zola"),
        c(6, "", "", display = "123 Taxi"),
        c(7, "Karim", "Benali", org = "Atelier Vélo"),
    )

    @Test
    fun sectionsParNomAvecDiesEnDernier() {
        val sections = ContactIndex.sections(sample, SortOrder.LastName)
        assertEquals(listOf("B", "D", "M", "Z", "#"), sections.map { it.letter })
        assertEquals(listOf("Benali", "Bensaïd"), sections[0].contacts.map { it.familyName })
        // « Maman » sans nom de famille est classé sur son nom affiché.
        assertEquals(listOf("Maman", "Sarah Martin"), sections[2].contacts.map { it.displayName })
        assertEquals("123 Taxi", sections.last().contacts.single().displayName)
    }

    @Test
    fun sectionsParPrenomEtAccents() {
        val sections = ContactIndex.sections(sample, SortOrder.FirstName)
        // « Élodie » et « Léa » : les accents sont ignorés pour la lettre.
        assertTrue(sections.first { it.letter == "E" }.contacts.any { it.givenName == "Élodie" })
        assertTrue(sections.first { it.letter == "L" }.contacts.any { it.givenName == "Léa" })
    }

    @Test
    fun rechercheParDebutDeMotSansAccents() {
        assertEquals(listOf(2L), ContactIndex.filter(sample, "bensai").map { it.id })
        assertEquals(listOf(3L), ContactIndex.filter(sample, "lea d").map { it.id })
        assertEquals(listOf(7L), ContactIndex.filter(sample, "velo").map { it.id })
        // Pas de recherche au milieu d'un mot du nom (« ubois »), seulement dans les e-mails.
        assertTrue(ContactIndex.filter(sample, "ubois").isEmpty())
        assertEquals(listOf(1L), ContactIndex.filter(sample, "artin").map { it.id })
    }

    @Test
    fun rechercheParNumeroEtEmail() {
        assertEquals(listOf(1L), ContactIndex.filter(sample, "0612").map { it.id })
        assertEquals(listOf(4L), ContactIndex.filter(sample, "0698").map { it.id })
        assertEquals(listOf(4L), ContactIndex.filter(sample, "+33698").map { it.id })
        assertEquals(listOf(1L), ContactIndex.filter(sample, "exemple.fr").map { it.id })
    }

    @Test
    fun rechercheVideRendTout() {
        assertEquals(sample.size, ContactIndex.filter(sample, "  ").size)
    }

    @Test
    fun doublonsParNomOuNumero() {
        val list = listOf(
            c(1, "Sarah", "Martin", listOf("06 12 34 56 78")),
            c(2, "sarah", "MARTIN"),
            c(3, "S.", "M.", listOf("+33612345678")),
            c(4, "Léa", "Dubois", listOf("01 02 03 04 05")),
            c(5, "Lea", "Dubois"),
            c(6, "Paul", "Durand", listOf("07 00 00 00 01")),
        )
        val groups = ContactIndex.duplicateGroups(list)
        assertEquals(2, groups.size)
        assertEquals(setOf(4L, 5L), groups[0].map { it.id }.toSet())
        assertEquals(setOf(1L, 2L, 3L), groups[1].map { it.id }.toSet())
    }

    @Test
    fun numerosEquivalents() {
        assertTrue(ContactText.samePhone("06 12 34 56 78", "+33 6 12 34 56 78"))
        assertTrue(ContactText.samePhone("0033612345678", "0612345678"))
        assertFalse(ContactText.samePhone("0612345678", "0612345679"))
        assertEquals("0612345678", ContactText.normalizePhone("+33 (0)6 12 34 56 78".replace("(0)", "")))
    }

    @Test
    fun initiales() {
        assertEquals("SM", ContactText.initials("Sarah", "Martin", "Sarah Martin"))
        assertEquals("M", ContactText.initials("", "", "Maman"))
        assertEquals("AV", ContactText.initials("", "", "Atelier du Vélo"))
        assertEquals("É", ContactText.initials("élodie", "", "élodie"))
        assertEquals("", ContactText.initials("", "", ""))
    }

    @Test
    fun ordreAffichage() {
        val s = sample[0]
        assertEquals("Sarah" to "Martin", ContactIndex.displayParts(s, DisplayOrder.FirstLast))
        assertEquals("Martin" to "Sarah", ContactIndex.displayParts(s, DisplayOrder.LastFirst))
        assertEquals("Maman" to "", ContactIndex.displayParts(sample[3], DisplayOrder.FirstLast))
    }

    @Test
    fun anniversaires() {
        assertEquals(Birthday(1990, 3, 14), Birthday.parse("1990-03-14"))
        assertEquals(Birthday(1990, 3, 14), Birthday.parse("19900314"))
        assertEquals(Birthday(null, 3, 14), Birthday.parse("--03-14"))
        assertEquals(Birthday(null, 3, 14), Birthday.parse("--0314"))
        assertEquals(Birthday(1990, 3, 14), Birthday.parse("1990-03-14T00:00:00Z"))
        assertEquals(Birthday(1990, 3, 14), Birthday.parse("14/03/1990"))
        assertNull(Birthday.parse("bientôt"))
        assertNull(Birthday.parse("2020-13-01"))
        assertEquals("--03-14", Birthday(null, 3, 14).toStorage())
        assertEquals("1990-03-14", Birthday(1990, 3, 14).toStorage())
        assertEquals("14 mars", Birthday(null, 3, 14).display())
        assertEquals("1 août 2001", Birthday(2001, 8, 1).display())
    }

    @Test
    fun adresseSurUneLigne() {
        val a = AddressField(street = "12 rue des Lilas", postcode = "75011", city = "Paris")
        assertEquals("12 rue des Lilas, 75011 Paris", a.oneLine())
        assertTrue(AddressField().isBlank)
    }
}
