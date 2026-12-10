package fr.librexperia.messages.mms

import java.io.ByteArrayOutputStream
import java.nio.charset.Charset

/**
 * Codage et décodage des PDU MMS (OMA MMS Encapsulation 1.2, en-têtes binaires WSP).
 *
 * Android ne publie pas son analyseur (classes cachées de com.google.android.mms) : cette
 * implémentation couvre ce dont une app SMS a besoin : avis de MMS (m-notification-ind),
 * MMS reçu (m-retrieve-conf), envoi (m-send-req), confirmation (m-send-conf) et réponse
 * d'avis (m-notifyresp-ind). Code pur Kotlin, testé sur la JVM.
 */
object MmsMessageType {
    const val SEND_REQ = 0x80
    const val SEND_CONF = 0x81
    const val NOTIFICATION_IND = 0x82
    const val NOTIFYRESP_IND = 0x83
    const val RETRIEVE_CONF = 0x84
    const val ACKNOWLEDGE_IND = 0x85
    const val DELIVERY_IND = 0x86
}

class PduException(message: String) : Exception(message)

class PduPart(
    val contentType: String,
    val data: ByteArray,
    val name: String? = null,
    val contentId: String? = null,
    val contentLocation: String? = null,
    /** Jeu de caractères IANA (MIBenum), 106 = UTF-8. */
    val charset: Int? = null,
) {
    val isText: Boolean get() = contentType.equals("text/plain", ignoreCase = true)
    val isSmil: Boolean get() = contentType.equals("application/smil", ignoreCase = true)
    val text: String get() = String(data, MmsCharsets.forMib(charset ?: 106))
    val fileName: String? get() = name ?: contentLocation
}

data class MmsPdu(
    val messageType: Int,
    val transactionId: String? = null,
    val mmsVersion: Int = MMS_VERSION_1_2,
    val from: String? = null,
    val to: List<String> = emptyList(),
    val cc: List<String> = emptyList(),
    val subject: String? = null,
    /** Secondes depuis l'époque Unix. */
    val date: Long? = null,
    val messageId: String? = null,
    val contentLocation: String? = null,
    val messageSize: Long? = null,
    /** Expiration en secondes (relative si [expiryRelative]). */
    val expiry: Long? = null,
    val expiryRelative: Boolean = true,
    val messageClass: String? = null,
    val status: Int? = null,
    val responseStatus: Int? = null,
    val responseText: String? = null,
    val retrieveStatus: Int? = null,
    val deliveryReport: Boolean? = null,
    val readReport: Boolean? = null,
    val contentType: String? = null,
    val contentTypeParams: Map<String, String> = emptyMap(),
    val parts: List<PduPart> = emptyList(),
) {
    companion object {
        const val MMS_VERSION_1_2 = 0x12
        const val RESPONSE_STATUS_OK = 0x80
        const val STATUS_RETRIEVED = 0x81
        const val STATUS_DEFERRED = 0x83
    }
}

internal object MmsCharsets {
    const val UTF8 = 106

    fun forMib(mib: Int): Charset = runCatching {
        when (mib) {
            0, 106 -> kotlin.text.Charsets.UTF_8
            3 -> kotlin.text.Charsets.US_ASCII
            4 -> kotlin.text.Charsets.ISO_8859_1
            1000 -> kotlin.text.Charsets.UTF_16BE
            1013 -> kotlin.text.Charsets.UTF_16BE
            1014 -> kotlin.text.Charsets.UTF_16LE
            1015 -> kotlin.text.Charsets.UTF_16
            17 -> Charset.forName("Shift_JIS")
            2026 -> Charset.forName("Big5")
            113 -> Charset.forName("GBK")
            else -> kotlin.text.Charsets.UTF_8
        }
    }.getOrDefault(kotlin.text.Charsets.UTF_8)
}

