package fr.librexperia.calendar.data

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Événement lu dans un fichier iCalendar (.ics). Les bornes sont en millisecondes. */
data class IcsEvent(
    val title: String,
    val location: String,
    val description: String,
    val allDay: Boolean,
    val start: Long,
    val end: Long,
    val rrule: String?,
) {
    /** Brouillon d'éditeur correspondant (fin exclusive pour « toute la journée »). */
    fun toDraft(zone: ZoneId = ZoneId.systemDefault()): EventDraft {
        val s: LocalDateTime
        val e: LocalDateTime
        if (allDay) {
            s = Instant.ofEpochMilli(start).atZone(ZoneOffset.UTC).toLocalDate().atStartOfDay()
            e = Instant.ofEpochMilli(maxOf(end - 1, start)).atZone(ZoneOffset.UTC).toLocalDate().atStartOfDay()
        } else {
            s = Instant.ofEpochMilli(start).atZone(zone).toLocalDateTime()
            e = Instant.ofEpochMilli(end).atZone(zone).toLocalDateTime()
        }
        val rule = Recurrence.parse(rrule, s.toLocalDate())
        return EventDraft(
            title = title, location = location, notes = description, allDay = allDay, start = s, end = e,
            rule = rule, rawRule = rrule?.takeIf { rule == null },
        )
    }
}

/** Lecture et écriture minimales du format iCalendar (RFC 5545) pour le partage d'événements. */
object Ics {
    private val utc = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
    private val local = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
    private val date = DateTimeFormatter.ofPattern("yyyyMMdd")

    fun escape(s: String): String = s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\r\n", "\\n").replace("\n", "\\n")

    fun unescape(s: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (val n = s[i + 1]) {
                    'n', 'N' -> out.append('\n')
                    else -> out.append(n)
                }
                i += 2
            } else {
                out.append(c)
                i++
            }
        }
        return out.toString()
    }

    /** Coupe les lignes longues (75 caractères, suite précédée d'une espace). */
    private fun fold(line: String): String {
        if (line.length <= 74) return line
        val sb = StringBuilder(line.substring(0, 74))
        var i = 74
        while (i < line.length) {
            sb.append("\r\n ").append(line.substring(i, minOf(line.length, i + 73)))
            i += 73
        }
        return sb.toString()
    }

    fun export(
        title: String,
        location: String?,
        description: String?,
        allDay: Boolean,
        start: Long,
        end: Long,
        rrule: String?,
        uid: String,
        now: Long = System.currentTimeMillis(),
    ): String {
        val lines = mutableListOf(
            "BEGIN:VCALENDAR",
            "VERSION:2.0",
            "PRODID:-//Libre Xperia//Agenda//FR",
            "METHOD:PUBLISH",
            "BEGIN:VEVENT",
            "UID:$uid",
            "DTSTAMP:" + utc.format(Instant.ofEpochMilli(now).atZone(ZoneOffset.UTC)),
        )
        if (allDay) {
            lines += "DTSTART;VALUE=DATE:" + date.format(Instant.ofEpochMilli(start).atZone(ZoneOffset.UTC))
            lines += "DTEND;VALUE=DATE:" + date.format(Instant.ofEpochMilli(maxOf(end, start + 86_400_000L)).atZone(ZoneOffset.UTC))
        } else {
            lines += "DTSTART:" + utc.format(Instant.ofEpochMilli(start).atZone(ZoneOffset.UTC))
            lines += "DTEND:" + utc.format(Instant.ofEpochMilli(end).atZone(ZoneOffset.UTC))
        }
        lines += "SUMMARY:" + escape(title)
        if (!location.isNullOrBlank()) lines += "LOCATION:" + escape(location)
        if (!description.isNullOrBlank()) lines += "DESCRIPTION:" + escape(description)
        if (!rrule.isNullOrBlank()) lines += "RRULE:" + rrule.removePrefix("RRULE:")
        lines += "END:VEVENT"
        lines += "END:VCALENDAR"
        return lines.joinToString("\r\n") { fold(it) } + "\r\n"
    }

    private data class Prop(val name: String, val params: Map<String, String>, val value: String)

    private fun prop(line: String): Prop? {
        // Le séparateur nom/valeur est le premier « : » hors guillemets.
        var quoted = false
        var idx = -1
        for (i in line.indices) {
            val c = line[i]
            if (c == '"') quoted = !quoted
            if (c == ':' && !quoted) { idx = i; break }
        }
        if (idx <= 0) return null
        val head = line.substring(0, idx).split(';')
        val params = head.drop(1).mapNotNull { p -> p.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0].uppercase() to it[1].trim('"') } }.toMap()
        return Prop(head[0].uppercase(), params, line.substring(idx + 1))
    }

    /** Instant (ms) et « date seule » d'une valeur DTSTART/DTEND. */
    private fun time(p: Prop, zone: ZoneId): Pair<Long, Boolean>? = runCatching {
        val v = p.value.trim()
        when {
            p.params["VALUE"] == "DATE" || v.length == 8 ->
                LocalDate.parse(v.take(8), date).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() to true
            v.endsWith("Z") -> LocalDateTime.parse(v.dropLast(1), local).toInstant(ZoneOffset.UTC).toEpochMilli() to false
            else -> {
                val z = p.params["TZID"]?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: zone
                LocalDateTime.parse(v.take(15), local).atZone(z).toInstant().toEpochMilli() to false
            }
        }
    }.getOrNull()

    fun parse(text: String, zone: ZoneId = ZoneId.systemDefault()): List<IcsEvent> {
        val unfolded = text.replace("\r\n", "\n").replace("\r", "\n").replace(Regex("\n[ \t]"), "")
        val events = ArrayList<IcsEvent>()
        var inEvent = false
        var depth = 0
        var props = ArrayList<Prop>()
        for (raw in unfolded.split('\n')) {
            val line = raw.trimEnd()
            if (line.isEmpty()) continue
            when {
                line.equals("BEGIN:VEVENT", true) -> { inEvent = true; depth = 0; props = ArrayList() }
                inEvent && line.startsWith("BEGIN:", true) -> depth++ // VALARM… ignorés
                inEvent && line.equals("END:VEVENT", true) -> {
                    inEvent = false
                    build(props, zone)?.let(events::add)
                }
                inEvent && line.startsWith("END:", true) -> depth--
                inEvent && depth == 0 -> prop(line)?.let(props::add)
            }
        }
        return events
    }

    private fun build(props: List<Prop>, zone: ZoneId): IcsEvent? {
        fun first(name: String) = props.firstOrNull { it.name == name }
        val (start, allDay) = first("DTSTART")?.let { time(it, zone) } ?: return null
        val end = first("DTEND")?.let { time(it, zone)?.first }
            ?: first("DURATION")?.let { Recurrence.parseDuration(it.value)?.let { d -> start + d } }
            ?: (start + if (allDay) 86_400_000L else 3_600_000L)
        if (first("STATUS")?.value?.trim().equals("CANCELLED", true)) return null
        return IcsEvent(
            title = first("SUMMARY")?.value?.let(::unescape)?.trim().orEmpty(),
            location = first("LOCATION")?.value?.let(::unescape)?.trim().orEmpty(),
            description = first("DESCRIPTION")?.value?.let(::unescape)?.trim().orEmpty(),
            allDay = allDay,
            start = start,
            end = maxOf(end, start),
            rrule = first("RRULE")?.value?.trim()?.takeIf { it.isNotEmpty() },
        )
    }
}
