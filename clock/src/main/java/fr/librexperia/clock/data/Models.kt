package fr.librexperia.clock.data

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlin.math.max

/**
 * Alarme. [days] est un masque de bits : bit 0 = lundi … bit 6 = dimanche.
 * Sans jour coché, l'alarme sonne une seule fois puis se désactive.
 */
data class Alarm(
    val id: Int,
    val hour: Int,
    val minute: Int,
    val days: Int = 0,
    val label: String = "",
    val enabled: Boolean = true,
    val snooze: Boolean = true,
    val vibrate: Boolean = true,
    /** URI de la sonnerie, null = sonnerie d'alarme par défaut du téléphone, [SILENT] = aucune. */
    val sound: String? = null,
    /** Alarme « Réveil », mise en avant en haut de la liste. */
    val isWake: Boolean = false,
    /** Heure (ms depuis l'époque) de la prochaine sonnerie après « Répéter ». */
    val snoozedUntil: Long? = null,
    /** « Ignorer la prochaine » : toute sonnerie prévue jusqu'à cet instant (inclus) est sautée. */
    val skipUntil: Long? = null,
    /** Rappel de l'heure du coucher (alarme Réveil), [sleepGoalMinutes] avant la sonnerie. */
    val bedtimeReminder: Boolean = false,
    val sleepGoalMinutes: Int = 8 * 60,
) {
    val repeating: Boolean get() = days != 0
    fun ringsOn(day: DayOfWeek): Boolean = days and dayBit(day) != 0
    val displayLabel: String get() = label.ifBlank { if (isWake) "Réveil" else "Alarme" }

    companion object {
        const val SILENT = "silent"
        const val WEEKDAYS = 0b0011111
        const val WEEKEND = 0b1100000
        const val EVERY_DAY = 0b1111111
        fun dayBit(day: DayOfWeek): Int = 1 shl (day.value - 1)
    }
}

object AlarmSchedule {
    /** Prochaine sonnerie strictement après [now], ou null si l'alarme est désactivée. */
    fun next(alarm: Alarm, now: ZonedDateTime): ZonedDateTime? {
        if (!alarm.enabled) return null
        val snooze = alarm.snoozedUntil
        if (snooze != null && snooze > now.toInstant().toEpochMilli()) {
            return ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(snooze), now.zone)
        }
        return occurrences(alarm, now).firstOrNull { c ->
            val skip = alarm.skipUntil
            skip == null || c.toInstant().toEpochMilli() > skip
        }
    }

    /** Sonnerie prévue sans tenir compte de « Ignorer la prochaine » ni de la répétition. */
    fun scheduled(alarm: Alarm, now: ZonedDateTime): ZonedDateTime? =
        if (!alarm.enabled) null else occurrences(alarm, now).firstOrNull()

    /** Prochaines occurrences sur 15 jours (assez pour sauter une semaine entière). */
    private fun occurrences(alarm: Alarm, now: ZonedDateTime): Sequence<ZonedDateTime> {
        val time = LocalTime.of(alarm.hour, alarm.minute)
        return (0..15L).asSequence().mapNotNull { offset ->
            val date: LocalDate = now.toLocalDate().plusDays(offset)
            if (alarm.repeating && !alarm.ringsOn(date.dayOfWeek)) return@mapNotNull null
            // ZonedDateTime.of décale l'heure si elle tombe dans un trou de changement d'heure.
            ZonedDateTime.of(date, time, now.zone).takeIf { it.isAfter(now) }
        }
    }

    /** Une sonnerie est-elle actuellement ignorée ? Renvoie l'occurrence sautée. */
    fun skipped(alarm: Alarm, now: ZonedDateTime): ZonedDateTime? {
        val skip = alarm.skipUntil ?: return null
        if (!alarm.enabled || alarm.snoozedUntil != null) return null
        return occurrences(alarm, now).firstOrNull()?.takeIf { it.toInstant().toEpochMilli() <= skip }
    }

    /** Heure du rappel du coucher pour la prochaine sonnerie, si elle est dans le futur. */
    fun bedtime(alarm: Alarm, now: ZonedDateTime): ZonedDateTime? {
        if (!alarm.bedtimeReminder) return null
        val wake = next(alarm, now) ?: return null
        return wake.minusMinutes(alarm.sleepGoalMinutes.toLong()).takeIf { it.isAfter(now) }
    }

    /** Texte de répétition : « Tous les jours », « En semaine », « lun. mer. ven. »… */
    fun repeatText(days: Int): String = when (days) {
        0 -> "Une fois"
        Alarm.EVERY_DAY -> "Tous les jours"
        Alarm.WEEKDAYS -> "En semaine"
        Alarm.WEEKEND -> "Le week-end"
        else -> DayOfWeek.entries.filter { days and Alarm.dayBit(it) != 0 }.joinToString(" ") { SHORT_DAYS[it.ordinal] }
    }

    /** « Dans 7 h 32 min » (arrondi à la minute supérieure). */
    fun inText(from: ZonedDateTime, to: ZonedDateTime): String {
        val totalMin = max(1L, (Duration.between(from, to).seconds + 59) / 60)
        val d = totalMin / (24 * 60)
        val h = (totalMin / 60) % 24
        val m = totalMin % 60
        val parts = buildList {
            if (d > 0) add("$d j")
            if (h > 0) add("$h h")
            if (m > 0 && d == 0L) add("$m min")
        }
        return "Sonnera dans " + parts.joinToString(" ")
    }

    /** « Aujourd'hui », « Demain » ou « mardi ». */
    fun dayText(from: ZonedDateTime, to: ZonedDateTime): String {
        val diff = java.time.temporal.ChronoUnit.DAYS.between(from.toLocalDate(), to.toLocalDate())
        return when (diff) {
            0L -> "Aujourd'hui"
            1L -> "Demain"
            else -> LONG_DAYS[to.dayOfWeek.ordinal]
        }
    }

    val SHORT_DAYS = listOf("lun.", "mar.", "mer.", "jeu.", "ven.", "sam.", "dim.")
    val LONG_DAYS = listOf("lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi", "dimanche")
    val INITIALS = listOf("L", "M", "M", "J", "V", "S", "D")
}

