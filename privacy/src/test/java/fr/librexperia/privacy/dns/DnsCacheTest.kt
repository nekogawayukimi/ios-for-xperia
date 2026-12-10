package fr.librexperia.privacy.dns

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DnsCacheTest {

    private fun query(name: String, type: Int, id: Int): ByteArray {
        val out = ArrayList<Byte>()
        fun u16(v: Int) { out += (v shr 8).toByte(); out += v.toByte() }
        u16(id); u16(0x0100); u16(1); u16(0); u16(0); u16(0)
        name.split('.').forEach { l -> out += l.length.toByte(); l.forEach { out += it.code.toByte() } }
        out += 0
        u16(type); u16(1)
        return out.toByteArray()
    }

    /** Réponse : la question puis [ttls].size enregistrements A (nom compressé). */
    private fun response(query: ByteArray, q: DnsQuestion, ttls: List<Long>, rcode: Int = 0, tc: Boolean = false): ByteArray {
        val out = query.copyOf(q.questionEnd).toMutableList()
        out[2] = (0x81 or if (tc) 0x02 else 0).toByte()
        out[3] = (0x80 or rcode).toByte()
        out[6] = (ttls.size shr 8).toByte(); out[7] = ttls.size.toByte()
        for (t in ttls) {
            listOf(0xC0, 0x0C, 0, 1, 0, 1).forEach { out += it.toByte() }
            out += (t shr 24).toByte(); out += (t shr 16).toByte(); out += (t shr 8).toByte(); out += t.toByte()
            listOf(0, 4, 93, 184, 216, 34).forEach { out += it.toByte() }
        }
        return out.toByteArray()
    }

    @Test fun ttlMinimalEtPlafond() {
        val raw = query("exemple.com", 1, 7)
        val q = DnsMessage.parseQuery(raw)!!
        assertEquals(120L, DnsCache.cacheableTtl(response(raw, q, listOf(300, 120)), q))
        assertEquals(3600L, DnsCache.cacheableTtl(response(raw, q, listOf(86400)), q))
        assertNull(DnsCache.cacheableTtl(response(raw, q, listOf(2)), q))
        assertNull(DnsCache.cacheableTtl(response(raw, q, emptyList()), q))
        assertNull(DnsCache.cacheableTtl(response(raw, q, listOf(300), rcode = 3), q))
        assertNull(DnsCache.cacheableTtl(response(raw, q, listOf(300), tc = true), q))
        val truncated = response(raw, q, listOf(300)).let { it.copyOf(it.size - 3) }
        assertNull(DnsCache.cacheableTtl(truncated, q))
    }

    @Test fun reponseEnCacheAvecIdentifiantDeLaRequete() {
        val cache = DnsCache()
        val first = query("exemple.com", 1, 0x1111)
        val q1 = DnsMessage.parseQuery(first)!!
        val resp = response(first, q1, listOf(60))
        cache.put(q1, resp, now = 1_000)

        val second = query("EXEMPLE.com", 1, 0x2222)
        val q2 = DnsMessage.parseQuery(second)!!
        val hit = cache.get(second, 0, q2, now = 30_000)
        assertNotNull(hit)
        assertEquals(0x2222, DnsMessage.idOf(hit!!))
        assertArrayEquals(second.copyOfRange(12, q2.questionEnd), hit.copyOfRange(12, q2.questionEnd))
        assertEquals(resp.size, hit.size)

        // Expiré après 60 s, et autre type absent.
        assertNull(cache.get(second, 0, q2, now = 61_001))
        val aaaa = query("exemple.com", 28, 3)
        assertNull(cache.get(aaaa, 0, DnsMessage.parseQuery(aaaa)!!, now = 2_000))
    }

    @Test fun tailleBornee() {
        val cache = DnsCache(maxEntries = 2)
        listOf("a.com", "b.com", "c.com").forEach { n ->
            val raw = query(n, 1, 1)
            val q = DnsMessage.parseQuery(raw)!!
            cache.put(q, response(raw, q, listOf(60)), 0)
        }
        assertEquals(2, cache.size)
        val a = query("a.com", 1, 1)
        assertNull(cache.get(a, 0, DnsMessage.parseQuery(a)!!, 1))
    }

    @Test fun sautDeNom() {
        val b = byteArrayOf(3, 'a'.code.toByte(), 'b'.code.toByte(), 'c'.code.toByte(), 0, 0xC0.toByte(), 0x0C)
        assertEquals(5, DnsCache.skipName(b, 0))
        assertEquals(7, DnsCache.skipName(b, 5))
        assertNull(DnsCache.skipName(byteArrayOf(5, 1), 0))
    }
}