/** Types de contenu codés sur un octet (WSP, table 40). */
internal object WellKnownTypes {
    private val TYPES = arrayOf(
        "*/*", "text/*", "text/html", "text/plain", "text/x-hdml", "text/x-ttml", "text/x-vCalendar",
        "text/x-vCard", "text/vnd.wap.wml", "text/vnd.wap.wmlscript", "text/vnd.wap.wta-event",
        "multipart/*", "multipart/mixed", "multipart/form-data", "multipart/byterantes", "multipart/alternative",
        "application/*", "application/java-vm", "application/x-www-form-urlencoded", "application/x-hdmlc",
        "application/vnd.wap.wmlc", "application/vnd.wap.wmlscriptc", "application/vnd.wap.wta-eventc",
        "application/vnd.wap.uaprof", "application/vnd.wap.wtls-ca-certificate",
        "application/vnd.wap.wtls-user-certificate", "application/x-x509-ca-cert", "application/x-x509-user-cert",
        "image/*", "image/gif", "image/jpeg", "image/tiff", "image/png", "image/vnd.wap.wbmp",
        "application/vnd.wap.multipart.*", "application/vnd.wap.multipart.mixed",
        "application/vnd.wap.multipart.form-data", "application/vnd.wap.multipart.byteranges",
        "application/vnd.wap.multipart.alternative", "application/xml", "text/xml", "application/vnd.wap.wbxml",
        "application/x-x968-cross-cert", "application/x-x968-ca-cert", "application/x-x968-user-cert",
        "text/vnd.wap.si", "application/vnd.wap.sic", "text/vnd.wap.sl", "application/vnd.wap.slc",
        "text/vnd.wap.co", "application/vnd.wap.coc", "application/vnd.wap.multipart.related",
        "application/vnd.wap.sia", "text/vnd.wap.connectivity-xml", "application/vnd.wap.connectivity-wbxml",
        "application/pkcs7-mime", "application/vnd.wap.hashed-certificate", "application/vnd.wap.signed-certificate",
        "application/vnd.wap.cert-response", "application/xhtml+xml", "application/wml+xml", "text/css",
        "application/vnd.wap.mms-message", "application/vnd.wap.rollover-certificate",
        "application/vnd.wap.locc+wbxml", "application/vnd.wap.loc+xml", "application/vnd.syncml.dm+wbxml",
        "application/vnd.syncml.dm+xml", "application/vnd.syncml.notification", "application/vnd.wap.xhtml+xml",
        "application/vnd.wv.csp.cir", "application/vnd.oma.dd+xml", "application/vnd.oma.drm.message",
        "application/vnd.oma.drm.content", "application/vnd.oma.drm.rights+xml",
        "application/vnd.oma.drm.rights+wbxml",
    )

    const val MULTIPART_MIXED = 0x23
    const val MULTIPART_RELATED = 0x33

    fun name(code: Int): String = TYPES.getOrNull(code) ?: "application/octet-stream"
}

/** Lecteur d'octets WSP/MMS. */
internal class PduReader(private val b: ByteArray, var pos: Int = 0, private val end: Int = b.size) {
    fun hasMore() = pos < end

    fun peek(): Int {
        if (pos >= end) throw PduException("Fin de PDU inattendue")
        return b[pos].toInt() and 0xFF
    }

    fun u8(): Int = peek().also { pos++ }

    fun uintvar(): Long {
        var r = 0L
        repeat(5) {
            val x = u8()
            r = (r shl 7) or (x and 0x7F).toLong()
            if (x and 0x80 == 0) return r
        }
        throw PduException("uintvar trop long")
    }

    fun valueLength(): Int {
        val x = u8()
        return when {
            x <= 30 -> x
            x == 31 -> uintvar().toInt()
            else -> throw PduException("Longueur invalide $x")
        }.also { if (it < 0 || pos + it > end) throw PduException("Longueur hors limites") }
    }

    /** Text-string ou Quoted-string terminée par un octet nul. */
    fun textString(charset: Charset = kotlin.text.Charsets.UTF_8): String {
        if (pos < end && (peek() == 0x7F || peek() == 0x22)) pos++
        val start = pos
        while (pos < end && b[pos].toInt() != 0) pos++
        val s = String(b, start, pos - start, charset)
        if (pos < end) pos++ // octet nul
        return s
    }

    fun longInt(): Long {
        val n = u8()
        if (n > 8) throw PduException("Entier long de $n octets")
        var r = 0L
        repeat(n) { r = (r shl 8) or u8().toLong() }
        return r
    }

