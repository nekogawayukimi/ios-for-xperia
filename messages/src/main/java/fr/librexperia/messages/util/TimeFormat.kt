package fr.librexperia.messages.util

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Dates des listes et des fils, en français. */
object TimeFormat {
    private val FR = Locale.FRENCH
    private val HM = DateTimeFormatter.ofPattern("HH:mm", FR)
    private val SHORT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy", FR)
    private val DAY_MONTH = DateTimeFormatter.ofPattern("d MMM", FR)
    private val DAY_MONTH_YEAR = DateTimeFormatter.ofPattern("d MMM yyyy", FR)

    /** Liste des conversations : « 08:12 », « hier », « mardi », « 12/11/2026 ». */
    fun listStamp(millis: Long, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): String {
        val t = Instant.ofEpochMilli(millis).atZone(zone)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val days = ChronoUnit.DAYS.between(t.toLocalDate(), today)
        return when {
            days <= 0L -> t.format(HM)
            days == 1L -> "hier"
            days < 7L -> t.dayOfWeek.getDisplayName(TextStyle.FULL, FR)
            else -> t.format(SHORT_DATE)
        }
    }

    /** En-tête dans le fil : « Aujourd'hui 08:05 », « Hier 18:20 », « mardi 10:00 », « 12 nov. à 10:00 ». */
    fun threadHeader(millis: Long, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): String {
        val t = Instant.ofEpochMilli(millis).atZone(zone)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val date: LocalDate = t.toLocalDate()
        val days = ChronoUnit.DAYS.between(date, today)
        val hm = t.format(HM)
        return when {
            days <= 0L -> "Aujourd'hui $hm"
            days == 1L -> "Hier $hm"
            days < 7L -> t.dayOfWeek.getDisplayName(TextStyle.FULL, FR).replaceFirstChar { it.uppercase() } + " $hm"
            date.year == today.year -> "${t.format(DAY_MONTH)} à $hm"
            else -> "${t.format(DAY_MONTH_YEAR)} à $hm"
        }
    }

    /** Faut-il afficher un en-tête de date entre deux messages (écart d'une heure ou changement de jour) ? */
    fun needsHeader(previousMillis: Long?, millis: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        if (previousMillis == null) return true
        if (millis - previousMillis >= 60 * 60 * 1000L) return true
        val a = Instant.ofEpochMilli(previousMillis).atZone(zone).toLocalDate()
        val b = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
        return a != b
    }
}
