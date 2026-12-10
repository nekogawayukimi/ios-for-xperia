package fr.librexperia.calendar.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

class DateMathTest {
    @Test
    fun julianDays() {
        assertEquals(2440588, DateMath.toJulian(LocalDate.of(1970, 1, 1)))
        val d = LocalDate.of(2026, 12, 10)
        assertEquals(d, DateMath.fromJulian(DateMath.toJulian(d)))
    }

    @Test
    fun monthGridStartsOnMonday() {
        // Décembre 2026 commence un mardi : une case vide.
        val cells = DateMath.monthCells(YearMonth.of(2026, 12))
        assertNull(cells[0])
        assertEquals(LocalDate.of(2026, 12, 1), cells[1])
        assertEquals(0, cells.size % 7)
        assertEquals(31, cells.count { it != null })
        // Février 2027 commence un lundi.
        assertEquals(LocalDate.of(2027, 2, 1), DateMath.monthCells(YearMonth.of(2027, 2))[0])
    }

    @Test
    fun weekStartAndNumber() {
        assertEquals(LocalDate.of(2026, 12, 7), DateMath.weekStart(LocalDate.of(2026, 12, 10)))
        assertEquals(LocalDate.of(2026, 12, 7), DateMath.weekStart(LocalDate.of(2026, 12, 7)))
        assertEquals(LocalDate.of(2026, 12, 7), DateMath.weekStart(LocalDate.of(2026, 12, 13)))
        assertEquals(50, DateMath.weekNumber(LocalDate.of(2026, 12, 10)))
    }

    @Test
    fun frenchLabels() {
        val today = LocalDate.of(2026, 12, 10)
        assertEquals("Jeudi 10 décembre", DateMath.longDate(today, today))
        assertEquals("Décembre", DateMath.monthName(YearMonth.of(2026, 12)))
        assertTrue(DateMath.relativeDay(today.plusDays(1), today).startsWith("Demain"))
    }
}

class DayLayoutTest {
    @Test
    fun separateEventsUseOneColumn() {
        val slots = DayLayout.layout(listOf(600 to 660, 720 to 780))
        assertEquals(listOf(DayLayout.Slot(0, 1), DayLayout.Slot(0, 1)), slots)
    }

    @Test
    fun overlappingEventsShareColumns() {
        val slots = DayLayout.layout(listOf(600 to 720, 630 to 690, 700 to 760, 800 to 860))
        assertEquals(0, slots[0].column)
        assertEquals(1, slots[1].column)
        assertEquals(1, slots[2].column) // réutilise la colonne libérée à 690
        assertEquals(2, slots[0].columns)
        assertEquals(2, slots[2].columns)
        assertEquals(DayLayout.Slot(0, 1), slots[3])
    }
}

class RecurrenceTest {
    @Test
    fun parsesSimpleRules() {
        assertEquals(Repeat.Never, Recurrence.parse(null).first)
        assertEquals(Repeat.Daily, Recurrence.parse("FREQ=DAILY").first)
        assertEquals(Repeat.Weekly, Recurrence.parse("FREQ=WEEKLY;BYDAY=TH;WKST=MO").first)
        assertEquals(Repeat.Biweekly, Recurrence.parse("FREQ=WEEKLY;INTERVAL=2;BYDAY=MO").first)
        assertEquals(Repeat.Weekdays, Recurrence.parse("FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR").first)
        assertEquals(Repeat.Yearly, Recurrence.parse("FREQ=YEARLY").first)
        assertEquals(Repeat.Custom, Recurrence.parse("FREQ=MONTHLY;BYDAY=2TU").first)
        assertEquals(Repeat.Custom, Recurrence.parse("FREQ=DAILY;COUNT=5").first)
    }

    @Test
    fun untilRoundTrip() {
        val (r, until) = Recurrence.parse("FREQ=WEEKLY;UNTIL=20270131T225959Z")
        assertEquals(Repeat.Weekly, r)
        assertEquals(LocalDate.of(2027, 1, 31), until)
        assertEquals("FREQ=DAILY;UNTIL=20270105", Recurrence.build(Repeat.Daily, LocalDate.of(2027, 1, 5), allDay = true))
        assertEquals(
            "FREQ=DAILY;UNTIL=20270105T225959Z",
            Recurrence.build(Repeat.Daily, LocalDate.of(2027, 1, 5), allDay = false, zone = ZoneId.of("Europe/Paris")),
        )
        assertNull(Recurrence.build(Repeat.Never, null, false))
    }

    @Test
    fun durations() {
        assertEquals("P3600S", Recurrence.duration(0, 3_600_000, false))
        assertEquals("P1D", Recurrence.duration(0, 86_400_000, true))
        assertEquals(3_600_000L, Recurrence.parseDuration("PT1H"))
        assertEquals(3_600_000L, Recurrence.parseDuration("P3600S"))
        assertEquals(86_400_000L, Recurrence.parseDuration("P1D"))
        assertEquals(7 * 86_400_000L, Recurrence.parseDuration("P1W"))
    }

    @Test
    fun alertLabels() {
        assertEquals("Aucune", Alerts.label(null, false))
        assertEquals("15 minutes avant", Alerts.label(15, false))
        assertEquals("1 heure avant", Alerts.label(60, false))
        assertEquals("2 jours avant", Alerts.label(2880, false))
        assertEquals("La veille à 9 h", Alerts.label(900, true))
    }
}

class EventDraftTest {
    @Test
    fun allDayUsesUtcMidnightAndExclusiveEnd() {
        val d = EventDraft(allDay = true, start = LocalDateTime.of(2026, 12, 12, 0, 0), end = LocalDateTime.of(2026, 12, 13, 0, 0))
        assertEquals(LocalDate.of(2026, 12, 12).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), d.startMillis())
        assertEquals(LocalDate.of(2026, 12, 14).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), d.endMillis())
    }

    @Test
    fun newEventStartsAtNextHour() {
        val now = LocalDateTime.of(2026, 12, 10, 13, 46)
        val d = EventDraft.new(now.toLocalDate(), now = now)
        assertEquals(LocalDateTime.of(2026, 12, 10, 14, 0), d.start)
        assertEquals(LocalDateTime.of(2026, 12, 10, 15, 0), d.end)
        assertEquals(LocalDateTime.of(2026, 12, 12, 9, 0), EventDraft.new(LocalDate.of(2026, 12, 12), now = now).start)
    }

    @Test
    fun validity() {
        val s = LocalDateTime.of(2026, 12, 10, 10, 0)
        assertTrue(EventDraft(start = s, end = s.plusHours(1)).isValid)
        assertFalse(EventDraft(start = s, end = s.minusMinutes(5)).isValid)
    }

    @Test
    fun softenedColorIsOpaqueAndLighter() {
        val c = softenColor(0xFF0000AA.toInt(), dark = true)
        assertEquals(0xFF, (c ushr 24) and 0xFF)
        assertTrue((c and 0xFF) > 0xAA)
    }
}
