package fr.librexperia.privacy.dns

/**
 * Cache des réponses DNS autorisées, respectant leur durée de vie (TTL, plafonnée à 1 h).
 * Évite un aller-retour réseau pour les domaines demandés en boucle par les apps.
 * Logique pure, testée en JVM ; l'heure est passée en paramètre.
 */
class DnsCache(private val maxEntries: Int = 2000) {
    private class Entry(val response: ByteArray, val expiresAt: Long)

    private val map = object : LinkedHashMap<String, Entry>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>?) = size > maxEntries
    }

    /** Réponse en cache pour cette requête, avec l'identifiant et la question de la requête. */
    fun get(query: ByteArray, off: Int, q: DnsQuestion, now: Long): ByteArray? {
        val e = synchronized(map) {
            val k = key(q)
            val hit = map[k] ?: return null
            if (hit.expiresAt <= now) {
                map.remove(k)
                return null
            }
            hit
        }
        if (e.response.size < q.questionEnd) return null
        val out = e.response.copyOf()
        // Identifiant et question (casse comprise) recopiés de la requête.
        System.arraycopy(query, off, out, 0, 2)
        System.arraycopy(query, off + 12, out, 12, q.questionEnd - 12)
        return out
    }

    fun put(q: DnsQuestion, response: ByteArray, now: Long) {
        val ttl = cacheableTtl(response, q) ?: return
        synchronized(map) { map[key(q)] = Entry(response.copyOf(), now + ttl * 1000L) }
    }

    fun clear() = synchronized(map) { map.clear() }

    val size: Int get() = synchronized(map) { map.size }

    private fun key(q: DnsQuestion) = q.type.toString() + ":" + q.name

    companion object {
        private const val MAX_TTL = 3600L
        private const val MIN_TTL = 5L

        /**
         * TTL à utiliser si la réponse peut être mise en cache : réponse NOERROR non tronquée,
         * au moins un enregistrement, même question que la requête. Sinon null.
         */
        fun cacheableTtl(r: ByteArray, q: DnsQuestion): Long? {
            if (r.size < 12 || r.size < q.questionEnd) return null
            val flags = DnsMessage.u16(r, 2)
            if (flags and 0x8000 == 0) return null // pas une réponse
            if (flags and 0x0200 != 0) return null // tronquée
            if (flags and 0x000F != 0) return null // erreur
            if (DnsMessage.u16(r, 4) != 1) return null
            val an = DnsMessage.u16(r, 6)
            if (an == 0) return null
            var p = q.questionEnd
            var min = Long.MAX_VALUE
            repeat(an) {
                p = skipName(r, p) ?: return null
                if (p + 10 > r.size) return null
                val ttl = ((DnsMessage.u16(r, p + 4).toLong() shl 16) or DnsMessage.u16(r, p + 6).toLong())
                val rdLen = DnsMessage.u16(r, p + 8)
                p += 10 + rdLen
                if (p > r.size) return null
                if (ttl < min) min = ttl
            }
            if (min < MIN_TTL) return null
            return minOf(min, MAX_TTL)
        }

        /** Saute un nom (étiquettes et/ou pointeur de compression) ; position suivante ou null. */
        internal fun skipName(b: ByteArray, start: Int): Int? {
            var p = start
            var guard = 0
            while (p < b.size && guard++ < 128) {
                val l = b[p].toInt() and 0xFF
                when {
                    l == 0 -> return p + 1
                    l and 0xC0 == 0xC0 -> return if (p + 2 <= b.size) p + 2 else null
                    l and 0xC0 != 0 -> return null
                    else -> p += 1 + l
                }
            }
            return null
        }
    }
}
