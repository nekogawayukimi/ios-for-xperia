package fr.librexperia.privacy.dns

/** Question DNS lue dans une requête. [questionEnd] : fin de la section question dans le message. */
data class DnsQuestion(val id: Int, val name: String, val type: Int, val questionEnd: Int)

/** Lecture des requêtes DNS et fabrication des réponses « bloqué » (RFC 1035). Logique pure. */
object DnsMessage {
    const val TYPE_A = 1
    const val TYPE_AAAA = 28
    private const val HEADER = 12
    private const val BLOCKED_TTL = 60

    /** Lit la première question d'une requête standard ; null si le message n'en est pas une. */
    fun parseQuery(msg: ByteArray, off: Int = 0, len: Int = msg.size - off): DnsQuestion? {
        if (len < HEADER + 5) return null
        val flags = u16(msg, off + 2)
        val isResponse = flags and 0x8000 != 0
        val opcode = (flags shr 11) and 0xF
        if (isResponse || opcode != 0) return null
        if (u16(msg, off + 4) < 1) return null
        val end = off + len
        var p = off + HEADER
        val name = StringBuilder()
        while (true) {
            if (p >= end) return null
            val l = msg[p].toInt() and 0xFF
            p++
            if (l == 0) break
            if (l and 0xC0 != 0) return null // pas de compression dans une question
            if (p + l > end || name.length + l > 253) return null
            if (name.isNotEmpty()) name.append('.')
            for (i in 0 until l) {
                val c = msg[p + i].toInt() and 0xFF
                name.append(if (c in 0x41..0x5A) (c + 32).toChar() else c.toChar())
            }
            p += l
        }
        if (p + 4 > end) return null
        val type = u16(msg, p)
        return DnsQuestion(u16(msg, off), name.toString(), type, p + 4 - off)
    }

    /**
     * Réponse à une requête bloquée : 0.0.0.0 (A) ou :: (AAAA), réponse vide sinon.
     * La connexion échoue aussitôt, sans attente ni nouvel essai.
     */
    fun blockedResponse(query: ByteArray, off: Int, q: DnsQuestion): ByteArray {
        val addrLen = when (q.type) {
            TYPE_A -> 4
            TYPE_AAAA -> 16
            else -> 0
        }
        val answerLen = if (addrLen > 0) 12 + addrLen else 0
        val out = ByteArray(q.questionEnd + answerLen)
        System.arraycopy(query, off, out, 0, q.questionEnd)
        val rd = query[off + 2].toInt() and 0x01
        out[2] = (0x80 or rd).toByte() // QR=1, opcode 0, AA=0, TC=0, RD copié
        out[3] = 0x80.toByte() // RA=1, RCODE=0
        put16(out, 4, 1)
        put16(out, 6, if (addrLen > 0) 1 else 0)
        put16(out, 8, 0)
        put16(out, 10, 0)
        if (addrLen > 0) {
            var p = q.questionEnd
            put16(out, p, 0xC00C); p += 2 // pointeur vers le nom de la question
            put16(out, p, q.type); p += 2
            put16(out, p, 1); p += 2 // classe IN
            put16(out, p, 0); put16(out, p + 2, BLOCKED_TTL); p += 4
            put16(out, p, addrLen) // adresse nulle déjà à 0
        }
        return out
    }

    /** Identifiant de transaction d'une réponse (pour l'apparier à la requête). */
    fun idOf(msg: ByteArray, off: Int = 0): Int = u16(msg, off)

    internal fun u16(b: ByteArray, i: Int) = ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF)
    internal fun put16(b: ByteArray, i: Int, v: Int) {
        b[i] = (v shr 8).toByte(); b[i + 1] = v.toByte()
    }
}
