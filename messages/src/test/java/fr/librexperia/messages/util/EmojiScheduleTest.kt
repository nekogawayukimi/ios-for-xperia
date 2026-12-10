package fr.librexperia.messages.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class EmojiScheduleTest {
    private val zone = ZoneId.of("Europe/Paris")
    private fun ms(y: Int, mo: Int, d: Int, h: Int, mi: Int) = LocalDateTime.of(y, mo, d, h, mi).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun emojiOnly() {
        assertEquals(1, Emoji.count("😀"))
        assertEquals(3, Emoji.count("😀 👍🏽 ❤️"))
        assertEquals(1, Emoji.count("👨‍👩‍👧"))
        assertEquals(1, Emoji.count("🇫🇷"))
        assertEquals(2, Emoji.count("1️⃣🎉"))
        assertEquals(0, Emoji.count("ok 😀"))
        assertEquals(0, Emoji.count("12"))
        assertEquals(0, Emoji.count(""))
        assertTrue(Emoji.isBig("🎉🎉"))
        assertFalse(Emoji.isBig("🎉🎉🎉🎉"))
    }

    @Test
    fun scheduleLabels() {
        val now = ms(2026, 12, 10, 15, 12)
        assertEquals("aujourd'hui à 19:00", TimeFormat.scheduled(ms(2026, 12, 10, 19, 0), now, zone))
        assertEquals("demain à 08:00", TimeFormat.scheduled(ms(2026, 12, 11, 8, 0), now, zone))
        val quick = TimeFormat.quickSchedules(now, zone)
        assertEquals(listOf("Dans 1 heure", "Ce soir à 19:00", "Demain à 08:00"), quick.map { it.first })
        assertEquals(ms(2026, 12, 10, 16, 12), quick[0].second)
        val late = TimeFormat.quickSchedules(ms(2026, 12, 10, 18, 45), zone)
        assertEquals(listOf("Dans 1 heure", "Demain à 08:00"), late.map { it.first })
    }

    @Test
    fun trashDays() {
        val day = 86_400_000L
        val month = 30 * day
        assertEquals(30, TimeFormat.daysLeft(0, month, 0))
        assertEquals(1, TimeFormat.daysLeft(0, month, month - 1000))
        assertEquals(0, TimeFormat.daysLeft(0, month, month + 1))
    }
}