    /** Short-integer ou Long-integer. */
    fun integerValue(): Long {
        val x = peek()
        return if (x >= 0x80) {
            pos++
            (x and 0x7F).toLong()
        } else {
            longInt()
        }
    }

    /** Encoded-string-value : texte simple ou longueur + jeu de caractères + texte. */
    fun encodedString(): String {
        if (peek() >= 0x20) return textString()
        val len = valueLength()
        val stop = pos + len
        val mib = integerValue().toInt()
        val sub = PduReader(b, pos, stop)
        val s = sub.textString(MmsCharsets.forMib(mib))
        pos = stop
        return s
    }

    /** Saute une valeur d'en-tête de forme inconnue. */
    fun skipValue() {
        val x = peek()
        when {
            x <= 30 -> { pos++; pos += x }
            x == 31 -> { pos++; val l = uintvar().toInt(); pos += l }
            x < 0x80 -> textString()
            else -> pos++
        }
        if (pos > end) throw PduException("Valeur hors limites")
    }

    fun bytes(n: Int): ByteArray {
        if (n < 0 || pos + n > end) throw PduException("Données hors limites")
        return b.copyOfRange(pos, pos + n).also { pos += n }
    }

    /** Content-type-value : type et paramètres (en minuscules). */
    fun contentType(): Pair<String, Map<String, String>> {
        val x = peek()
        if (x >= 0x80) { pos++; return WellKnownTypes.name(x and 0x7F) to emptyMap() }
        if (x >= 0x20) return textString() to emptyMap()
        val len = valueLength()
        val stop = pos + len
        val first = peek()
        val media = when {
            first >= 0x80 -> WellKnownTypes.name(u8() and 0x7F)
            first <= 30 -> WellKnownTypes.name(longInt().toInt())
            else -> textString()
        }
        val params = parameters(stop)
        pos = stop
        return media to params
    }

    private fun parameters(stop: Int): Map<String, String> {
        val params = mutableMapOf<String, String>()
        while (pos < stop) {
            val x = peek()
            if (x >= 0x80) {
                pos++
                when (x and 0x7F) {
                    0x01 -> params["charset"] = integerValue().toString()
                    0x03 -> params["type"] = WellKnownTypes.name(integerValue().toInt())
                    0x09 -> params["type"] = if (peek() >= 0x80) WellKnownTypes.name(u8() and 0x7F) else textString()
                    0x0A, 0x19 -> params["start"] = textString()
                    0x05, 0x17 -> params["name"] = textString()
                    0x06, 0x18 -> params["filename"] = textString()
                    else -> skipValue()
                }
            } else if (x >= 0x20) {
                val name = textString().lowercase()
                val v = peek()
                params[name] = when {
                    v == 0 -> { pos++; "" }
                    v >= 0x80 || v <= 30 -> integerValue().toString()
                    else -> textString()
                }
            } else {
                longInt()
                skipValue()
            }
        }
        return params
    }
}

/** Écriture d'octets WSP/MMS. */
internal class PduWriter {
    private val out = ByteArrayOutputStream()
    val size: Int get() = out.size()

    fun u8(x: Int) = out.write(x and 0xFF)
    fun shortInt(v: Int) = u8(v or 0x80)
    fun bytes(b: ByteArray) = out.write(b)
    fun write(w: PduWriter) = out.write(w.toByteArray())
    fun toByteArray(): ByteArray = out.toByteArray()

    fun uintvar(value: Long) {
        var v = value
        val tmp = ArrayList<Int>()
        tmp.add((v and 0x7F).toInt())
        v = v ushr 7
        while (v > 0) {
            tmp.add(((v and 0x7F) or 0x80).toInt())
            v = v ushr 7
        }
        for (i in tmp.indices.reversed()) u8(tmp[i])
    }

    fun valueLength(n: Int) {
        if (n < 31) u8(n) else { u8(31); uintvar(n.toLong()) }
    }

    fun text(s: String) {
        val b = s.toByteArray(kotlin.text.Charsets.UTF_8)
        if (b.isNotEmpty() && (b[0].toInt() and 0xFF) >= 0x80) u8(0x7F)
        bytes(b)
        u8(0)
    }

