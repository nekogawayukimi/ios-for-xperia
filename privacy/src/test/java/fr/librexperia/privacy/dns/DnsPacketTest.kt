package fr.librexperia.privacy.dns

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DnsPacketTest {

    /** Requête « A app-measurement.com » avec RD=1. */
    private fun query(name: String, type: Int, id: Int = 0x1234): ByteArray {
        val out = ArrayList<Byte>()
        fun u16(v: Int) { out += (v shr 8).toByte(); out += v.toByte() }
        u16(id); u16(0x0100); u16(1); u16(0); u16(0); u16(0)
        name.split('.').forEach { l -> out += l.length.toByte(); l.forEach { out += it.code.toByte() } }
        out += 0
        u16(type); u16(1)
        return out.toByteArray()
    }

    @Test fun litLaQuestion() {
        val q = DnsMessage.parseQuery(query("Region1.App-Measurement.com", DnsMessage.TYPE_A))
        assertNotNull(q)
        assertEquals("region1.app-measurement.com", q!!.name)
        assertEquals(DnsMessage.TYPE_A, q.type)
        assertEquals(0x1234, q.id)
    }

    @Test fun refuseLesReponsesEtMessagesTronques() {
        val r = query("a.com", 1).also { it[2] = 0x81.toByte() }
        assertNull(DnsMessage.parseQuery(r))
        val q = query("a.com", 1)
        assertNull(DnsMessage.parseQuery(q, 0, q.size - 3))
    }

    @Test fun reponseBloqueeA() {
        val raw = query("doubleclick.net", DnsMessage.TYPE_A)
        val q = DnsMessage.parseQuery(raw)!!
        val r = DnsMessage.blockedResponse(raw, 0, q)
        assertEquals(0x1234, DnsMessage.idOf(r))
        assertEquals(0x81, r[2].toInt() and 0xFF) // QR + RD
        assertEquals(0x80, r[3].toInt() and 0xFF) // RA, NOERROR
        assertEquals(1, DnsMessage.u16(r, 6)) // ANCOUNT
        val a = q.questionEnd
        assertEquals(0xC00C, DnsMessage.u16(r, a))
        assertEquals(DnsMessage.TYPE_A, DnsMessage.u16(r, a + 2))
        assertEquals(4, DnsMessage.u16(r, a + 10))
        assertArrayEquals(ByteArray(4), r.copyOfRange(a + 12, a + 16))
        assertEquals(a + 16, r.size)
    }

    @Test fun reponseBloqueeAaaaEtAutres() {
        val raw = query("doubleclick.net", DnsMessage.TYPE_AAAA)
        val q = DnsMessage.parseQuery(raw)!!
        assertEquals(q.questionEnd + 28, DnsMessage.blockedResponse(raw, 0, q).size)
        val https = query("doubleclick.net", 65)
        val qh = DnsMessage.parseQuery(https)!!
        val r = DnsMessage.blockedResponse(https, 0, qh)
        assertEquals(0, DnsMessage.u16(r, 6))
        assertEquals(qh.questionEnd, r.size)
    }

    @Test fun paquetIpv4AllerRetour() {
        val src = byteArrayOf(10, 111, 222.toByte(), 1)
        val dst = byteArrayOf(10, 111, 222.toByte(), 2)
        val dns = query("example.com", 1)
        val pkt = Ipv4Udp.build(src, dst, 40000, 53, dns)
        // Somme de contrôle IP valide : recalcul sur l'en-tête complet = 0
        assertEquals(0, Ipv4Udp.checksum(pkt, 0, 20, 0))
        val parsed = Ipv4Udp.parse(pkt, pkt.size)!!
        assertArrayEquals(src, parsed.srcIp)
        assertArrayEquals(dst, parsed.dstIp)
        assertEquals(40000, parsed.srcPort)
        assertEquals(53, parsed.dstPort)
        assertEquals(dns.size, parsed.payloadLength)
        assertEquals("example.com", DnsMessage.parseQuery(pkt, parsed.payloadOffset, parsed.payloadLength)!!.name)
        // Somme UDP valide : pseudo-en-tête + segment = 0
        var pseudo = 0L
        for (i in 0 until 4 step 2) pseudo += DnsMessage.u16(src, i) + DnsMessage.u16(dst, i)
        pseudo += 17 + 8 + dns.size
        assertEquals(0, Ipv4Udp.checksum(pkt, 20, 8 + dns.size, pseudo))
    }

    @Test fun ignoreTcpEtIpv6() {
        val pkt = Ipv4Udp.build(ByteArray(4), ByteArray(4), 1, 53, ByteArray(12))
        pkt[9] = 6
        assertNull(Ipv4Udp.parse(pkt, pkt.size))
        val v6 = ByteArray(60).also { it[0] = 0x60 }
        assertNull(Ipv4Udp.parse(v6, v6.size))
    }
}
