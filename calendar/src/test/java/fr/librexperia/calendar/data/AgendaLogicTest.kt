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
    private val thu = LocalDate.of(2026, 12, 10) // 2e jeudi de décembre

    @Test
    fun parsesSimpleRules() {
        assertNull(Recurrence.parse(null, thu))
        assertEquals(Repeat.Daily, Recurrence.parse("FREQ=DAILY", thu)!!.preset(thu))
        assertEquals(Repeat.Weekly, Recurrence.parse("FREQ=WEEKLY;BYDAY=TH;WKST=MO", thu)!!.preset(thu))
        assertEquals(Repeat.Biweekly, Recurrence.parse("FREQ=WEEKLY;INTERVAL=2;BYDAY=TH", thu)!!.preset(thu))
        assertEquals(Repeat.Weekdays, Recurrence.parse("FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR", thu)!!.preset(thu))
        assertEquals(Repeat.Yearly, Recurrence.parse("FREQ=YEARLY", thu)!!.preset(thu))
        assertEquals(Repeat.Monthly, Recurrence.parse("FREQ=MONTHLY;BYMONTHDAY=10", thu)!!.preset(thu))
    }

    @Test
    fun customRules() {
        val r = Recurrence.parse("FREQ=MONTHLY;BYDAY=2TH;COUNT=5", thu)!!
        assertTrue(r.monthlyByWeekday)
        assertEquals(5, r.count)
        assertEquals(Repeat.Custom, r.preset(thu))
        assertEquals("Chaque mois le 2e jeudi, 5 fois", r.describe(thu))
        assertEquals("FREQ=MONTHLY;BYDAY=2TH;COUNT=5", r.format(thu, allDay = false))
        val w = RRule(Freq.Weekly, interval = 3, byDay = setOf(java.time.DayOfWeek.THURSDAY, java.time.DayOfWeek.MONDAY))
        assertEquals("FREQ=WEEKLY;INTERVAL=3;BYDAY=MO,TH", w.format(thu, false))
        assertEquals("Toutes les 3 semaines le lundi et le jeudi", w.describe(thu))
        assertEquals("Tous les 4 jours", RRule(Freq.Daily, interval = 4).describe(thu))
        // Dernier jeudi du mois.
        assertEquals("FREQ=MONTHLY;BYDAY=-1TH", RRule(Freq.Monthly, monthlyByWeekday = true).format(LocalDate.of(2026, 12, 31), false))
    }

    @Test
    fun unsupportedRulesAreKeptRaw() {
        assertNull(Recurrence.parse("FREQ=MONTHLY;BYDAY=MO,TU", thu))
        assertNull(Recurrence.parse("FREQ=YEARLY;BYMONTH=3", thu))
        assertNull(Recurrence.parse("FREQ=MONTHLY;BYSETPOS=-1;BYDAY=MO", thu))
        assertEquals("Personnalisée", Recurrence.describe("FREQ=HOURLY", thu))
    }

    @Test
    fun untilRoundTrip() {
        val r = Recurrence.parse("FREQ=WEEKLY;UNTIL=20270131T225959Z", thu)!!
        assertEquals(LocalDate.of(2027, 1, 31), r.until)
        assertEquals("FREQ=DAILY;UNTIL=20270105", Repeat.Daily.toRule(until = LocalDate.of(2027, 1, 5))!!.format(thu, allDay = true))
        assertEquals(
            "FREQ=DAILY;UNTIL=20270105T225959Z",
            Repeat.Daily.toRule(until = LocalDate.of(2027, 1, 5))!!.format(thu, allDay = false, zone = ZoneId.of("Europe/Paris")),
        )
        assertNull(Repeat.Never.toRule())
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

class IcsTest {
    @Test
    fun exportThenParse() {
        val start = LocalDateTime.of(2026, 12, 12, 20, 0).atZone(ZoneId.of("Europe/Paris")).toInstant().toEpochMilli()
        val text = Ics.export("Dîner, chez Léa; tard", "12 rue X", "Ligne 1\nLigne 2", false, start, start + 3 * 3_600_000L, "FREQ=WEEKLY", "abc@libre", now = 0)
        assertTrue(text.contains("SUMMARY:Dîner\\, chez Léa\\; tard"))
        val e = Ics.parse(text).single()
        assertEquals("Dîner, chez Léa; tard", e.title)
        assertEquals("Ligne 1\nLigne 2", e.description)
        assertEquals(start, e.start)
        assertEquals(start + 3 * 3_600_000L, e.end)
        assertEquals("FREQ=WEEKLY", e.rrule)
        assertFalse(e.allDay)
    }

    @Test
    fun parsesAllDayTzidAndFolding() {
        val text = "BEGIN:VCALENDAR\r\nBEGIN:VEVENT\r\nDTSTART;VALUE=DATE:20261224\r\nDTEND;VALUE=DATE:20261226\r\nSUMMARY:Vac\r\n ances\r\nBEGIN:VALARM\r\nSUMMARY:ignoré\r\nEND:VALARM\r\nEND:VEVENT\r\n" +
            "BEGIN:VEVENT\r\nDTSTART;TZID=Europe/Paris:20261210T100000\r\nDURATION:PT30M\r\nSUMMARY:Point\r\nEND:VEVENT\r\nEND:VCALENDAR\r\n"
        val list = Ics.parse(text)
        assertEquals(2, list.size)
        assertEquals("Vacances", list[0].title)
        assertTrue(list[0].allDay)
        val d = list[0].toDraft()
        assertEquals(LocalDate.of(2026, 12, 24), d.start.toLocalDate())
        assertEquals(LocalDate.of(2026, 12, 25), d.end.toLocalDate())
        val paris = LocalDateTime.of(2026, 12, 10, 10, 0).atZone(ZoneId.of("Europe/Paris")).toInstant().toEpochMilli()
        assertEquals(paris, list[1].start)
        assertEquals(paris + 1_800_000L, list[1].end)
    }
}

class WeekStartTest {
    @Test
    fun sundayFirst() {
        try {
            DateMath.firstDay = java.time.DayOfWeek.SUNDAY
            // Décembre 2026 commence un mardi : 2 cases vides avant (dimanche, lundi).
            val cells = DateMath.monthCells(YearMonth.of(2026, 12))
            assertNull(cells[1])
            assertEquals(LocalDate.of(2026, 12, 1), cells[2])
            assertEquals("D", DateMath.dayLetters.first())
            assertEquals(LocalDate.of(2026, 12, 6), DateMath.weekStart(LocalDate.of(2026, 12, 10)))
        } finally {
            DateMath.firstDay = java.time.DayOfWeek.MONDAY
        }
        assertEquals(LocalDate.of(2026, 12, 7), DateMath.weekStart(LocalDate.of(2026, 12, 10)))
    }

    @Test
    fun repeatEndByCount() {
        val start = LocalDate.of(2026, 12, 10)
        val rule = Repeat.Weekly.toRule(count = 5)!!
        assertEquals("FREQ=WEEKLY;COUNT=5", rule.format(start, allDay = true))
        assertEquals("Chaque semaine le jeudi, 5 fois", rule.describe(start))
        assertEquals(rule, Recurrence.parse("FREQ=WEEKLY;COUNT=5", start))
    }
}
