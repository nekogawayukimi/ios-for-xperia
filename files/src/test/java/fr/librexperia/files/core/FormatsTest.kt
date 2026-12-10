package fr.librexperia.files.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class FormatsTest {
    @Test fun sizes() {
        assertEquals("0 octet", Formats.size(0))
        assertEquals("512 octets", Formats.size(512))
        assertEquals("86 Ko", Formats.size(86_000))
        assertEquals("820 Ko", Formats.size(820_400))
        assertEquals("1,2 Mo", Formats.size(1_200_000))
        assertEquals("3,4 Mo", Formats.size(3_420_000))
        assertEquals("48 Mo", Formats.size(48_100_000))
        assertEquals("41 Go", Formats.size(41_000_000_000))
        assertEquals("2 Go", Formats.size(1_999_999_999))
        assertEquals("1 Mo", Formats.size(999_999))
    }

    @Test fun counts() {
        assertEquals("0 élément", Formats.itemCount(0))
        assertEquals("1 élément", Formats.itemCount(1))
        assertEquals("8 éléments", Formats.itemCount(8))
    }

    @Test fun relativeDates() {
        val zone = ZoneId.of("Europe/Paris")
        val today = LocalDate.of(2026, 12, 10) // jeudi
        fun at(d: LocalDate, h: Int, m: Int) = d.atTime(h, m).atZone(zone).toInstant().toEpochMilli()
        assertEquals("12:02", Formats.relative(at(today, 12, 2), today, zone))
        assertEquals("hier", Formats.relative(at(today.minusDays(1), 9, 0), today, zone))
        assertEquals("mardi", Formats.relative(at(today.minusDays(2), 9, 0), today, zone))
        assertEquals(Formats.Period.Week, Formats.period(at(today.minusDays(3), 9, 0), today, zone))
        assertEquals(Formats.Period.Older, Formats.period(at(today.minusDays(90), 9, 0), today, zone))
    }

    @Test fun uniqueNames() {
        assertEquals("Contrat.pdf", Names.unique("Contrat.pdf", setOf("Autre.pdf")))
        assertEquals("Contrat 2.pdf", Names.unique("Contrat.pdf", setOf("contrat.PDF")))
        assertEquals("Contrat 3.pdf", Names.unique("Contrat 2.pdf", setOf("Contrat 2.pdf")))
        assertEquals("Nouveau dossier 2", Names.unique("Nouveau dossier", setOf("Nouveau dossier")))
        assertEquals(".profile 2", Names.unique(".profile", setOf(".profile")))
    }

    @Test fun validation() {
        assertNull(Names.validate("Facture EDF.pdf"))
        assertNotNull(Names.validate(""))
        assertNotNull(Names.validate("a/b"))
        assertNotNull(Names.validate(".."))
    }

    @Test fun kinds() {
        assertEquals(FileKind.Pdf, FileKind.of("Contrat.PDF"))
        assertEquals(FileKind.Apk, FileKind.of("Libre-1.0.apk"))
        assertEquals(FileKind.Other, FileKind.of("Makefile"))
        assertEquals("", FileKind.extensionOf(".profile"))
    }
}
