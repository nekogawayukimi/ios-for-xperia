package fr.librexperia.messages.mms

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PduTest {
    private fun hex(s: String): ByteArray =
        s.replace(" ", "").chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    @Test
    fun parsesNotificationIndication() {
        // m-notification-ind : type, tid « T1 », v1.2, From +33611223344/TYPE=PLMN, classe perso,
        // taille 12345, expiration relative 86400 s, adresse http://mms.op/abc
        val w = ByteArray(0).toMutableList()
        fun add(vararg b: Int) = b.forEach { w += it.toByte() }
        fun addText(s: String) { s.toByteArray().forEach { w += it }; w += 0 }
        add(0x8C, 0x82)
        add(0x98); addText("T1")
        add(0x8D, 0x92)
        val from = "+33611223344/TYPE=PLMN"
        add(0x89, from.length + 2, 0x80); addText(from)
        add(0x8A, 0x80)
        add(0x8E, 0x02, 0x30, 0x39)
        add(0x88, 0x05, 0x81, 0x03, 0x01, 0x51, 0x80)
        add(0x83); addText("http://mms.op/abc")
        val pdu = PduParser.parse(w.toByteArray())
        assertEquals(MmsMessageType.NOTIFICATION_IND, pdu.messageType)
        assertEquals("T1", pdu.transactionId)
        assertEquals("+33611223344", pdu.from)
        assertEquals("personal", pdu.messageClass)
        assertEquals(12345L, pdu.messageSize)
        assertEquals(86400L, pdu.expiry)
        assertTrue(pdu.expiryRelative)
        assertEquals("http://mms.op/abc", pdu.contentLocation)
    }

    @Test
    fun sendRequestRoundTrip() {
        val image = PduPart("image/jpeg", byteArrayOf(1, 2, 3, 4, 5), name = "image1.jpg", contentId = "image1", contentLocation = "image1.jpg")
        val text = PduPart("text/plain", "Salut, ça va ? 👋".toByteArray(), name = "text_0.txt", contentId = "text_0", contentLocation = "text_0.txt", charset = 106)
        val smil = PduComposer.smil(listOf(image), text)
        val bytes = PduComposer.sendRequest(
            transactionId = "abc123",
            recipients = listOf("06 12 34 56 78", "+33698765432"),
            parts = listOf(smil, image, text),
            subject = "Été",
            dateSeconds = 1_800_000_000L,
            deliveryReport = true,
        )
        val pdu = PduParser.parse(bytes)
        assertEquals(MmsMessageType.SEND_REQ, pdu.messageType)
        assertEquals("abc123", pdu.transactionId)
        assertEquals(listOf("0612345678", "+33698765432"), pdu.to)
        assertEquals("Été", pdu.subject)
        assertEquals(1_800_000_000L, pdu.date)
        assertEquals(true, pdu.deliveryReport)
        assertNull(pdu.from)
        assertEquals("application/vnd.wap.multipart.related", pdu.contentType)
        assertEquals("application/smil", pdu.contentTypeParams["type"])
        assertEquals("<smil>", pdu.contentTypeParams["start"])
        assertEquals(3, pdu.parts.size)
        assertTrue(pdu.parts[0].isSmil)
        assertEquals("image/jpeg", pdu.parts[1].contentType)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4, 5), pdu.parts[1].data)
        assertEquals("image1", pdu.parts[1].contentId)
        assertEquals("image1.jpg", pdu.parts[1].contentLocation)
        assertEquals("Salut, ça va ? 👋", pdu.parts[2].text)
    }

    @Test
    fun largePartUsesLongLengths() {
        val big = ByteArray(300_000) { (it % 251).toByte() }
        val part = PduPart("video/3gpp", big, name = "video.3gp", contentId = "video", contentLocation = "video.3gp")
        val bytes = PduComposer.sendRequest("t", listOf("0611111111"), listOf(part))
        val pdu = PduParser.parse(bytes)
        assertArrayEquals(big, pdu.parts.single().data)
        assertEquals("video/3gpp", pdu.parts.single().contentType)
    }

    @Test
    fun notifyResponseIsWellFormed() {
        val bytes = PduComposer.notifyResponse("T1")
        assertArrayEquals(hex("8C 83 98 54 31 00 8D 92 95 81 91 81"), bytes)
        val pdu = PduParser.parse(bytes)
        assertEquals(MmsMessageType.NOTIFYRESP_IND, pdu.messageType)
        assertEquals(MmsPdu.STATUS_RETRIEVED, pdu.status)
    }

    @Test
    fun parsesSendConfirmation() {
        val pdu = PduParser.parse(hex("8C 81 98 54 31 00 8D 92 92 80 8B 4D 31 00"))
        assertEquals(MmsMessageType.SEND_CONF, pdu.messageType)
        assertEquals(MmsPdu.RESPONSE_STATUS_OK, pdu.responseStatus)
        assertEquals("M1", pdu.messageId)
    }

    @Test
    fun parsesWellKnownPartTypesAndEncodedSubject() {
        // m-retrieve-conf avec sujet en UTF-8 codé et une partie image/jpeg (0x9E) + texte.
        val w = mutableListOf<Byte>()
        fun add(vararg b: Int) = b.forEach { w += it.toByte() }
        fun addBytes(b: ByteArray) = b.forEach { w += it }
        add(0x8C, 0x84, 0x8D, 0x92)
        add(0x85, 0x04, 0x6B, 0x49, 0xD2, 0x00)
        val subj = "Café".toByteArray()
        add(0x96, subj.size + 2, 0xEA); addBytes(subj); add(0)
        add(0x84, 0xA3) // multipart/mixed
        add(0x02)
        // Partie 1 : image/jpeg, 3 octets, sans en-tête supplémentaire
        add(0x01, 0x03, 0x9E, 0xFF, 0xD8, 0xFF)
        // Partie 2 : en-têtes de 4 octets = longueur 3, text/plain, charset=utf-8
        val txt = "ok".toByteArray()
        add(0x04, txt.size, 0x03, 0x83, 0x81, 0xEA); addBytes(txt)
        val pdu = PduParser.parse(w.toByteArray())
        assertEquals(MmsMessageType.RETRIEVE_CONF, pdu.messageType)
        assertEquals("Café", pdu.subject)
        assertEquals(1_800_000_000L, pdu.date)
        assertEquals("image/jpeg", pdu.parts[0].contentType)
        assertEquals("text/plain", pdu.parts[1].contentType)
        assertEquals("ok", pdu.parts[1].text)
    }
}