    fun quoted(s: String) {
        u8(0x22)
        bytes(s.toByteArray(kotlin.text.Charsets.UTF_8))
        u8(0)
    }

    fun longInt(value: Long) {
        var v = value
        val tmp = ArrayList<Int>()
        do {
            tmp.add((v and 0xFF).toInt())
            v = v ushr 8
        } while (v > 0)
        u8(tmp.size)
        for (i in tmp.indices.reversed()) u8(tmp[i])
    }

    fun encodedString(s: String) {
        if (s.all { it.code in 0x20..0x7E }) { text(s); return }
        val inner = PduWriter()
        inner.shortInt(MmsCharsets.UTF8)
        inner.text(s)
        valueLength(inner.size)
        write(inner)
    }
}

object PduParser {
    fun parse(bytes: ByteArray): MmsPdu {
        val r = PduReader(bytes)
        var type = -1
        var tid: String? = null
        var version = MmsPdu.MMS_VERSION_1_2
        var from: String? = null
        val to = mutableListOf<String>()
        val cc = mutableListOf<String>()
        var subject: String? = null
        var date: Long? = null
        var messageId: String? = null
        var location: String? = null
        var size: Long? = null
        var expiry: Long? = null
        var expiryRelative = true
        var messageClass: String? = null
        var status: Int? = null
        var responseStatus: Int? = null
        var responseText: String? = null
        var retrieveStatus: Int? = null
        var deliveryReport: Boolean? = null
        var readReport: Boolean? = null
        var contentType: String? = null
        var params: Map<String, String> = emptyMap()
        var parts: List<PduPart> = emptyList()

        while (r.hasMore()) {
            val h = r.peek()
            if (h < 0x80) {
                // En-tête d'application : nom et valeur en texte.
                r.textString(); r.textString()
                continue
            }
            r.pos++
            when (h and 0x7F) {
                0x0C -> type = r.u8()
                0x18 -> tid = r.textString()
                0x0D -> version = r.integerValue().toInt()
                0x09 -> {
                    val len = r.valueLength()
                    val stop = r.pos + len
                    val token = r.u8()
                    if (token == 0x80 && r.pos < stop) from = cleanAddress(r.encodedString())
                    r.pos = stop
                }
                0x17 -> to += cleanAddress(r.encodedString())
                0x02 -> cc += cleanAddress(r.encodedString())
                0x01 -> r.encodedString()
                0x16 -> subject = r.encodedString()
                0x05 -> date = r.longInt()
                0x0B -> messageId = r.textString()
                0x03 -> location = r.textString()
                0x0E -> size = r.longInt()
                0x08 -> {
                    val len = r.valueLength()
                    val stop = r.pos + len
                    val token = r.u8()
                    expiryRelative = token != 0x80
                    expiry = if (expiryRelative) r.integerValue() else r.longInt()
                    r.pos = stop
                }
                0x0A -> messageClass = if (r.peek() >= 0x80) {
                    when (r.u8()) { 0x80 -> "personal"; 0x81 -> "advertisement"; 0x82 -> "informational"; else -> "auto" }
                } else r.textString()
                0x15 -> status = r.u8()
                0x12 -> responseStatus = r.u8()
                0x13 -> responseText = r.encodedString()
                0x19 -> retrieveStatus = r.u8()
                0x06 -> deliveryReport = r.u8() == 0x80
                0x10 -> readReport = r.u8() == 0x80
                0x04 -> {
                    val (ct, p) = r.contentType()
                    contentType = ct
                    params = p
                    parts = if (ct.contains("multipart", ignoreCase = true)) {
                        multipart(r)
                    } else {
                        listOf(PduPart(ct, r.bytes(bytes.size - r.pos), charset = p["charset"]?.toIntOrNull()))
                    }
                    break
                }
                else -> r.skipValue()
            }
        }
        if (type < 0) throw PduException("Type de message absent")
        return MmsPdu(
            messageType = type, transactionId = tid, mmsVersion = version, from = from, to = to, cc = cc,
            subject = subject, date = date, messageId = messageId, contentLocation = location, messageSize = size,
            expiry = expiry, expiryRelative = expiryRelative, messageClass = messageClass, status = status,
            responseStatus = responseStatus, responseText = responseText, retrieveStatus = retrieveStatus,
            deliveryReport = deliveryReport, readReport = readReport, contentType = contentType,
            contentTypeParams = params, parts = parts,
        )
    }

