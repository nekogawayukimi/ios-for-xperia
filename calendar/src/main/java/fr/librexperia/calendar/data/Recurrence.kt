package fr.librexperia.calendar.data

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Répétitions proposées dans l'éditeur, traduites en règles RFC 5545 (RRULE). */
enum class Repeat(val label: String, val rule: String?) {
    Never("Jamais", null),
    Daily("Chaque jour", "FREQ=DAILY"),
    Weekdays("Jours de semaine", "FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR"),
    Weekly("Chaque semaine", "FREQ=WEEKLY"),
    Biweekly("Toutes les 2 semaines", "FREQ=WEEKLY;INTERVAL=2"),
    Monthly("Chaque mois", "FREQ=MONTHLY"),
    Yearly("Chaque année", "FREQ=YEARLY"),
    Custom("Personnalisée", null);

    companion object {
        val choices = entries.filter { it != Custom }
    }
}

object Recurrence {
    private val untilDate = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val untilDateTime = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")

    private fun parts(rrule: String): Map<String, String> = rrule.split(';')
        .mapNotNull { p -> p.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0].trim().uppercase() to it[1].trim().uppercase() } }
        .toMap()

    /** Reconnaît une règle simple ; les autres règles (BYMONTHDAY, COUNT…) sont « Personnalisée ». */
    fun parse(rrule: String?): Pair<Repeat, LocalDate?> {
        if (rrule.isNullOrBlank()) return Repeat.Never to null
        val p = parts(rrule).toMutableMap()
        val until = p.remove("UNTIL")?.let { parseUntil(it) }
        p.remove("WKST")
        if (p.containsKey("COUNT")) return Repeat.Custom to null
        val interval = p.remove("INTERVAL")?.toIntOrNull() ?: 1
        val freq = p.remove("FREQ")
        val byDay = p.remove("BYDAY")
        val rest = p.isEmpty()
        val r = when {
            !rest -> Repeat.Custom
            freq == "DAILY" && interval == 1 && byDay == null -> Repeat.Daily
            freq == "WEEKLY" && interval == 1 && byDay != null && byDay.split(',').toSet() == setOf("MO", "TU", "WE", "TH", "FR") -> Repeat.Weekdays
            freq == "WEEKLY" && interval == 1 && (byDay == null || !byDay.contains(',')) -> Repeat.Weekly
            freq == "WEEKLY" && interval == 2 && (byDay == null || !byDay.contains(',')) -> Repeat.Biweekly
            freq == "MONTHLY" && interval == 1 && byDay == null -> Repeat.Monthly
            freq == "YEARLY" && interval == 1 && byDay == null -> Repeat.Yearly
            else -> Repeat.Custom
        }
        return r to (if (r == Repeat.Custom) null else until)
    }

    private fun parseUntil(v: String): LocalDate? = runCatching { LocalDate.parse(v.take(8), untilDate) }.getOrNull()

    /**
     * Construit la RRULE. [until] est le dernier jour inclus : date seule pour un événement
     * « toute la journée », fin de ce jour en heure locale convertie en UTC sinon.
     */
    fun build(repeat: Repeat, until: LocalDate?, allDay: Boolean, zone: ZoneId = ZoneId.systemDefault()): String? {
        val base = repeat.rule ?: return null
        if (until == null) return base
        val u = if (allDay) untilDate.format(until)
        else untilDateTime.format(until.atTime(23, 59, 59).atZone(zone).withZoneSameInstant(ZoneOffset.UTC))
        return "$base;UNTIL=$u"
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

    /** Résumé lisible d'une règle, y compris personnalisée. */
    fun describe(rrule: String?): String {
        val (r, until) = parse(rrule)
        val base = if (r == Repeat.Custom) "Personnalisée" else r.label
        return if (until != null) "$base, jusqu'au ${DateMath.shortDate(until)}" else base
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