/** Minuteur. En marche, [endAt] (ms depuis l'époque) est renseigné ; en pause, [remainingMs]. */
data class ClockTimer(
    val id: Int,
    val durationMs: Long,
    val label: String = "",
    val endAt: Long? = null,
    val remainingMs: Long = durationMs,
    val sound: String? = null,
) {
    val running: Boolean get() = endAt != null
    fun remaining(now: Long): Long = endAt?.let { max(0L, it - now) } ?: remainingMs
    fun progress(now: Long): Float = if (durationMs <= 0) 0f else (remaining(now).toFloat() / durationMs).coerceIn(0f, 1f)
    fun displayLabel(): String = label.ifBlank { TimeFormat.durationWords(durationMs) }

    fun pause(now: Long): ClockTimer = if (endAt == null) this else copy(endAt = null, remainingMs = remaining(now))
    fun resume(now: Long): ClockTimer = if (endAt != null) this else copy(endAt = now + remainingMs)
}

/** Préréglage récent de minuteur. */
data class TimerPreset(val durationMs: Long, val label: String = "", val sound: String? = null)

/**
 * Chrono. Les instants sont en temps écoulé depuis le démarrage du téléphone
 * (SystemClock.elapsedRealtime), insensible aux changements d'heure.
 */
data class StopwatchState(
    val running: Boolean = false,
    val startedAt: Long = 0L,
    val accumulated: Long = 0L,
    /** Durées des tours terminés, du premier au dernier. */
    val laps: List<Long> = emptyList(),
) {
    val isReset: Boolean get() = !running && accumulated == 0L && laps.isEmpty()
    fun elapsed(now: Long): Long = accumulated + if (running) max(0L, now - startedAt) else 0L
    fun currentLap(now: Long): Long = max(0L, elapsed(now) - laps.sum())

    fun start(now: Long) = if (running) this else copy(running = true, startedAt = now)
    fun stop(now: Long) = if (!running) this else copy(running = false, accumulated = elapsed(now))
    fun lap(now: Long) = if (!running) this else copy(laps = laps + currentLap(now))
    fun reset() = StopwatchState()

    /** Indices du meilleur et du plus lent des tours terminés (à partir de deux tours). */
    fun bestAndWorst(): Pair<Int, Int>? {
        if (laps.size < 2) return null
        val best = laps.indices.minBy { laps[it] }
        val worst = laps.indices.maxBy { laps[it] }
        return if (best == worst) null else best to worst
    }
}

object TimeFormat {
    /** Chrono : « 01:23,45 » ou « 1:02:03,45 ». */
    fun stopwatch(ms: Long): String {
        val cs = (ms / 10) % 100
        val totalS = ms / 1000
        val s = totalS % 60
        val m = (totalS / 60) % 60
        val h = totalS / 3600
        return if (h > 0) "%d:%02d:%02d,%02d".format(h, m, s, cs) else "%02d:%02d,%02d".format(m, s, cs)
    }

    /** Minuteur : secondes arrondies au-dessus, « 4:59 », « 1:00:00 ». */
    fun countdown(ms: Long): String {
        val totalS = (ms + 999) / 1000
        val s = totalS % 60
        val m = (totalS / 60) % 60
        val h = totalS / 3600
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    }

    /** « 1 h 30 min », « 5 min », « 45 s ». */
    fun durationWords(ms: Long): String {
        val totalS = ms / 1000
        val h = totalS / 3600
        val m = (totalS / 60) % 60
        val s = totalS % 60
        return buildList {
            if (h > 0) add("$h h")
            if (m > 0) add("$m min")
            if (s > 0) add("$s s")
        }.joinToString(" ").ifEmpty { "0 s" }
    }

    fun hm(hour: Int, minute: Int): String = "%02d:%02d".format(hour, minute)

    /** Décalage horaire lisible : « +0 h », « −6 h », « +5 h 30 ». */
    fun offset(seconds: Int): String {
        val sign = if (seconds < 0) "−" else "+"
        val abs = kotlin.math.abs(seconds)
        val h = abs / 3600
        val m = (abs / 60) % 60
        return if (m == 0) "$sign$h h" else "$sign$h h ${"%02d".format(m)}"
    }
}
