package fr.librexperia.privacy.dns

/** Datagramme UDP/IPv4 lu sur l'interface du VPN. */
class UdpPacket(
    val srcIp: ByteArray,
    val dstIp: ByteArray,
    val srcPort: Int,
    val dstPort: Int,
    val data: ByteArray,
    val payloadOffset: Int,
    val payloadLength: Int,
)

/** Lecture et écriture des paquets IPv4/UDP de l'interface TUN. Logique pure. */
object Ipv4Udp {
    private const val PROTO_UDP = 17

    fun parse(buf: ByteArray, len: Int): UdpPacket? {
        if (len < 28) return null
        val b0 = buf[0].toInt() and 0xFF
        if (b0 shr 4 != 4) return null
        val ihl = (b0 and 0x0F) * 4
        if (ihl < 20 || len < ihl + 8) return null
        val total = DnsMessage.u16(buf, 2)
        if (total > len || total < ihl + 8) return null
        if (buf[9].toInt() and 0xFF != PROTO_UDP) return null
        val frag = DnsMessage.u16(buf, 6)
        if (frag and 0x2000 != 0 || frag and 0x1FFF != 0) return null // fragments ignorés
        val udpLen = DnsMessage.u16(buf, ihl + 4)
        if (udpLen < 8 || ihl + udpLen > total) return null
        return UdpPacket(
            srcIp = buf.copyOfRange(12, 16),
            dstIp = buf.copyOfRange(16, 20),
            srcPort = DnsMessage.u16(buf, ihl),
            dstPort = DnsMessage.u16(buf, ihl + 2),
            data = buf,
            payloadOffset = ihl + 8,
            payloadLength = udpLen - 8,
        )
    }

    /** Fabrique un paquet IPv4/UDP complet, sommes de contrôle IP et UDP comprises. */
    fun build(src: ByteArray, dst: ByteArray, srcPort: Int, dstPort: Int, payload: ByteArray, payloadLen: Int = payload.size): ByteArray {
        val udpLen = 8 + payloadLen
        val total = 20 + udpLen
        val p = ByteArray(total)
        p[0] = 0x45
        DnsMessage.put16(p, 2, total)
        DnsMessage.put16(p, 6, 0x4000) // DF
        p[8] = 64
        p[9] = PROTO_UDP.toByte()
        System.arraycopy(src, 0, p, 12, 4)
        System.arraycopy(dst, 0, p, 16, 4)
        DnsMessage.put16(p, 10, checksum(p, 0, 20, 0))
        DnsMessage.put16(p, 20, srcPort)
        DnsMessage.put16(p, 22, dstPort)
        DnsMessage.put16(p, 24, udpLen)
        System.arraycopy(payload, 0, p, 28, payloadLen)
        // Pseudo-en-tête : adresses, protocole, longueur UDP.
        var pseudo = 0L
        for (i in 0 until 4 step 2) {
            pseudo += DnsMessage.u16(src, i) + DnsMessage.u16(dst, i)
        }
        pseudo += PROTO_UDP + udpLen
        var c = checksum(p, 20, udpLen, pseudo)
        if (c == 0) c = 0xFFFF
        DnsMessage.put16(p, 26, c)
        return p
    }

    /** Somme de contrôle Internet (RFC 1071) de [len] octets à partir de [off]. */
    fun checksum(b: ByteArray, off: Int, len: Int, initial: Long): Int {
        var sum = initial
        var i = off
        val end = off + len
        while (i + 1 < end) {
            sum += DnsMessage.u16(b, i)
            i += 2
        }
        if (i < end) sum += (b[i].toInt() and 0xFF) shl 8
        while (sum shr 16 != 0L) sum = (sum and 0xFFFF) + (sum shr 16)
        return (sum.inv() and 0xFFFF).toInt()
    }
}
