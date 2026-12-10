package fr.librexperia.messages.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class UtilTest {
    @Test
    fun otpCodes() {
        assertEquals("482910", OtpExtractor.extract("Votre code de vérification est 482910. Ne le communiquez pas."))
        assertEquals("123456", OtpExtractor.extract("G-123456 est votre code de validation Google."))
        assertEquals("482910", OtpExtractor.extract("BANQUE : code 482 910 pour valider votre paiement de 25,90 €"))
        assertEquals("7731", OtpExtractor.extract("Your verification code: 7731"))
        assertNull(OtpExtractor.extract("On se retrouve à 12h30 devant le restaurant ?"))
        assertNull(OtpExtractor.extract("Votre colis 4521 arrive demain"))
    }

    @Test
    fun otpIgnoresAmounts() {
        assertEquals("5521", OtpExtractor.extract("Paiement de 1200 € : saisissez le code 5521"))
    }

    @Test
    fun numbers() {
        assertTrue(PhoneNumbers.same("06 12 34 56 78", "+33612345678"))
        assertTrue(PhoneNumbers.same("0033612345678", "+33 6 12 34 56 78"))
        assertFalse(PhoneNumbers.same("0612345678", "0612345679"))
        assertEquals("06 12 34 56 78", PhoneNumbers.display("+33612345678"))
        assertEquals("06 12 34 56 78", PhoneNumbers.display("0612345678"))
        assertTrue(PhoneNumbers.isNoReply("BANQUE"))
        assertTrue(PhoneNumbers.isNoReply("36179"))
        assertFalse(PhoneNumbers.isNoReply("0612345678"))
        assertEquals("SM", PhoneNumbers.initials("Sarah Martin"))
        assertEquals("M", PhoneNumbers.initials("Maman"))
        assertEquals("", PhoneNumbers.initials("+33 6 12"))
    }

    private val zone = ZoneId.of("Europe/Paris")
    private fun ms(y: Int, mo: Int, d: Int, h: Int, mi: Int) = LocalDateTime.of(y, mo, d, h, mi).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun stamps() {
        val now = ms(2026, 12, 10, 14, 0) // jeudi
        assertEquals("08:12", TimeFormat.listStamp(ms(2026, 12, 10, 8, 12), now, zone))
        assertEquals("hier", TimeFormat.listStamp(ms(2026, 12, 9, 22, 0), now, zone))
        assertEquals("mardi", TimeFormat.listStamp(ms(2026, 12, 8, 9, 0), now, zone))
        assertEquals("12/11/2026", TimeFormat.listStamp(ms(2026, 11, 12, 9, 0), now, zone))
        assertEquals("Aujourd'hui 08:05", TimeFormat.threadHeader(ms(2026, 12, 10, 8, 5), now, zone))
        assertEquals("Hier 18:20", TimeFormat.threadHeader(ms(2026, 12, 9, 18, 20), now, zone))
        assertTrue(TimeFormat.needsHeader(ms(2026, 12, 9, 23, 50), ms(2026, 12, 10, 0, 5), zone))
        assertFalse(TimeFormat.needsHeader(ms(2026, 12, 10, 8, 5), ms(2026, 12, 10, 8, 30), zone))
        assertTrue(TimeFormat.needsHeader(ms(2026, 12, 10, 8, 5), ms(2026, 12, 10, 9, 30), zone))
    }
}