    private fun multipart(r: PduReader): List<PduPart> {
        if (!r.hasMore()) return emptyList()
        val count = r.uintvar().toInt()
        val parts = ArrayList<PduPart>(count)
        repeat(count) {
            val headersLen = r.uintvar().toInt()
            val dataLen = r.uintvar().toInt()
            val hEnd = r.pos + headersLen
            val (ct, params) = r.contentType()
            var name = params["name"] ?: params["filename"]
            var cid: String? = null
            var location: String? = null
            while (r.pos < hEnd) {
                val x = r.peek()
                if (x >= 0x80) {
                    r.pos++
                    when (x and 0x7F) {
                        0x0E -> location = r.textString()
                        0x40 -> cid = r.textString().trim('<', '>')
                        0x2E, 0x45 -> {
                            val len = r.valueLength()
                            val stop = r.pos + len
                            if (r.pos < stop) {
                                if (r.peek() >= 0x80) r.pos++ else r.textString()
                                while (r.pos < stop) {
                                    val p = r.peek()
                                    if (p >= 0x80) {
                                        r.pos++
                                        when (p and 0x7F) {
                                            0x05, 0x06, 0x17, 0x18 -> name = name ?: r.textString()
                                            else -> r.skipValue()
                                        }
                                    } else if (p >= 0x20) {
                                        val n = r.textString().lowercase()
                                        val v = r.textString()
                                        if (n == "filename" || n == "name") name = name ?: v
                                    } else {
                                        r.skipValue()
                                    }
                                }
                            }
                            r.pos = stop
                        }
                        else -> r.skipValue()
                    }
                } else {
                    val n = r.textString()
                    val v = r.textString()
                    when (n.lowercase()) {
                        "content-id" -> cid = v.trim('<', '>')
                        "content-location" -> location = v
                    }
                }
            }
            r.pos = hEnd
            val data = r.bytes(dataLen)
            parts += PduPart(ct, data, name, cid, location, params["charset"]?.toIntOrNull())
        }
        return parts
    }

    /** « +33612345678/TYPE=PLMN » → « +33612345678 ». */
    fun cleanAddress(raw: String): String = raw.substringBefore("/TYPE=").trim()
}

object PduComposer {
    /** m-send-req multipart/related avec une présentation SMIL. */
    fun sendRequest(
        transactionId: String,
        recipients: List<String>,
        parts: List<PduPart>,
        subject: String? = null,
        dateSeconds: Long? = null,
        deliveryReport: Boolean = false,
        expirySeconds: Long = 7 * 24 * 3600L,
    ): ByteArray {
        val w = PduWriter()
        w.u8(0x8C); w.shortInt(MmsMessageType.SEND_REQ)
        w.u8(0x98); w.text(transactionId)
        w.u8(0x8D); w.shortInt(MmsPdu.MMS_VERSION_1_2)
        if (dateSeconds != null) { w.u8(0x85); w.longInt(dateSeconds) }
        w.u8(0x89); w.valueLength(1); w.u8(0x81) // From : insert-address-token
        for (to in recipients) {
            w.u8(0x97)
            w.encodedString(if (to.contains('@')) to else "${normalizeForMms(to)}/TYPE=PLMN")
        }
        if (!subject.isNullOrBlank()) { w.u8(0x96); w.encodedString(subject) }
        w.u8(0x8A); w.u8(0x80) // Classe : personnel
        // Expiration relative
        val exp = PduWriter().apply { u8(0x81); val iv = PduWriter(); iv.longInt(expirySeconds); write(iv) }
        w.u8(0x88); w.valueLength(exp.size); w.write(exp)
        w.u8(0x86); w.u8(if (deliveryReport) 0x80 else 0x81)
        w.u8(0x90); w.u8(0x81) // Pas d'accusé de lecture

        val smil = parts.firstOrNull { it.isSmil }
        // Content-Type multipart/related ; type=application/smil ; start=<smil>
        val ct = PduWriter()
        ct.shortInt(WellKnownTypes.MULTIPART_RELATED)
        if (smil != null) {
            ct.u8(0x89); ct.text("application/smil")
            ct.u8(0x8A); ct.text("<${smil.contentId ?: "smil"}>")
        }
        w.u8(0x84); w.valueLength(ct.size); w.write(ct)
        writeMultipart(w, if (smil != null) listOf(smil) + parts.filter { it !== smil } else parts)
        return w.toByteArray()
    }

