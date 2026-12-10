package fr.librexperia.files.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToLong

/** Mises en forme en français (tailles en base 1000, comme le fait le système de référence). */
object Formats {
    private val units = listOf("Ko", "Mo", "Go", "To")
    private val FR = Locale.FRENCH

    fun size(bytes: Long): String {
        if (bytes < 1000) return if (bytes <= 1) "$bytes octet" else "$bytes octets"
        var v = bytes / 1000.0
        var i = 0
        while (v >= 999.5 && i < units.lastIndex) { v /= 1000.0; i++ }
        val text = if (v < 9.95) {
            val tenths = (v * 10).roundToLong()
            if (tenths % 10 == 0L) "${tenths / 10}" else "${tenths / 10},${tenths % 10}"
        } else {
            v.roundToLong().toString()
        }
        return "$text ${units[i]}"
    }

    fun itemCount(n: Int): String = if (n <= 1) "$n élément" else "$n éléments"

    fun selectedCount(n: Int): String = when (n) {
        0 -> "Aucune sélection"
        1 -> "1 élément sélectionné"
        else -> "$n éléments sélectionnés"
    }

    private val time = DateTimeFormatter.ofPattern("HH:mm", FR)
    private val dayName = DateTimeFormatter.ofPattern("EEEE", FR)
    private val shortDate = DateTimeFormatter.ofPattern("d MMM yyyy", FR)
    private val longDate = DateTimeFormatter.ofPattern("d MMMM yyyy 'à' HH:mm", FR)

    /** « 12:02 », « hier », « mardi » ou « 3 nov. 2026 ». */
    fun relative(millis: Long, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): String {
        val dt = Instant.ofEpochMilli(millis).atZone(zone)
        val days = ChronoUnit.DAYS.between(dt.toLocalDate(), today)
        return when {
            days <= 0L -> dt.format(time)
            days == 1L -> "hier"
            days < 7L -> dt.format(dayName)
            else -> dt.format(shortDate)
        }
    }

    fun full(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zone).format(longDate)

    /** Groupes de la liste Récents. */
    enum class Period(val title: String) { Today("Aujourd'hui"), Yesterday("Hier"), Week("Cette semaine"), Month("Ce mois-ci"), Older("Plus ancien") }

    fun period(millis: Long, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): Period {
        val d = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
        val days = ChronoUnit.DAYS.between(d, today)
        return when {
            days <= 0L -> Period.Today
            days == 1L -> Period.Yesterday
            days < 7L -> Period.Week
            days < 31L -> Period.Month
            else -> Period.Older
        }
    }
}

/** Noms de fichiers : séparation de l'extension et noms uniques (« Contrat 2.pdf »). */
object Names {
    fun split(name: String): Pair<String, String> {
        val dot = name.lastIndexOf('.')
        return if (dot <= 0) name to "" else name.substring(0, dot) to name.substring(dot)
    }

    /** Nom libre dans [taken] (comparaison insensible à la casse, comme la plupart des cartes microSD). */
    fun unique(desired: String, taken: Set<String>): String {
        val lower = taken.mapTo(HashSet()) { it.lowercase() }
        if (desired.lowercase() !in lower) return desired
        val (base0, ext) = split(desired)
        // « Contrat 2 » → on repart de « Contrat ».
        val m = Regex("^(.*) (\\d+)$").find(base0)
        val base = m?.groupValues?.get(1) ?: base0
        var i = (m?.groupValues?.get(2)?.toIntOrNull() ?: 1) + 1
        while (true) {
            val candidate = "$base $i$ext"
            if (candidate.lowercase() !in lower) return candidate
            i++
        }
    }

    private val forbidden = Regex("[\\\\/:*?\"<>|\\u0000]")

    /** Message d'erreur si le nom n'est pas valable, sinon null. */
    fun validate(name: String): String? = when {
        name.isBlank() -> "Le nom ne peut pas être vide."
        name == "." || name == ".." -> "Ce nom est réservé."
        forbidden.containsMatchIn(name) -> "Les caractères \\ / : * ? \" < > | ne sont pas permis."
        name.toByteArray().size > 255 -> "Le nom est trop long."
        else -> null
    }
}
