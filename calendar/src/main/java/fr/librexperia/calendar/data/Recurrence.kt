package fr.librexperia.calendar.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

/** Fréquence d'une répétition. */
enum class Freq(val key: String) { Daily("DAILY"), Weekly("WEEKLY"), Monthly("MONTHLY"), Yearly("YEARLY") }

/**
 * Règle de répétition éditable (sous-ensemble de la RFC 5545 couvrant l'éditeur iOS) :
 * fréquence, intervalle, jours de la semaine, « le 2e mardi du mois », fin à une date
 * ou après N occurrences.
 */
data class RRule(
    val freq: Freq,
    val interval: Int = 1,
    /** Jours choisis pour une répétition hebdomadaire (vide = le jour du début). */
    val byDay: Set<DayOfWeek> = emptySet(),
    /** Mensuelle : « le 2e mardi » plutôt que « le 10 ». */
    val monthlyByWeekday: Boolean = false,
    val until: LocalDate? = null,
    val count: Int? = null,
) {
    /** Texte RRULE pour un événement commençant le [start]. */
    fun format(start: LocalDate, allDay: Boolean, zone: ZoneId = ZoneId.systemDefault()): String {
        val parts = mutableListOf("FREQ=${freq.key}")
        if (interval > 1) parts += "INTERVAL=$interval"
        when (freq) {
            Freq.Weekly -> if (byDay.isNotEmpty()) parts += "BYDAY=" + byDay.sortedBy { it.value }.joinToString(",") { Recurrence.code(it) }
            Freq.Monthly -> if (monthlyByWeekday) parts += "BYDAY=${Recurrence.nthOfMonth(start)}${Recurrence.code(start.dayOfWeek)}"
            else -> Unit
        }
        if (count != null) parts += "COUNT=$count"
        else if (until != null) parts += "UNTIL=" + Recurrence.formatUntil(until, allDay, zone)
        return parts.joinToString(";")
    }

    /** Préréglage correspondant (« Chaque semaine »…), ou [Repeat.Custom]. */
    fun preset(start: LocalDate): Repeat {
        val singleDay = byDay.isEmpty() || byDay == setOf(start.dayOfWeek)
        return when {
            freq == Freq.Daily && interval == 1 -> Repeat.Daily
            freq == Freq.Weekly && interval == 1 && byDay == Recurrence.weekdays -> Repeat.Weekdays
            freq == Freq.Weekly && interval == 1 && singleDay -> Repeat.Weekly
            freq == Freq.Weekly && interval == 2 && singleDay -> Repeat.Biweekly
            freq == Freq.Monthly && interval == 1 && !monthlyByWeekday -> Repeat.Monthly
            freq == Freq.Yearly && interval == 1 -> Repeat.Yearly
            else -> Repeat.Custom
        }
    }

    /** Résumé en français : « Toutes les 2 semaines le lundi et le jeudi ». */
    fun describe(start: LocalDate, withEnd: Boolean = true): String {
        val base = when (freq) {
            Freq.Daily -> if (interval == 1) "Chaque jour" else "Tous les $interval jours"
            Freq.Weekly -> {
                val days = byDay.ifEmpty { setOf(start.dayOfWeek) }.sortedBy { it.value }
                if (interval == 1 && days.toSet() == Recurrence.weekdays) {
                    "Chaque jour de semaine"
                } else {
                    val head = if (interval == 1) "Chaque semaine" else "Toutes les $interval semaines"
                    "$head " + joinFr(days.map { "le " + it.getDisplayName(TextStyle.FULL, DateMath.FR) })
                }
            }
            Freq.Monthly -> {
                val head = if (interval == 1) "Chaque mois" else "Tous les $interval mois"
                if (monthlyByWeekday) "$head le " + Recurrence.nthLabel(start) else "$head le ${start.dayOfMonth}"
            }
            Freq.Yearly -> {
                val head = if (interval == 1) "Chaque année" else "Tous les $interval ans"
                "$head le " + DateTimeFormatter.ofPattern("d MMMM", DateMath.FR).format(start)
            }
        }
        if (!withEnd) return base
        return base + when {
            count != null -> if (count == 1) ", une fois" else ", $count fois"
            until != null -> ", jusqu'au " + DateMath.shortDate(until)
            else -> ""
        }
    }

    private fun joinFr(items: List<String>): String = when (items.size) {
        0 -> ""
        1 -> items[0]
        else -> items.dropLast(1).joinToString(", ") + " et " + items.last()
    }
}

