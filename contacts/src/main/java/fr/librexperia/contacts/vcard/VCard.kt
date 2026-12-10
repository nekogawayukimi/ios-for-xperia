package fr.librexperia.contacts.vcard

import fr.librexperia.contacts.logic.AddressField
import fr.librexperia.contacts.logic.AddressKind
import fr.librexperia.contacts.logic.Birthday
import fr.librexperia.contacts.logic.EmailField
import fr.librexperia.contacts.logic.EmailKind
import fr.librexperia.contacts.logic.PhoneField
import fr.librexperia.contacts.logic.PhoneKind
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.util.Base64

/** Contenu d'une carte vCard, indépendant d'Android. */
data class VCardContact(
    val givenName: String = "",
    val familyName: String = "",
    val middleName: String = "",
    val prefix: String = "",
    val suffix: String = "",
    val formattedName: String = "",
    val nickname: String = "",
    val organization: String = "",
    val jobTitle: String = "",
    val phones: List<PhoneField> = emptyList(),
    val emails: List<EmailField> = emptyList(),
    val addresses: List<AddressField> = emptyList(),
    val birthday: Birthday? = null,
    val note: String = "",
    val photo: ByteArray? = null,
) {
    /** Nom à afficher : FN, sinon prénom + nom, sinon entreprise. */
    val displayName: String
        get() = formattedName.ifBlank {
            listOf(prefix, givenName, middleName, familyName, suffix).filter { it.isNotBlank() }.joinToString(" ")
        }.ifBlank { organization }

    val isEmpty: Boolean
        get() = displayName.isBlank() && phones.isEmpty() && emails.isEmpty()

    private fun key(): List<Any?> = listOf(
        givenName, familyName, middleName, prefix, suffix, formattedName, nickname, organization, jobTitle,
        phones, emails, addresses, birthday, note,
    )

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VCardContact) return false
        val samePhoto = if (photo == null) other.photo == null else other.photo != null && photo.contentEquals(other.photo)
        return samePhoto && key() == other.key()
    }

    override fun hashCode(): Int = 31 * key().hashCode() + (photo?.contentHashCode() ?: 0)
}

/**
 * Lecture et écriture de fichiers vCard 2.1, 3.0 et 4.0 (lecture) / 3.0 (écriture).
 * Gère le pliage des lignes, le quoted-printable et les jeux de caractères de la 2.1,
 * les échappements (\n \, \;), les groupes « item1. » et les photos en base64.
 */
object VCard {
    private data class Property(val name: String, val params: Map<String, List<String>>, val value: String)

    fun parse(text: String): List<VCardContact> {
        val lines = unfold(text)
        val result = mutableListOf<VCardContact>()
        var current: MutableList<Property>? = null
        for (line in lines) {
            if (line.isBlank()) continue
            val prop = parseLine(line) ?: continue
            when {
                prop.name == "BEGIN" && prop.value.equals("VCARD", true) -> current = mutableListOf()
                prop.name == "END" && prop.value.equals("VCARD", true) -> {
                    current?.let { props -> build(props)?.let { result += it } }
                    current = null
                }
                else -> current?.add(prop)
            }
        }
        return result
    }