    /** m-notifyresp-ind : confirme la récupération (ou le report) d'un MMS. */
    fun notifyResponse(transactionId: String, status: Int = MmsPdu.STATUS_RETRIEVED): ByteArray {
        val w = PduWriter()
        w.u8(0x8C); w.shortInt(MmsMessageType.NOTIFYRESP_IND)
        w.u8(0x98); w.text(transactionId)
        w.u8(0x8D); w.shortInt(MmsPdu.MMS_VERSION_1_2)
        w.u8(0x95); w.u8(status)
        w.u8(0x91); w.u8(0x81) // Rapport autorisé : non
        return w.toByteArray()
    }

    /** m-acknowledge-ind, envoyé après une récupération différée. */
    fun acknowledge(transactionId: String): ByteArray {
        val w = PduWriter()
        w.u8(0x8C); w.shortInt(MmsMessageType.ACKNOWLEDGE_IND)
        w.u8(0x98); w.text(transactionId)
        w.u8(0x8D); w.shortInt(MmsPdu.MMS_VERSION_1_2)
        w.u8(0x91); w.u8(0x81)
        return w.toByteArray()
    }

    private fun writeMultipart(w: PduWriter, parts: List<PduPart>) {
        w.uintvar(parts.size.toLong())
        for (p in parts) {
            val h = PduWriter()
            val ct = PduWriter()
            ct.text(p.contentType)
            if (p.isText || p.isSmil || p.contentType.startsWith("text/")) { ct.u8(0x81); ct.shortInt(p.charset ?: MmsCharsets.UTF8) }
            p.fileName?.let { ct.u8(0x85); ct.text(it) }
            h.valueLength(ct.size); h.write(ct)
            p.contentLocation?.let { h.u8(0x8E); h.text(it) }
            p.contentId?.let { h.u8(0xC0); h.quoted("<$it>") }
            w.uintvar(h.size.toLong())
            w.uintvar(p.data.size.toLong())
            w.write(h)
            w.bytes(p.data)
        }
    }

    /** Numéro sans espaces ni ponctuation, « + » conservé. */
    fun normalizeForMms(number: String): String =
        number.filterIndexed { i, c -> c.isDigit() || (c == '+' && i == 0) }.ifEmpty { number }

    /** Présentation SMIL minimale : une diapositive par média, le texte en bas. */
    fun smil(media: List<PduPart>, textPart: PduPart?): PduPart {
        val sb = StringBuilder()
        sb.append("<smil><head><layout><root-layout/>")
        sb.append("<region id=\"Image\" fit=\"meet\" top=\"0\" left=\"0\" height=\"80%\" width=\"100%\"/>")
        sb.append("<region id=\"Text\" top=\"80%\" left=\"0\" height=\"20%\" width=\"100%\"/>")
        sb.append("</layout></head><body>")
        for (m in media) {
            val tag = when {
                m.contentType.startsWith("image/") -> "img"
                m.contentType.startsWith("video/") -> "video"
                m.contentType.startsWith("audio/") -> "audio"
                else -> "ref"
            }
            val region = if (tag == "audio") "" else " region=\"Image\""
            sb.append("<par dur=\"5000ms\"><$tag src=\"${m.contentLocation}\"$region/></par>")
        }
        if (textPart != null) sb.append("<par dur=\"5000ms\"><text src=\"${textPart.contentLocation}\" region=\"Text\"/></par>")
        sb.append("</body></smil>")
        return PduPart("application/smil", sb.toString().toByteArray(), name = "smil.xml", contentId = "smil", contentLocation = "smil.xml", charset = MmsCharsets.UTF8)
    }
}
