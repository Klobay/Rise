package com.merqace.rise

import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmTest {
    private val zone = ZoneId.of("Africa/Algiers")
    private val sunday = ZonedDateTime.of(2026, 12, 27, 2, 46, 30, 0, zone)
    private fun alarm(h: Int, m: Int, vararg days: Int) = Alarm(1, h, m, days.toSet(), "", "bell", 10, true)

    @Test
    fun onceRingsTodayWhenStillAhead() = assertEquals(27, alarm(6, 30).nextRing(sunday).dayOfMonth)

    @Test
    fun onceRingsTomorrowWhenPassed() = assertEquals(28, alarm(2, 46).nextRing(sunday).dayOfMonth)

    @Test
    fun repeatsPickTheNextChosenDay() = assertEquals(DayOfWeek.FRIDAY, alarm(9, 0, 5, 6).nextRing(sunday).dayOfWeek)

    @Test
    fun sameWeekdayWrapsAWeek() {
        val next = alarm(2, 0, 7).nextRing(sunday)
        assertEquals(DayOfWeek.SUNDAY, next.dayOfWeek)
        assertEquals(3, next.dayOfMonth)
    }

    @Test
    fun skippedHourStillRings() {
        val paris = ZoneId.of("Europe/Paris")
        val next = alarm(2, 30).nextRing(ZonedDateTime.of(2027, 3, 28, 0, 0, 0, 0, paris))
        assertEquals(28, next.dayOfMonth)
        assertEquals(3, next.hour)
    }

    @Test
    fun snoozeComesBeforeTheNextRegularRing() {
        val until = sunday.plusMinutes(10).toInstant().toEpochMilli()
        assertEquals(until, alarm(6, 30).copy(snoozedUntil = until).nextMillis(sunday))
        assertEquals(until, alarm(6, 30).copy(on = false, snoozedUntil = until).nextMillis(sunday))
        assertEquals(null, alarm(6, 30).copy(on = false).nextMillis(sunday))
    }

    @Test
    fun clockFormats() {
        assertEquals("00:05", clock(0, 5, false))
        assertEquals("12:05 AM", clock(0, 5, true))
        assertEquals("12:00 PM", clock(12, 0, true))
        assertEquals("6:30 PM", clock(18, 30, true))
    }

    @Test
    fun dayNames() {
        val week = weekFrom(DayOfWeek.SUNDAY)
        assertEquals("Sun to Thu", dayText(setOf(7, 1, 2, 3, 4), week))
        assertEquals("Fri and Sat", dayText(setOf(5, 6), week))
        assertEquals("Mon, Wed, Fri", dayText(setOf(1, 3, 5), week))
        assertEquals("Every day", dayText((1..7).toSet(), week))
        assertEquals("Once", dayText(emptySet(), week))
    }

    @Test
    fun versions() {
        assertTrue(isNewer("v1.0.1", "1.0.0"))
        assertTrue(isNewer("v1.10.0", "1.9.9"))
        assertFalse(isNewer("v1.0.0", "1.0.0"))
        assertFalse(isNewer("v0.9", "1.0.0"))
    }
}
