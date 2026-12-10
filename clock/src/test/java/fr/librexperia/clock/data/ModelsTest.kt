package fr.librexperia.clock.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime

class ModelsTest {
    private val paris = ZoneId.of("Europe/Paris")

    // Mercredi 10 décembre 2025, 08:00
    private val wed8 = ZonedDateTime.of(2025, 12, 10, 8, 0, 0, 0, paris)

    @Test fun oneShotLaterToday() {
        val next = AlarmSchedule.next(Alarm(1, 9, 30), wed8)!!
        assertEquals(10, next.dayOfMonth)
        assertEquals(9, next.hour)
        assertEquals(30, next.minute)
    }

    @Test fun oneShotPassedGoesTomorrow() {
        val next = AlarmSchedule.next(Alarm(1, 7, 0), wed8)!!
        assertEquals(11, next.dayOfMonth)
    }

    @Test fun sameMinuteIsNotNow() {
        val next = AlarmSchedule.next(Alarm(1, 8, 0), wed8)!!
        assertEquals(11, next.dayOfMonth)
    }

    @Test fun disabledHasNoNext() {
        assertNull(AlarmSchedule.next(Alarm(1, 9, 0, enabled = false), wed8))
    }

    @Test fun weekdaysSkipWeekend() {
        // Vendredi 12 décembre à 08:00, alarme en semaine à 07:00 → lundi 15.
        val fri = ZonedDateTime.of(2025, 12, 12, 8, 0, 0, 0, paris)
        val next = AlarmSchedule.next(Alarm(1, 7, 0, days = Alarm.WEEKDAYS), fri)!!
        assertEquals(DayOfWeek.MONDAY, next.dayOfWeek)
        assertEquals(15, next.dayOfMonth)
    }

    @Test fun repeatingSameDayLater() {
        val a = Alarm(1, 9, 0, days = Alarm.dayBit(DayOfWeek.WEDNESDAY))
        assertEquals(10, AlarmSchedule.next(a, wed8)!!.dayOfMonth)
        val b = Alarm(1, 7, 0, days = Alarm.dayBit(DayOfWeek.WEDNESDAY))
        assertEquals(17, AlarmSchedule.next(b, wed8)!!.dayOfMonth)
    }

    @Test fun snoozeWins() {
        val until = wed8.plusMinutes(9).toInstant().toEpochMilli()
        val next = AlarmSchedule.next(Alarm(1, 7, 0, days = Alarm.EVERY_DAY, snoozedUntil = until), wed8)!!
        assertEquals(8, next.hour)
        assertEquals(9, next.minute)
    }

    @Test fun dstGapShiftsForward() {
        // 29 mars 2026 : 02:00 → 03:00 à Paris. Une alarme à 02:30 sonne à 03:30.
        val sat = ZonedDateTime.of(2026, 3, 28, 23, 0, 0, 0, paris)
        val next = AlarmSchedule.next(Alarm(1, 2, 30), sat)!!
        assertEquals(29, next.dayOfMonth)
        assertEquals(3, next.hour)
    }

    @Test fun repeatTexts() {
        assertEquals("Tous les jours", AlarmSchedule.repeatText(Alarm.EVERY_DAY))
        assertEquals("En semaine", AlarmSchedule.repeatText(Alarm.WEEKDAYS))
        assertEquals("Le week-end", AlarmSchedule.repeatText(Alarm.WEEKEND))
        assertEquals("lun. mer.", AlarmSchedule.repeatText(0b101))
    }

    @Test fun inText() {
        assertEquals("Sonnera dans 1 h 30 min", AlarmSchedule.inText(wed8, wed8.plusMinutes(90)))
        assertEquals("Sonnera dans 1 min", AlarmSchedule.inText(wed8, wed8.plusSeconds(20)))
    }

    @Test fun stopwatchLaps() {
        var s = StopwatchState().start(1_000)
        s = s.lap(3_000) // 2 s
        s = s.lap(4_000) // 1 s
        s = s.lap(7_000) // 3 s
        assertEquals(listOf(2_000L, 1_000L, 3_000L), s.laps)
        assertEquals(1 to 2, s.bestAndWorst())
        s = s.stop(8_000)
        assertFalse(s.running)
        assertEquals(7_000L, s.elapsed(99_999))
        assertEquals(1_000L, s.currentLap(99_999))
        assertTrue(s.reset().isReset)
    }

    @Test fun bestWorstNeedsTwoLaps() {
        assertNull(StopwatchState(laps = listOf(1_000)).bestAndWorst())
    }

    @Test fun timerPauseResume() {
        var t = ClockTimer(1, 60_000, endAt = 100_000)
        t = t.pause(70_000)
        assertEquals(30_000L, t.remainingMs)
        assertFalse(t.running)
        t = t.resume(200_000)
        assertEquals(230_000L, t.endAt)
        assertEquals(0.5f, t.progress(200_000), 0.001f)
    }

    @Test fun formats() {
        assertEquals("01:02,34", TimeFormat.stopwatch(62_345))
        assertEquals("1:00:00,00", TimeFormat.stopwatch(3_600_000))
        assertEquals("05:00", TimeFormat.countdown(300_000))
        assertEquals("05:00", TimeFormat.countdown(299_500))
        assertEquals("1:00:00", TimeFormat.countdown(3_600_000))
        assertEquals("1 h 30 min", TimeFormat.durationWords(5_400_000))
        assertEquals("+5 h 30", TimeFormat.offset(19_800))
        assertEquals("−6 h", TimeFormat.offset(-21_600))
    }

    @Test fun skipNextJumpsOneOccurrence() {
        val a = Alarm(1, 9, 0, days = Alarm.EVERY_DAY)
        val first = AlarmSchedule.scheduled(a, wed8)!!
        val skipped = a.copy(skipUntil = first.toInstant().toEpochMilli())
        val next = AlarmSchedule.next(skipped, wed8)!!
        assertEquals(11, next.dayOfMonth)
        assertEquals(first, AlarmSchedule.skipped(skipped, wed8))
        // Après la sonnerie ignorée, plus rien n'est sauté.
        assertNull(AlarmSchedule.skipped(skipped, first.plusMinutes(1)))
    }

    @Test fun bedtimeIsGoalBeforeWake() {
        val a = Alarm(1, 7, 0, days = Alarm.EVERY_DAY, isWake = true, bedtimeReminder = true, sleepGoalMinutes = 8 * 60)
        val bed = AlarmSchedule.bedtime(a, wed8)!!
        assertEquals(10, bed.dayOfMonth)
        assertEquals(23, bed.hour)
        assertNull(AlarmSchedule.bedtime(a.copy(bedtimeReminder = false), wed8))
    }
}