/** Répétitions proposées en premier dans l'éditeur. */
enum class Repeat(val label: String) {
    Never("Jamais"),
    Daily("Chaque jour"),
    Weekdays("Jours de semaine"),
    Weekly("Chaque semaine"),
    Biweekly("Toutes les 2 semaines"),
    Monthly("Chaque mois"),
    Yearly("Chaque année"),
    Custom("Personnalisée");

    /** Règle du préréglage, en gardant la fin de répétition (date ou nombre). */
    fun toRule(until: LocalDate? = null, count: Int? = null): RRule? = when (this) {
        Never, Custom -> null
        Daily -> RRule(Freq.Daily, until = until, count = count)
        Weekdays -> RRule(Freq.Weekly, byDay = Recurrence.weekdays, until = until, count = count)
        Weekly -> RRule(Freq.Weekly, until = until, count = count)
        Biweekly -> RRule(Freq.Weekly, interval = 2, until = until, count = count)
        Monthly -> RRule(Freq.Monthly, until = until, count = count)
        Yearly -> RRule(Freq.Yearly, until = until, count = count)
    }

    companion object {
        val presets = entries.filter { it != Custom }
    }
}

object Recurrence {
    val weekdays: Set<DayOfWeek> = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)

    private val untilDate = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val untilDateTime = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
    private val codes = mapOf(
        "MO" to DayOfWeek.MONDAY, "TU" to DayOfWeek.TUESDAY, "WE" to DayOfWeek.WEDNESDAY, "TH" to DayOfWeek.THURSDAY,
        "FR" to DayOfWeek.FRIDAY, "SA" to DayOfWeek.SATURDAY, "SU" to DayOfWeek.SUNDAY,
    )

    fun code(d: DayOfWeek): String = codes.entries.first { it.value == d }.key

    /** Rang du jour dans le mois (1 à 4, ou -1 pour « le dernier »). */
    fun nthOfMonth(d: LocalDate): Int {
        val n = (d.dayOfMonth - 1) / 7 + 1
        return if (d.plusWeeks(1).month != d.month) -1 else n
    }

    fun nthLabel(d: LocalDate): String {
        val day = d.dayOfWeek.getDisplayName(TextStyle.FULL, DateMath.FR)
        return when (val n = nthOfMonth(d)) {
            -1 -> "dernier $day"
            1 -> "1er $day"
            else -> "${n}e $day"
        }
    }

    fun formatUntil(until: LocalDate, allDay: Boolean, zone: ZoneId): String =
        if (allDay) untilDate.format(until)
        else untilDateTime.format(until.atTime(23, 59, 59).atZone(zone).withZoneSameInstant(ZoneOffset.UTC))

    private fun parseUntil(v: String): LocalDate? = runCatching { LocalDate.parse(v.take(8), untilDate) }.getOrNull()

    /**
     * Lit une RRULE. Retourne null si elle sort de ce que l'éditeur sait représenter
     * (BYMONTH différent, BYSETPOS, plusieurs jours par mois…) : elle est alors conservée telle quelle.
     */
    fun parse(rrule: String?, start: LocalDate): RRule? {
        if (rrule.isNullOrBlank()) return null
        val p = rrule.removePrefix("RRULE:").split(';')
            .mapNotNull { part -> part.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0].trim().uppercase() to it[1].trim().uppercase() } }
            .toMap().toMutableMap()
        val freqKey = p.remove("FREQ")
        val freq = Freq.entries.firstOrNull { it.key == freqKey } ?: return null
        val interval = p.remove("INTERVAL")?.toIntOrNull()?.coerceAtLeast(1) ?: 1
        val until = p.remove("UNTIL")?.let { parseUntil(it) }
        val count = p.remove("COUNT")?.toIntOrNull()?.takeIf { it > 0 }
        p.remove("WKST")
        val byDayRaw = p.remove("BYDAY")
        val byMonthDay = p.remove("BYMONTHDAY")
        val byMonth = p.remove("BYMONTH")
        if (p.isNotEmpty()) return null
        var rule = RRule(freq, interval, until = until, count = count)
        when (freq) {
            Freq.Daily -> if (byDayRaw != null || byMonthDay != null || byMonth != null) return null
            Freq.Weekly -> {
                if (byMonthDay != null || byMonth != null) return null
                if (byDayRaw != null) {
                    val days = byDayRaw.split(',').map { codes[it.trim()] ?: return null }.toSet()
                    rule = rule.copy(byDay = days)
                }
            }
            Freq.Monthly -> {
                if (byMonth != null) return null
                if (byDayRaw != null) {
                    if (byMonthDay != null || byDayRaw.contains(',')) return null
                    val m = Regex("^([+-]?\\d)([A-Z]{2})$").find(byDayRaw) ?: return null
                    val n = m.groupValues[1].toInt()
                    if (codes[m.groupValues[2]] != start.dayOfWeek) return null
                    val nth = nthOfMonth(start)
                    val plain = (start.dayOfMonth - 1) / 7 + 1
                    if (n != nth && n != plain) return null
                    rule = rule.copy(monthlyByWeekday = true)
                } else if (byMonthDay != null && byMonthDay.toIntOrNull() != start.dayOfMonth) return null
            }
            Freq.Yearly -> {
                if (byDayRaw != null) return null
                if (byMonthDay != null && byMonthDay.toIntOrNull() != start.dayOfMonth) return null
                if (byMonth != null && byMonth.toIntOrNull() != start.monthValue) return null
            }
        }
        return rule
    }

    /** Durée RFC 2445 exigée par CalendarContract pour un événement répété. */
    fun duration(startMillis: Long, endMillis: Long, allDay: Boolean): String {
        val seconds = ((endMillis - startMillis) / 1000).coerceAtLeast(0)
        return if (allDay) "P${(seconds / 86400).coerceAtLeast(1)}D" else "P${seconds}S"
    }

    /** Durée en millisecondes d'une valeur DURATION (P1D, PT1H, P3600S, P1W…). */
    fun parseDuration(d: String?): Long? {
        if (d.isNullOrBlank()) return null
        val m = Regex("^([+-])?P(?:(\\d+)W)?(?:(\\d+)D)?(?:T(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?)?(?:(\\d+)S)?$").find(d.trim().uppercase()) ?: return null
        fun g(i: Int) = m.groupValues[i].toLongOrNull() ?: 0L
        val seconds = g(2) * 7 * 86400 + g(3) * 86400 + g(4) * 3600 + g(5) * 60 + g(6) + g(7)
        return seconds * 1000 * (if (m.groupValues[1] == "-") -1 else 1)
    }

    /** Résumé lisible d'une règle quelconque. */
    fun describe(rrule: String?, start: LocalDate): String {
        if (rrule.isNullOrBlank()) return "Jamais"
        return parse(rrule, start)?.describe(start) ?: "Personnalisée"
    }
}

/** Alertes proposées (minutes avant le début, `null` = aucune). */
object Alerts {
    val timed: List<Int?> = listOf(null, 0, 5, 10, 15, 30, 60, 120, 1440, 2880, 10080)
    /** Pour un événement « toute la journée », l'heure de référence est minuit : 900 = la veille à 9 h. */
    val allDay: List<Int?> = listOf(null, 900, 2340, 9540)

    fun label(minutes: Int?, allDay: Boolean): String = when {
        minutes == null -> "Aucune"
        allDay && minutes == 900 -> "La veille à 9 h"
        allDay && minutes == 2340 -> "2 jours avant à 9 h"
        allDay && minutes == 9540 -> "1 semaine avant à 9 h"
        minutes == 0 -> "Au moment de l'événement"
        minutes < 0 -> "${-minutes} min après"
        minutes % 10080 == 0 -> plural(minutes / 10080, "semaine") + " avant"
        minutes % 1440 == 0 -> plural(minutes / 1440, "jour") + " avant"
        minutes % 60 == 0 -> plural(minutes / 60, "heure") + " avant"
        else -> "$minutes minutes avant"
    }

    private fun plural(n: Int, word: String) = if (n > 1) "$n ${word}s" else "$n $word"
}