    fun parse(bytes: ByteArray): List<VCardContact> {
        val text = if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        } else {
            String(bytes, Charsets.UTF_8)
        }
        return parse(text)
    }

    /** Déplie les lignes (RFC 6350 §3.2) et recolle les sauts « = » du quoted-printable. */
    private fun unfold(text: String): List<String> {
        val raw = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val out = mutableListOf<String>()
        var qpOpen = false
        for (l in raw) {
            if (qpOpen && out.isNotEmpty()) {
                out[out.lastIndex] = out.last().dropLast(1) + l
                qpOpen = l.endsWith("=") && isQuotedPrintable(out.last())
                continue
            }
            if ((l.startsWith(" ") || l.startsWith("\t")) && out.isNotEmpty()) {
                out[out.lastIndex] = out.last() + l.substring(1)
            } else {
                out += l
            }
            qpOpen = l.endsWith("=") && isQuotedPrintable(out.last())
        }
        return out
    }

    private fun isQuotedPrintable(line: String): Boolean {
        val colon = indexOfUnquoted(line, ':')
        if (colon < 0) return false
        return line.substring(0, colon).uppercase().contains("QUOTED-PRINTABLE")
    }

    private fun indexOfUnquoted(s: String, ch: Char): Int {
        var quoted = false
        for (i in s.indices) {
            val c = s[i]
            if (c == '"') quoted = !quoted
            else if (c == ch && !quoted) return i
        }
        return -1
    }

    private fun parseLine(line: String): Property? {
        val colon = indexOfUnquoted(line, ':')
        if (colon <= 0) return null
        val head = line.substring(0, colon)
        var value = line.substring(colon + 1)
        val parts = splitUnquoted(head, ';')
        val name = parts.first().substringAfterLast('.').uppercase().trim()
        val params = LinkedHashMap<String, MutableList<String>>()
        for (p in parts.drop(1)) {
            val eq = p.indexOf('=')
            if (eq < 0) {
                // vCard 2.1 : « TEL;CELL;VOICE: » ou « ;QUOTED-PRINTABLE ».
                val bare = p.trim().uppercase()
                when (bare) {
                    "QUOTED-PRINTABLE", "BASE64", "B" -> params.getOrPut("ENCODING") { mutableListOf() } += bare
                    else -> params.getOrPut("TYPE") { mutableListOf() } += bare
                }
            } else {
                val key = p.substring(0, eq).trim().uppercase()
                val values = splitUnquoted(p.substring(eq + 1), ',').map { it.trim().trim('"') }
                params.getOrPut(key) { mutableListOf() } += values.map { if (key == "TYPE" || key == "ENCODING") it.uppercase() else it }
            }
        }
        val encoding = params["ENCODING"].orEmpty()
        if (encoding.any { it == "QUOTED-PRINTABLE" }) {
            val charset = params["CHARSET"]?.firstOrNull()?.let { runCatching { Charset.forName(it) }.getOrNull() } ?: Charsets.UTF_8
            value = decodeQuotedPrintable(value, charset)
        }
        return Property(name, params, value)
    }

    private fun splitUnquoted(s: String, sep: Char): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var quoted = false
        for (c in s) {
            when {
                c == '"' -> { quoted = !quoted; sb.append(c) }
                c == sep && !quoted -> { out += sb.toString(); sb.clear() }
                else -> sb.append(c)
            }
        }
        out += sb.toString()
        return out
    }

    private fun decodeQuotedPrintable(s: String, charset: Charset): String {
        val bytes = ByteArrayOutputStream()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '=' && i + 3 <= s.length) {
                val v = s.substring(i + 1, i + 3).toIntOrNull(16)
                if (v != null) {
                    bytes.write(v)
                    i += 3
                    continue
                }
            }
            if (c == '=' && i == s.length - 1) break
            val enc = c.toString().toByteArray(charset)
            bytes.write(enc, 0, enc.size)
            i++
        }
        return String(bytes.toByteArray(), charset)
    }

    /** Découpe une valeur structurée sur les « ; » non échappés puis retire les échappements. */
    private fun components(value: String): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c == '\\' && i + 1 < value.length) {
                sb.append('\\').append(value[i + 1])
                i += 2
                continue
            }
            if (c == ';') {
                out += unescape(sb.toString())
                sb.clear()
            } else {
                sb.append(c)
            }
            i++
        }
        out += unescape(sb.toString())
        return out
    }

    private fun unescape(s: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (val n = s[i + 1]) {
                    'n', 'N' -> sb.append('\n')
                    else -> sb.append(n)
                }
                i += 2
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }

    private fun types(p: Property): Set<String> = p.params["TYPE"].orEmpty().flatMap { it.split(',') }.map { it.uppercase() }.toSet()

    private fun build(props: List<Property>): VCardContact? {
        var c = VCardContact()
        val phones = mutableListOf<PhoneField>()
        val emails = mutableListOf<EmailField>()
        val addresses = mutableListOf<AddressField>()
        for (p in props) {
            when (p.name) {
                "FN" -> c = c.copy(formattedName = unescape(p.value).trim())
                "N" -> {
                    val n = components(p.value)
                    c = c.copy(
                        familyName = n.getOrElse(0) { "" }.trim(),
                        givenName = n.getOrElse(1) { "" }.trim(),
                        middleName = n.getOrElse(2) { "" }.trim(),
                        prefix = n.getOrElse(3) { "" }.trim(),
                        suffix = n.getOrElse(4) { "" }.trim(),
                    )
                }
                "NICKNAME" -> c = c.copy(nickname = unescape(p.value).trim())
                "ORG" -> c = c.copy(organization = components(p.value).filter { it.isNotBlank() }.joinToString(", ").trim())
                "TITLE" -> c = c.copy(jobTitle = unescape(p.value).trim())
                "NOTE" -> c = c.copy(note = unescape(p.value).trim())
                "BDAY" -> c = c.copy(birthday = Birthday.parse(p.value))
                "TEL" -> {
                    val number = unescape(p.value).removePrefix("tel:").trim()
                    if (number.isNotEmpty()) phones += PhoneField(number, phoneKind(types(p)))
                }
                "EMAIL" -> {
                    val address = unescape(p.value).removePrefix("mailto:").trim()
                    if (address.isNotEmpty()) emails += EmailField(address, emailKind(types(p)))
                }
                "ADR" -> {
                    // PO box ; extended ; street ; locality ; region ; postal code ; country
                    val a = components(p.value)
                    val street = listOf(a.getOrElse(0) { "" }, a.getOrElse(1) { "" }, a.getOrElse(2) { "" })
                        .map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
                    val field = AddressField(
                        street = street,
                        city = a.getOrElse(3) { "" }.trim(),
                        region = a.getOrElse(4) { "" }.trim(),
                        postcode = a.getOrElse(5) { "" }.trim(),
                        country = a.getOrElse(6) { "" }.trim(),
                        kind = addressKind(types(p)),
                    )
                    if (!field.isBlank) addresses += field
                }
                "PHOTO" -> {
                    val enc = p.params["ENCODING"].orEmpty()
                    val v = p.value.trim()
                    val data = when {
                        v.startsWith("data:", true) -> v.substringAfter("base64,", "")
                        enc.any { it == "B" || it == "BASE64" } -> v
                        else -> ""
                    }
                    if (data.isNotEmpty()) {
                        runCatching { Base64.getMimeDecoder().decode(data) }.getOrNull()?.let { c = c.copy(photo = it) }
                    }
                }
            }
        }
        c = c.copy(phones = phones, emails = emails, addresses = addresses)
        return c.takeUnless { it.isEmpty }
    }

    private fun phoneKind(t: Set<String>): PhoneKind = when {
        "FAX" in t && "WORK" in t -> PhoneKind.FAX_WORK
        "FAX" in t -> PhoneKind.FAX_HOME
        "PAGER" in t -> PhoneKind.PAGER
        ("CELL" in t || "MOBILE" in t) && "WORK" in t -> PhoneKind.WORK_MOBILE
        "CELL" in t || "MOBILE" in t || "IPHONE" in t -> PhoneKind.MOBILE
        "MAIN" in t || "PREF" in t && t.size == 1 -> PhoneKind.MAIN
        "WORK" in t -> PhoneKind.WORK
        "HOME" in t -> PhoneKind.HOME
        t.isEmpty() || t == setOf("VOICE") -> PhoneKind.MOBILE
        else -> PhoneKind.OTHER
    }

    private fun emailKind(t: Set<String>): EmailKind = when {
        "WORK" in t -> EmailKind.WORK
        "HOME" in t -> EmailKind.HOME
        "CELL" in t || "MOBILE" in t -> EmailKind.MOBILE
        "OTHER" in t -> EmailKind.OTHER
        else -> EmailKind.HOME
    }

    private fun addressKind(t: Set<String>): AddressKind = when {
        "WORK" in t -> AddressKind.WORK
        "HOME" in t -> AddressKind.HOME
        t.isEmpty() -> AddressKind.HOME
        else -> AddressKind.OTHER
    }

    // ---------------------------------------------------------------- écriture

    fun write(contacts: List<VCardContact>): String = contacts.joinToString("") { write(it) }

    fun write(c: VCardContact): String {
        val sb = StringBuilder()
        fun line(s: String) = sb.append(fold(s)).append("\r\n")
        line("BEGIN:VCARD")
        line("VERSION:3.0")
        line("N:" + listOf(c.familyName, c.givenName, c.middleName, c.prefix, c.suffix).joinToString(";") { escape(it) })
        line("FN:" + escape(c.displayName))
        if (c.nickname.isNotBlank()) line("NICKNAME:" + escape(c.nickname))
        if (c.organization.isNotBlank()) line("ORG:" + escape(c.organization))
        if (c.jobTitle.isNotBlank()) line("TITLE:" + escape(c.jobTitle))
        for (p in c.phones) line("TEL;TYPE=${phoneTypes(p.kind)}:" + escape(p.number))
        for (e in c.emails) line("EMAIL;TYPE=${emailTypes(e.kind)}:" + escape(e.address))
        for (a in c.addresses) {
            val type = when (a.kind) { AddressKind.WORK -> "WORK"; AddressKind.HOME -> "HOME"; else -> "OTHER" }
            line("ADR;TYPE=$type:;;" + listOf(a.street, a.city, a.region, a.postcode, a.country).joinToString(";") { escape(it) })
        }
        c.birthday?.let { line("BDAY:" + it.toStorage()) }
        if (c.note.isNotBlank()) line("NOTE:" + escape(c.note))
        c.photo?.let { line("PHOTO;ENCODING=b;TYPE=JPEG:" + Base64.getEncoder().encodeToString(it)) }
        line("END:VCARD")
        return sb.toString()
    }

    private fun phoneTypes(k: PhoneKind) = when (k) {
        PhoneKind.MOBILE -> "CELL"
        PhoneKind.HOME -> "HOME,VOICE"
        PhoneKind.WORK -> "WORK,VOICE"
        PhoneKind.MAIN -> "MAIN"
        PhoneKind.WORK_MOBILE -> "WORK,CELL"
        PhoneKind.FAX_WORK -> "WORK,FAX"
        PhoneKind.FAX_HOME -> "HOME,FAX"
        PhoneKind.PAGER -> "PAGER"
        PhoneKind.OTHER, PhoneKind.CUSTOM -> "VOICE"
    }

    private fun emailTypes(k: EmailKind) = when (k) {
        EmailKind.HOME -> "INTERNET,HOME"
        EmailKind.WORK -> "INTERNET,WORK"
        EmailKind.MOBILE -> "INTERNET,CELL"
        EmailKind.OTHER, EmailKind.CUSTOM -> "INTERNET"
    }

    private fun escape(s: String): String =
        s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\r\n", "\n").replace("\n", "\\n")

    /** Plie à 75 octets UTF-8 au plus par ligne, sans couper un caractère. */
    private fun fold(s: String): String {
        if (s.toByteArray(Charsets.UTF_8).size <= 75) return s
        val sb = StringBuilder()
        var count = 0
        var first = true
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            val chars = Character.charCount(cp)
            val str = s.substring(i, i + chars)
            val len = str.toByteArray(Charsets.UTF_8).size
            val limit = if (first) 75 else 74
            if (count + len > limit) {
                sb.append("\r\n ")
                count = 0
                first = false
            }
            sb.append(str)
            count += len
            i += chars
        }
        return sb.toString()
    }
}
