package fr.librexperia.contacts.logic

import java.util.Locale

/**
 * Types de champs d'une fiche, indépendants d'Android (les correspondances avec
 * ContactsContract sont dans data/AndroidMapping.kt). Les libellés suivent la maquette.
 */
enum class PhoneKind(val label: String) {
    MOBILE("mobile"),
    HOME("domicile"),
    WORK("travail"),
    MAIN("principal"),
    WORK_MOBILE("mobile pro"),
    FAX_WORK("fax pro"),
    FAX_HOME("fax domicile"),
    PAGER("bipeur"),
    OTHER("autre"),
    CUSTOM("personnalisé"),
}

enum class EmailKind(val label: String) {
    HOME("perso"),
    WORK("travail"),
    MOBILE("mobile"),
    OTHER("autre"),
    CUSTOM("personnalisé"),
}

enum class AddressKind(val label: String) {
    HOME("domicile"),
    WORK("travail"),
    OTHER("autre"),
    CUSTOM("personnalisé"),
}

data class PhoneField(val number: String, val kind: PhoneKind = PhoneKind.MOBILE, val customLabel: String? = null) {
    val displayLabel: String get() = if (kind == PhoneKind.CUSTOM && !customLabel.isNullOrBlank()) customLabel else kind.label
}

data class EmailField(val address: String, val kind: EmailKind = EmailKind.HOME, val customLabel: String? = null) {
    val displayLabel: String get() = if (kind == EmailKind.CUSTOM && !customLabel.isNullOrBlank()) customLabel else kind.label
}

data class AddressField(
    val street: String = "",
    val postcode: String = "",
    val city: String = "",
    val region: String = "",
    val country: String = "",
    val kind: AddressKind = AddressKind.HOME,
    val customLabel: String? = null,
) {
    val displayLabel: String get() = if (kind == AddressKind.CUSTOM && !customLabel.isNullOrBlank()) customLabel else kind.label

    val isBlank: Boolean get() = listOf(street, postcode, city, region, country).all { it.isBlank() }

    /** Adresse sur une ligne, à la française : « 12 rue des Lilas, 75011 Paris ». */
    fun oneLine(): String {
        val cityLine = listOf(postcode, city).filter { it.isNotBlank() }.joinToString(" ")
        return listOf(street.replace('\n', ' '), cityLine, region, country)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(", ")
    }
}

/**
 * Date d'anniversaire. [year] est nul quand l'année n'est pas connue
 * (format Android « --MM-dd »).
 */
data class Birthday(val year: Int?, val month: Int, val day: Int) {
    init {
        require(month in 1..12) { "mois invalide" }
        require(day in 1..31) { "jour invalide" }
    }

    /** Format stocké par Android dans ContactsContract.CommonDataKinds.Event.START_DATE. */
    fun toStorage(): String =
        if (year != null) String.format(Locale.ROOT, "%04d-%02d-%02d", year, month, day)
        else String.format(Locale.ROOT, "--%02d-%02d", month, day)

    /** « 14 mars » ou « 14 mars 1990 ». */
    fun display(): String {
        val base = "$day ${MONTHS[month - 1]}"
        return if (year != null) "$base $year" else base
    }

    companion object {
        private val MONTHS = listOf(
            "janvier", "février", "mars", "avril", "mai", "juin",
            "juillet", "août", "septembre", "octobre", "novembre", "décembre",
        )

        /**
         * Lit les formats rencontrés dans les carnets et les vCard :
         * 1990-03-14, 19900314, --03-14, --0314, 1990-03-14T00:00:00Z, 14/03/1990.
         */
        fun parse(raw: String?): Birthday? {
            val s = raw?.trim().orEmpty()
            if (s.isEmpty()) return null
            val noYear = Regex("""^--(\d{2})-?(\d{2})$""").find(s)
            if (noYear != null) return safe(null, noYear.groupValues[1].toInt(), noYear.groupValues[2].toInt())
            val iso = Regex("""^(\d{4})-?(\d{2})-?(\d{2})""").find(s)
            if (iso != null) {
                return safe(iso.groupValues[1].toInt(), iso.groupValues[2].toInt(), iso.groupValues[3].toInt())
            }
            val fr = Regex("""^(\d{1,2})/(\d{1,2})(?:/(\d{4}))?$""").find(s)
            if (fr != null) {
                return safe(fr.groupValues[3].takeIf { it.isNotEmpty() }?.toInt(), fr.groupValues[2].toInt(), fr.groupValues[1].toInt())
            }
            return null
        }

        private fun safe(year: Int?, month: Int, day: Int): Birthday? =
            if (month in 1..12 && day in 1..31) Birthday(year?.takeIf { it > 1000 }, month, day) else null
    }
}

enum class WebsiteKind(val label: String) {
    HOMEPAGE("page d'accueil"),
    HOME("perso"),
    WORK("travail"),
    BLOG("blog"),
    PROFILE("profil"),
    OTHER("autre"),
    CUSTOM("personnalisé"),
}

enum class RelationKind(val label: String) {
    SPOUSE("conjoint"),
    PARTNER("partenaire"),
    DOMESTIC_PARTNER("concubin"),
    MOTHER("mère"),
    FATHER("père"),
    PARENT("parent"),
    CHILD("enfant"),
    BROTHER("frère"),
    SISTER("sœur"),
    FRIEND("ami"),
    RELATIVE("proche"),
    ASSISTANT("assistant"),
    MANAGER("responsable"),
    REFERRED_BY("recommandé par"),
    CUSTOM("personnalisé"),
}

/** Dates autres que l'anniversaire de naissance. */
enum class DateKind(val label: String) {
    ANNIVERSARY("anniversaire de mariage"),
    OTHER("autre"),
    CUSTOM("personnalisé"),
}

data class WebsiteField(val url: String, val kind: WebsiteKind = WebsiteKind.HOMEPAGE, val customLabel: String? = null) {
    val displayLabel: String get() = if (kind == WebsiteKind.CUSTOM && !customLabel.isNullOrBlank()) customLabel else kind.label

    /** Adresse ouvrable : ajoute https:// si l'utilisateur a tapé « exemple.fr ». */
    fun openable(): String {
        val u = url.trim()
        return if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://").containsMatchIn(u)) u else "https://$u"
    }
}

data class RelationField(val name: String, val kind: RelationKind = RelationKind.FRIEND, val customLabel: String? = null) {
    val displayLabel: String get() = if (kind == RelationKind.CUSTOM && !customLabel.isNullOrBlank()) customLabel else kind.label
}

data class DateField(val date: Birthday, val kind: DateKind = DateKind.ANNIVERSARY, val customLabel: String? = null) {
    val displayLabel: String get() = if (kind == DateKind.CUSTOM && !customLabel.isNullOrBlank()) customLabel else kind.label
}

/** Seuls les sites http(s) sont ouverts depuis une fiche (pas de javascript:, file:, intent:…). */
fun isSafeWebUrl(url: String): Boolean {
    val u = url.trim().lowercase()
    return u.startsWith("https://") || u.startsWith("http://")
}
