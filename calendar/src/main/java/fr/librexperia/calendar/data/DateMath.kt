package fr.librexperia.calendar.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.IsoFields
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** Calculs de dates de l'agenda (semaine du lundi au dimanche, libellés en français). */
object DateMath {
    /** Jour julien du 1er janvier 1970, utilisé par les colonnes START_DAY/END_DAY de CalendarContract. */
    const val JULIAN_EPOCH = 2440588

    val FR: Locale = Locale.FRENCH

    fun toJulian(d: LocalDate): Int = (d.toEpochDay() + JULIAN_EPOCH).toInt()
    fun fromJulian(j: Int): LocalDate = LocalDate.ofEpochDay((j - JULIAN_EPOCH).toLong())

    /** Premier jour de la semaine (lundi par défaut, dimanche en option). */
    @Volatile
    var firstDay: DayOfWeek = DayOfWeek.MONDAY

    fun weekStart(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(firstDay))
    fun weekDays(d: LocalDate): List<LocalDate> = weekStart(d).let { s -> List(7) { s.plusDays(it.toLong()) } }
    fun weekNumber(d: LocalDate): Int = d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)

    /**
     * Cases de la grille d'un mois : des `null` avant le 1er (le lundi est la première
     * colonne), puis les jours du mois, complétées par des `null` jusqu'à un multiple de 7.
     */
    fun monthCells(month: YearMonth): List<LocalDate?> {
        val lead = (month.atDay(1).dayOfWeek.value - firstDay.value + 7) % 7
        val cells = ArrayList<LocalDate?>(42)
        repeat(lead) { cells.add(null) }
        for (day in 1..month.lengthOfMonth()) cells.add(month.atDay(day))
        while (cells.size % 7 != 0) cells.add(null)
        return cells
    }

    private val letters = listOf("L", "M", "M", "J", "V", "S", "D")

    /** Jours de la semaine dans l'ordre d'affichage. */
    fun weekOrder(): List<DayOfWeek> = List(7) { firstDay.plus(it.toLong()) }

    /** Initiales des jours dans l'ordre d'affichage. */
    val dayLetters: List<String> get() = weekOrder().map { letters[it.value - 1] }

    fun isWeekend(d: DayOfWeek): Boolean = d == DayOfWeek.SATURDAY || d == DayOfWeek.SUNDAY

    private fun cap(s: String) = s.replaceFirstChar { it.titlecase(FR) }

    fun monthName(m: YearMonth): String = cap(m.month.getDisplayName(TextStyle.FULL_STANDALONE, FR))
    fun monthShort(m: YearMonth): String = cap(m.month.getDisplayName(TextStyle.SHORT_STANDALONE, FR))
    fun dayName(d: LocalDate): String = cap(d.dayOfWeek.getDisplayName(TextStyle.FULL, FR))

    private val longFmt = DateTimeFormatter.ofPattern("EEEE d MMMM", FR)
    private val longYearFmt = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", FR)
    private val shortFmt = DateTimeFormatter.ofPattern("d MMM yyyy", FR)
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm", FR)

    /** « Jeudi 10 décembre » (année ajoutée si ce n'est pas l'année en cours). */
    fun longDate(d: LocalDate, today: LocalDate = LocalDate.now()): String =
        cap((if (d.year == today.year) longFmt else longYearFmt).format(d))

    /** « 12 déc. 2026 ». */
    fun shortDate(d: LocalDate): String = shortFmt.format(d)

    fun time(t: LocalDateTime): String = timeFmt.format(t)
    fun time(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        timeFmt.format(java.time.Instant.ofEpochMilli(millis).atZone(zone))

    /** Libellé relatif utilisé dans la liste : « Aujourd'hui », « Demain », sinon la date longue. */
    fun relativeDay(d: LocalDate, today: LocalDate = LocalDate.now()): String = when (d) {
        today -> "Aujourd'hui · " + longDate(d, today)
        today.plusDays(1) -> "Demain · " + longDate(d, today)
        today.minusDays(1) -> "Hier · " + longDate(d, today)
        else -> longDate(d, today)
    }

    fun hourLabel(h: Int): String = "$h h"
}

/** Place les événements d'une journée en colonnes quand ils se chevauchent. */
object DayLayout {
    data class Slot(val column: Int, val columns: Int)

    /**
     * [items] : paires (minute de début, minute de fin) dans la journée.
     * Retourne pour chaque élément (dans le même ordre) sa colonne et le nombre de colonnes
     * de son groupe de chevauchement.
     */
    fun layout(items: List<Pair<Int, Int>>, minDuration: Int = 20): List<Slot> {
        if (items.isEmpty()) return emptyList()
        val order = items.indices.sortedWith(compareBy({ items[it].first }, { -(items[it].second - items[it].first) }))
        val column = IntArray(items.size)
        val groupOf = IntArray(items.size)
        val groupColumns = ArrayList<Int>()
        val columnEnds = ArrayList<Int>()
        var groupEnd = Int.MIN_VALUE
        var group = -1
        for (i in order) {
            val start = items[i].first
            val end = maxOf(items[i].second, start + minDuration)
            if (start >= groupEnd) {
                group++
                groupColumns.add(0)
                columnEnds.clear()
            }
            var col = columnEnds.indexOfFirst { it <= start }
            if (col == -1) {
                col = columnEnds.size
                columnEnds.add(end)
            } else {
                columnEnds[col] = end
            }
            column[i] = col
            groupOf[i] = group
            groupColumns[group] = maxOf(groupColumns[group], columnEnds.size)
            groupEnd = maxOf(groupEnd, end)
        }
        return items.indices.map { Slot(column[it], groupColumns[groupOf[it]]) }
    }
}
