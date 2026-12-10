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

    /** « 08:05 ». */
    fun hm(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String = Instant.ofEpochMilli(millis).atZone(zone).format(HM)

    /** Envoi programmé : « aujourd'hui à 19:00 », « demain à 08:00 », « lundi 15 déc. à 09:30 ». */
    fun scheduled(millis: Long, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): String {
        val t = Instant.ofEpochMilli(millis).atZone(zone)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val days = ChronoUnit.DAYS.between(today, t.toLocalDate())
        val hm = t.format(HM)
        return when (days) {
            0L -> "aujourd'hui à $hm"
            1L -> "demain à $hm"
            else -> t.dayOfWeek.getDisplayName(TextStyle.FULL, FR) + " " + t.format(DAY_MONTH) + " à " + hm
        }
    }

    /** Choix rapides pour « Envoyer plus tard » : (libellé, instant). */
    fun quickSchedules(now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): List<Pair<String, Long>> {
        val n = Instant.ofEpochMilli(now).atZone(zone)
        val inHour = n.plusHours(1).withSecond(0).withNano(0)
        val tonight = n.toLocalDate().atTime(19, 0).atZone(zone)
        val tomorrow = n.toLocalDate().plusDays(1).atTime(8, 0).atZone(zone)
        return buildList {
            add("Dans 1 heure" to inHour.toInstant().toEpochMilli())
            if (n.isBefore(tonight.minusMinutes(30))) add("Ce soir à 19:00" to tonight.toInstant().toEpochMilli())
            add("Demain à 08:00" to tomorrow.toInstant().toEpochMilli())
        }
    }

    /** Jours restants avant suppression définitive (corbeille de 30 jours). */
    fun daysLeft(deletedAt: Long, retentionMs: Long, now: Long = System.currentTimeMillis()): Int =
        (((deletedAt + retentionMs - now).coerceAtLeast(0) + 86_399_999L) / 86_400_000L).toInt()
}
