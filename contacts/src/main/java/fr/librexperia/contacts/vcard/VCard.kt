package fr.librexperia.contacts.vcard

import fr.librexperia.contacts.logic.AddressField
import fr.librexperia.contacts.logic.AddressKind
import fr.librexperia.contacts.logic.Birthday
import fr.librexperia.contacts.logic.DateField
import fr.librexperia.contacts.logic.DateKind
import fr.librexperia.contacts.logic.RelationField
import fr.librexperia.contacts.logic.RelationKind
import fr.librexperia.contacts.logic.WebsiteField
import fr.librexperia.contacts.logic.WebsiteKind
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
    val phoneticGivenName: String = "",
    val phoneticFamilyName: String = "",
    val organization: String = "",
    val department: String = "",
    val jobTitle: String = "",
    val phones: List<PhoneField> = emptyList(),
    val emails: List<EmailField> = emptyList(),
    val addresses: List<AddressField> = emptyList(),
    val birthday: Birthday? = null,
    val websites: List<WebsiteField> = emptyList(),
    val relations: List<RelationField> = emptyList(),
    val dates: List<DateField> = emptyList(),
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
        givenName, familyName, middleName, prefix, suffix, formattedName, nickname,
        phoneticGivenName, phoneticFamilyName, organization, department, jobTitle,
        phones, emails, addresses, birthday, websites, relations, dates, note,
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
    private data class Property(val name: String, val params: Map<String, List<String>>, val value: String, val group: String? = null)

    /** Taille maximale d'une photo importée (au-delà, la photo est ignorée). */
    const val MAX_PHOTO_BYTES = 4 * 1024 * 1024

    /** Taille maximale d'un fichier vCard lu (protection mémoire). */
    const val MAX_FILE_BYTES = 32 * 1024 * 1024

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
        val first = parts.first().trim()
        val name = first.substringAfterLast('.').uppercase()
        val group = if (first.contains('.')) first.substringBeforeLast('.').lowercase() else null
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
        return Property(name, params, value, group)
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
        val phones = mutableListOf<Pair<String?, PhoneField>>()
        val emails = mutableListOf<Pair<String?, EmailField>>()
        val addresses = mutableListOf<Pair<String?, AddressField>>()
        val websites = mutableListOf<Pair<String?, WebsiteField>>()
        val relations = mutableListOf<Pair<String?, RelationField>>()
        val dates = mutableListOf<Pair<String?, DateField>>()
        // Libellés personnalisés des groupes « item1.X-ABLabel » (export iPhone, Google).
        val labels = HashMap<String, String>()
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
                "X-PHONETIC-FIRST-NAME" -> c = c.copy(phoneticGivenName = unescape(p.value).trim())
                "X-PHONETIC-LAST-NAME" -> c = c.copy(phoneticFamilyName = unescape(p.value).trim())
                "ORG" -> {
                    val o = components(p.value).map { it.trim() }
                    c = c.copy(organization = o.getOrElse(0) { "" }, department = o.drop(1).filter { it.isNotEmpty() }.joinToString(", "))
                }
                "TITLE" -> c = c.copy(jobTitle = unescape(p.value).trim())
                "NOTE" -> c = c.copy(note = unescape(p.value).trim())
                "BDAY" -> c = c.copy(birthday = Birthday.parse(p.value))
                "X-ABLABEL" -> if (p.group != null) labels[p.group] = unescape(p.value).trim()
                "TEL" -> {
                    val number = unescape(p.value).removePrefix("tel:").trim()
                    if (number.isNotEmpty()) phones += p.group to PhoneField(number, phoneKind(types(p)))
                }
                "EMAIL" -> {
                    val address = unescape(p.value).removePrefix("mailto:").trim()
                    if (address.isNotEmpty()) emails += p.group to EmailField(address, emailKind(types(p)))
                }
                "URL" -> {
                    val url = unescape(p.value).trim()
                    if (url.isNotEmpty()) websites += p.group to WebsiteField(url, websiteKind(types(p)))
                }
                "RELATED", "X-ABRELATEDNAMES" -> {
                    val name = unescape(p.value).removePrefix("text:").trim()
                    if (name.isNotEmpty() && !name.startsWith("urn:") && !name.contains("://")) {
                        relations += p.group to RelationField(name, relationKind(types(p)))
                    }
                }
                "ANNIVERSARY", "X-ANNIVERSARY" -> Birthday.parse(p.value)?.let { dates += p.group to DateField(it, DateKind.ANNIVERSARY) }
                "X-ABDATE" -> Birthday.parse(p.value)?.let { dates += p.group to DateField(it, DateKind.OTHER) }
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
                    if (!field.isBlank) addresses += p.group to field
                }
                "PHOTO" -> {
                    val enc = p.params["ENCODING"].orEmpty()
                    val v = p.value.trim()
                    val data = when {
                        v.startsWith("data:", true) -> v.substringAfter("base64,", "")
                        enc.any { it == "B" || it == "BASE64" } -> v
                        else -> ""
                    }
                    // Base64 : 4 caractères pour 3 octets ; on ignore les photos trop lourdes.
                    if (data.isNotEmpty() && data.length / 4 * 3 <= MAX_PHOTO_BYTES) {
                        runCatching { Base64.getMimeDecoder().decode(data) }.getOrNull()?.let { c = c.copy(photo = it) }
                    }
                }
            }
        }

        fun label(group: String?): String? = group?.let { labels[it] }?.let { appleLabel(it) }?.takeIf { it.isNotBlank() }
        c = c.copy(
            phones = phones.map { (g, f) -> label(g)?.let { l -> knownPhone(l)?.let { f.copy(kind = it) } ?: f.copy(kind = PhoneKind.CUSTOM, customLabel = l) } ?: f },
            emails = emails.map { (g, f) -> label(g)?.let { l -> f.copy(kind = EmailKind.CUSTOM, customLabel = l) } ?: f },
            addresses = addresses.map { (g, f) -> label(g)?.let { l -> f.copy(kind = AddressKind.CUSTOM, customLabel = l) } ?: f },
            websites = websites.map { (g, f) -> label(g)?.let { l -> f.copy(kind = WebsiteKind.CUSTOM, customLabel = l) } ?: f },
            relations = relations.map { (g, f) -> label(g)?.let { l -> knownRelation(l)?.let { f.copy(kind = it) } ?: f.copy(kind = RelationKind.CUSTOM, customLabel = l) } ?: f },
            dates = dates.map { (g, f) -> label(g)?.let { l -> if (l.contains("anniversary", true)) f.copy(kind = DateKind.ANNIVERSARY) else f.copy(kind = DateKind.CUSTOM, customLabel = l) } ?: f },
        )
        return c.takeUnless { it.isEmpty }
    }

    /** Les libellés Apple standard s'écrivent « _$!<Mother>!$_ » : on garde le mot. */
    private fun appleLabel(raw: String): String = raw.removePrefix("_\$!<").removeSuffix(">!\$_").trim()

    private fun knownPhone(l: String): PhoneKind? = when (l.lowercase()) {
        "mobile", "cell", "iphone", "portable" -> PhoneKind.MOBILE
        "home", "domicile" -> PhoneKind.HOME
        "work", "travail" -> PhoneKind.WORK
        "main", "principal" -> PhoneKind.MAIN
        "other", "autre" -> PhoneKind.OTHER
        else -> null
    }

    private fun knownRelation(l: String): RelationKind? {
        val k = l.lowercase()
        return RelationKind.entries.firstOrNull { it != RelationKind.CUSTOM && (it.name.lowercase().replace("_", "") == k.replace(" ", "") || it.label == k) }
    }

    private fun websiteKind(t: Set<String>): WebsiteKind = when {
        "WORK" in t -> WebsiteKind.WORK
        "HOME" in t -> WebsiteKind.HOME
        "BLOG" in t -> WebsiteKind.BLOG
        "PROFILE" in t -> WebsiteKind.PROFILE
        "HOMEPAGE" in t || t.isEmpty() || "PREF" in t -> WebsiteKind.HOMEPAGE
        else -> WebsiteKind.OTHER
    }

    private fun relationKind(t: Set<String>): RelationKind {
        val norm = t.map { it.lowercase().replace("-", "").replace("_", "") }.toSet()
        return RelationKind.entries.firstOrNull { it != RelationKind.CUSTOM && it.name.lowercase().replace("_", "") in norm }
            ?: when {
                "sibling" in norm -> RelationKind.RELATIVE
                "kin" in norm -> RelationKind.RELATIVE
                "colleague" in norm || "coworker" in norm -> RelationKind.FRIEND
                else -> RelationKind.FRIEND
            }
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
        var item = 0
        fun line(s: String) = sb.append(fold(s)).append("\r\n")

        /** Champ à libellé personnalisé : « itemN.PROP… » suivi de « itemN.X-ABLabel:… ». */
        fun labeled(prop: String, custom: String?) {
            if (custom.isNullOrBlank()) {
                line(prop)
            } else {
                item++
                line("item$item.$prop")
                line("item$item.X-ABLabel:" + escape(custom))
            }
        }
        line("BEGIN:VCARD")
        line("VERSION:3.0")
        line("N:" + listOf(c.familyName, c.givenName, c.middleName, c.prefix, c.suffix).joinToString(";") { escape(it) })
        line("FN:" + escape(c.displayName))
        if (c.nickname.isNotBlank()) line("NICKNAME:" + escape(c.nickname))
        if (c.phoneticGivenName.isNotBlank()) line("X-PHONETIC-FIRST-NAME:" + escape(c.phoneticGivenName))
        if (c.phoneticFamilyName.isNotBlank()) line("X-PHONETIC-LAST-NAME:" + escape(c.phoneticFamilyName))
        if (c.organization.isNotBlank() || c.department.isNotBlank()) {
            line("ORG:" + escape(c.organization) + if (c.department.isNotBlank()) ";" + escape(c.department) else "")
        }
        if (c.jobTitle.isNotBlank()) line("TITLE:" + escape(c.jobTitle))
        for (p in c.phones) labeled("TEL;TYPE=${phoneTypes(p.kind)}:" + escape(p.number), p.customLabel.takeIf { p.kind == PhoneKind.CUSTOM })
        for (e in c.emails) labeled("EMAIL;TYPE=${emailTypes(e.kind)}:" + escape(e.address), e.customLabel.takeIf { e.kind == EmailKind.CUSTOM })
        for (a in c.addresses) {
            val type = when (a.kind) { AddressKind.WORK -> "WORK"; AddressKind.HOME -> "HOME"; else -> "OTHER" }
            labeled(
                "ADR;TYPE=$type:;;" + listOf(a.street, a.city, a.region, a.postcode, a.country).joinToString(";") { escape(it) },
                a.customLabel.takeIf { a.kind == AddressKind.CUSTOM },
            )
        }
        for (w in c.websites) {
            val type = when (w.kind) {
                WebsiteKind.WORK -> ";TYPE=WORK"
                WebsiteKind.HOME -> ";TYPE=HOME"
                WebsiteKind.BLOG -> ";TYPE=BLOG"
                WebsiteKind.PROFILE -> ";TYPE=PROFILE"
                WebsiteKind.HOMEPAGE -> ";TYPE=HOMEPAGE"
                else -> ";TYPE=OTHER"
            }
            labeled("URL$type:" + escape(w.url), w.customLabel.takeIf { w.kind == WebsiteKind.CUSTOM })
        }
        for (r in c.relations) {
            val type = if (r.kind == RelationKind.CUSTOM) "" else ";TYPE=" + r.kind.name.lowercase().replace("_", "-")
            labeled("RELATED;VALUE=text$type:" + escape(r.name), r.customLabel.takeIf { r.kind == RelationKind.CUSTOM })
        }
        c.birthday?.let { line("BDAY:" + it.toStorage()) }
        for (d in c.dates) {
            when (d.kind) {
                DateKind.ANNIVERSARY -> line("X-ANNIVERSARY:" + d.date.toStorage())
                else -> labeled("X-ABDATE:" + d.date.toStorage(), d.customLabel.takeIf { d.kind == DateKind.CUSTOM })
            }
        }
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
