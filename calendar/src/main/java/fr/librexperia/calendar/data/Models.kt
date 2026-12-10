package fr.librexperia.calendar.data

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Agenda du téléphone (compte Google, Exchange, local…). */
data class AgendaCalendar(
    val id: Long,
    val name: String,
    val color: Int,
    val accountName: String,
    val accountType: String,
    val accessLevel: Int,
    val visible: Boolean,
    val isPrimary: Boolean,
    val ownerAccount: String?,
) {
    /** CAL_ACCESS_CONTRIBUTOR (500) ou plus : on peut créer des événements. */
    val writable: Boolean get() = accessLevel >= 500
}

/** Occurrence d'un événement (une ligne de la table Instances). */
data class Occurrence(
    val eventId: Long,
    val begin: Long,
    val end: Long,
    val startDay: LocalDate,
    val endDay: LocalDate,
    val startMinute: Int,
    val endMinute: Int,
    val title: String,
    val location: String?,
    val allDay: Boolean,
    val color: Int,
    val calendarId: Long,
    val selfStatus: Int,
    val recurring: Boolean,
) {
    fun coversDay(d: LocalDate): Boolean = !d.isBefore(startDay) && !d.isAfter(endDay)

    /** Minutes de début et de fin dans la journée [d] (bornées à 0..1440). */
    fun minutesOn(d: LocalDate): Pair<Int, Int> {
        val s = if (d == startDay) startMinute else 0
        val e = if (d == endDay) endMinute else 1440
        return s to maxOf(e, s)
    }
}

data class Attendee(val name: String?, val email: String, val status: Int, val organizer: Boolean) {
    val display: String get() = name?.takeIf { it.isNotBlank() } ?: email
}

/** Événement complet (table Events + rappels + invités). */
data class EventDetails(
    val id: Long,
    val calendarId: Long,
    val calendarName: String,
    val calendarColor: Int,
    val title: String,
    val location: String?,
    val description: String?,
    val dtStart: Long,
    val dtEnd: Long,
    val allDay: Boolean,
    val timeZone: String?,
    val rrule: String?,
    val organizer: String?,
    val color: Int,
    val reminders: List<Int>,
    val attendees: List<Attendee>,
    val canModify: Boolean,
    val availability: Int = 0,
    val selfStatus: Int = 0,
) {
    val recurring: Boolean get() = !rrule.isNullOrBlank()
}

/** Contenu de l'éditeur d'événement. */
data class EventDraft(
    val title: String = "",
    val location: String = "",
    val notes: String = "",
    val allDay: Boolean = false,
    val start: LocalDateTime,
    val end: LocalDateTime,
    /** Répétition éditable (null = jamais, sauf si [rawRule] est présente). */
    val rule: RRule? = null,
    /** Règle d'origine conservée telle quelle quand l'éditeur ne sait pas la représenter. */
    val rawRule: String? = null,
    val calendarId: Long = -1,
    val attendees: List<String> = emptyList(),
    val alert1: Int? = null,
    val alert2: Int? = null,
    /** Events.AVAILABILITY : 0 occupé, 1 disponible. */
    val availability: Int = 0,
) {
    fun startMillis(zone: ZoneId = ZoneId.systemDefault()): Long =
        if (allDay) start.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        else start.atZone(zone).toInstant().toEpochMilli()

    /** Pour un événement « toute la journée », la fin est le lendemain du dernier jour, à minuit UTC. */
    fun endMillis(zone: ZoneId = ZoneId.systemDefault()): Long =
        if (allDay) end.toLocalDate().plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        else end.atZone(zone).toInstant().toEpochMilli()

    fun rrule(zone: ZoneId = ZoneId.systemDefault()): String? =
        rawRule ?: rule?.format(start.toLocalDate(), allDay, zone)

    val repeats: Boolean get() = rule != null || rawRule != null

    /** Libellé de la répétition affiché dans l'éditeur. */
    fun repeatLabel(): String = when {
        rawRule != null -> "Personnalisée"
        rule == null -> Repeat.Never.label
        else -> rule.preset(start.toLocalDate()).let { if (it == Repeat.Custom) rule.describe(start.toLocalDate(), withEnd = false) else it.label }
    }

    val isValid: Boolean get() = if (allDay) !end.toLocalDate().isBefore(start.toLocalDate()) else !end.isBefore(start)

    companion object {
        /** Nouvel événement de [minutes] minutes, à l'heure suivante (ou à [at] si fourni). */
        fun new(day: LocalDate, at: LocalDateTime? = null, now: LocalDateTime = LocalDateTime.now(), minutes: Int = 60): EventDraft {
            val start = at ?: if (day == now.toLocalDate()) now.withMinute(0).withSecond(0).withNano(0).plusHours(1)
            else day.atTime(9, 0)
            return EventDraft(start = start, end = start.plusMinutes(minutes.toLong()))
        }

        fun fromDetails(e: EventDetails, instanceBegin: Long?, instanceEnd: Long?, zone: ZoneId = ZoneId.systemDefault()): EventDraft {
            val begin = instanceBegin ?: e.dtStart
            val end = instanceEnd ?: e.dtEnd
            val start: LocalDateTime
            val stop: LocalDateTime
            if (e.allDay) {
                start = Instant.ofEpochMilli(begin).atZone(ZoneOffset.UTC).toLocalDate().atStartOfDay()
                val lastDay = Instant.ofEpochMilli(maxOf(end - 1, begin)).atZone(ZoneOffset.UTC).toLocalDate()
                stop = lastDay.atStartOfDay()
            } else {
                start = Instant.ofEpochMilli(begin).atZone(zone).toLocalDateTime()
                stop = Instant.ofEpochMilli(end).atZone(zone).toLocalDateTime()
            }
            val alerts = e.reminders.sorted()
            return EventDraft(
                title = e.title,
                location = e.location.orEmpty(),
                notes = e.description.orEmpty(),
                allDay = e.allDay,
                start = start,
                end = stop,
                rule = Recurrence.parse(e.rrule, start.toLocalDate()),
                rawRule = e.rrule?.takeIf { Recurrence.parse(it, start.toLocalDate()) == null },
                calendarId = e.calendarId,
                attendees = e.attendees.filter { !it.organizer }.map { it.email },
                alert1 = alerts.getOrNull(0),
                alert2 = alerts.getOrNull(1),
                availability = e.availability,
            )
        }
    }
}

/** Couleur d'événement adoucie pour le mode sombre (mélange avec du blanc). */
fun softenColor(argb: Int, dark: Boolean): Int {
    if (!dark) return argb or (0xFF shl 24)
    val r = (argb shr 16) and 0xFF
    val g = (argb shr 8) and 0xFF
    val b = argb and 0xFF
    fun mix(c: Int) = (c + (255 - c) * 0.35f).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (mix(r) shl 16) or (mix(g) shl 8) or mix(b)
}
