package org.wikipedia.readingstreak

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class DailyStreakTest {

    @Test
    fun `a new reader has no streak`() {
        val streak = DailyStreak()
        val now = newYork(2026, 3, 4, 9)
        assertEquals(0, streak.ongoingStreak(now))
        assertEquals(0, streak.bestStreak)
        assertFalse(streak.hasReadToday(now))
    }

    @Test
    fun `the first read starts a one day streak`() {
        val now = newYork(2026, 3, 4, 9)
        val streak = DailyStreak().recordRead(now)
        assertEquals(1, streak.ongoingStreak(now))
        assertEquals(1, streak.bestStreak)
        assertTrue(streak.hasReadToday(now))
    }

    @Test
    fun `more reads on the same day do not change the streak`() {
        val streak = DailyStreak().recordRead(newYork(2026, 3, 4, 9))
        assertSame(streak, streak.recordRead(newYork(2026, 3, 4, 22)))
    }

    @Test
    fun `reading on the next day adds a day`() {
        val streak = DailyStreak()
            .recordRead(newYork(2026, 3, 4, 9))
            .recordRead(newYork(2026, 3, 5, 9))
        assertEquals(2, streak.ongoingStreak(newYork(2026, 3, 5, 10)))
        assertEquals(2, streak.bestStreak)
    }

    @Test
    fun `reading just before and just after midnight counts as two days`() {
        val streak = DailyStreak()
            .recordRead(ZonedDateTime.of(2026, 3, 4, 23, 59, 0, 0, NEW_YORK))
            .recordRead(ZonedDateTime.of(2026, 3, 5, 0, 1, 0, 0, NEW_YORK))
        assertEquals(2, streak.currentStreak)
    }

    @Test
    fun `the streak carries across the end of a year`() {
        val streak = DailyStreak()
            .recordRead(newYork(2026, 12, 31, 9))
            .recordRead(newYork(2027, 1, 1, 9))
        assertEquals(2, streak.currentStreak)
    }

    @Test
    fun `a streak read yesterday is still ongoing but not read today`() {
        val streak = DailyStreak()
            .recordRead(newYork(2026, 3, 4, 9))
            .recordRead(newYork(2026, 3, 5, 9))
        val nextDay = newYork(2026, 3, 6, 0)
        assertEquals(2, streak.ongoingStreak(nextDay))
        assertFalse(streak.hasReadToday(nextDay))
    }

    @Test
    fun `a missed day ends the streak but keeps the best streak`() {
        val streak = DailyStreak()
            .recordRead(newYork(2026, 3, 4, 9))
            .recordRead(newYork(2026, 3, 5, 9))
        val dayAfterMissedDay = newYork(2026, 3, 7, 0)
        assertEquals(0, streak.ongoingStreak(dayAfterMissedDay))
        assertEquals(2, streak.bestStreak)

        val restarted = streak.recordRead(dayAfterMissedDay)
        assertEquals(1, restarted.ongoingStreak(dayAfterMissedDay))
        assertEquals(2, restarted.bestStreak)
    }

    @Test
    fun `the best streak goes up as soon as the current streak passes it`() {
        val streak = DailyStreak(
            currentStreak = 3,
            bestStreak = 3,
            lastRead = newYork(2026, 3, 4, 9)
        ).recordRead(newYork(2026, 3, 5, 9))
        assertEquals(4, streak.currentStreak)
        assertEquals(4, streak.bestStreak)
    }

    @Test
    fun `a streak below the best streak does not change the best streak`() {
        val streak = DailyStreak(bestStreak = 10).recordRead(newYork(2026, 3, 4, 9))
        assertEquals(1, streak.currentStreak)
        assertEquals(10, streak.bestStreak)
    }

    @Test
    fun `flying east past a calendar day does not end the streak`() {
        // 23:00 in New York on March 1 is 13:00 in Tokyo on March 2, so March 2 is covered.
        val streak = DailyStreak().recordRead(newYork(2026, 3, 1, 23))
        val arrival = tokyo(2026, 3, 3, 10)
        assertEquals(1, streak.ongoingStreak(arrival))
        assertEquals(2, streak.recordRead(arrival).currentStreak)
    }

    @Test
    fun `flying east does not save a streak that was already missed`() {
        // 8:00 in New York on March 1 is 22:00 in Tokyo on March 1, and 15:00 in Tokyo on March 3
        // is 1:00 in New York on March 3, so March 2 was missed in both.
        val streak = DailyStreak().recordRead(newYork(2026, 3, 1, 8))
        val arrival = tokyo(2026, 3, 3, 15)
        assertEquals(0, streak.ongoingStreak(arrival))
        assertEquals(1, streak.recordRead(arrival).currentStreak)
    }

    @Test
    fun `flying east a read later on the same Tokyo day is not counted again`() {
        // 23:00 in New York on March 1 is 13:00 in Tokyo on March 2, so 13:30 in Tokyo is the same day,
        // and 30 minutes later is the same day in New York too.
        val streak = DailyStreak().recordRead(newYork(2026, 3, 1, 23))
        val sameDay = ZonedDateTime.of(2026, 3, 2, 13, 30, 0, 0, TOKYO)
        assertTrue(streak.hasReadToday(sameDay))
        assertSame(streak, streak.recordRead(sameDay))

        val nextDay = streak.recordRead(tokyo(2026, 3, 3, 9))
        assertEquals(2, nextDay.currentStreak)
    }

    @Test
    fun `flying west back into the previous day counts as read today`() {
        // 1:00 in Tokyo on March 2 is 11:00 in New York on March 1.
        val streak = DailyStreak().recordRead(tokyo(2026, 3, 2, 1))
        val arrival = newYork(2026, 3, 1, 20)
        assertTrue(streak.hasReadToday(arrival))
        assertEquals(1, streak.ongoingStreak(arrival))
        assertSame(streak, streak.recordRead(arrival))
    }

    @Test
    fun `after flying west the next New York day counts`() {
        // 1:00 in Tokyo on March 2 is 11:00 in New York on March 1, so 9:00 on March 2 in New York
        // is the next day on the calendar the reader is in now.
        val streak = DailyStreak().recordRead(tokyo(2026, 3, 2, 1))
        val nextDay = streak.recordRead(newYork(2026, 3, 2, 9))
        assertEquals(2, nextDay.currentStreak)
    }

    @Test
    fun `flying west does not save a streak that was missed on both calendars`() {
        // 1:00 in Tokyo on March 2 is 11:00 in New York on March 1, and 20:00 in New York on March 3
        // is 10:00 in Tokyo on March 4, so March 3 was missed in Tokyo and March 2 in New York.
        val streak = DailyStreak().recordRead(tokyo(2026, 3, 2, 1))
        val later = newYork(2026, 3, 3, 20)
        assertEquals(0, streak.ongoingStreak(later))
        assertEquals(1, streak.recordRead(later).currentStreak)
    }

    @Test
    fun `daylight saving changes in the US do not skip or repeat a day`() {
        // Clocks go forward at 2:00 on March 8, 2026 and back at 2:00 on November 1, 2026.
        val springForward = DailyStreak()
            .recordRead(ZonedDateTime.of(2026, 3, 7, 23, 30, 0, 0, NEW_YORK))
            .recordRead(newYork(2026, 3, 8, 1))
            .recordRead(newYork(2026, 3, 8, 3))
            .recordRead(newYork(2026, 3, 9, 0))
        assertEquals(3, springForward.currentStreak)

        val fallBack = DailyStreak()
            .recordRead(ZonedDateTime.of(2026, 10, 31, 23, 30, 0, 0, NEW_YORK))
            .recordRead(newYork(2026, 11, 1, 1))
            .recordRead(newYork(2026, 11, 1, 23))
            .recordRead(newYork(2026, 11, 2, 0))
        assertEquals(3, fallBack.currentStreak)
    }

    @Test
    fun `a time zone change never ends a streak that would continue without the change`() {
        forEachTripAndNextRead { firstRead, nextRead ->
            val streak = DailyStreak().recordRead(firstRead)
            val nextReadAtHome = nextRead.withZoneSameInstant(firstRead.zone)
            if (!firstRead.toLocalDate().isBefore(nextReadAtHome.toLocalDate().minusDays(1))) {
                assertEquals("$firstRead -> $nextRead", 1, streak.ongoingStreak(nextRead))
            }
        }
    }

    @Test
    fun `a time zone change never counts a day twice on the calendar the reader is in now`() {
        forEachTripAndNextRead { firstRead, nextRead ->
            val streak = DailyStreak().recordRead(firstRead)
            val firstReadInNewZone = firstRead.withZoneSameInstant(nextRead.zone)
            if (!firstReadInNewZone.toLocalDate().isBefore(nextRead.toLocalDate())) {
                assertSame("$firstRead -> $nextRead", streak, streak.recordRead(nextRead))
            } else {
                assertEquals("$firstRead -> $nextRead", nextRead, streak.recordRead(nextRead).lastRead)
            }
        }
    }

    @Test
    fun `a time zone change never ends a streak that continues on the new time zone's calendar`() {
        forEachTripAndNextRead { firstRead, nextRead ->
            val streak = DailyStreak().recordRead(firstRead)
            val firstReadInNewZone = firstRead.withZoneSameInstant(nextRead.zone)
            if (!firstReadInNewZone.toLocalDate().isBefore(nextRead.toLocalDate().minusDays(1))) {
                assertEquals("$firstRead -> $nextRead", 1, streak.ongoingStreak(nextRead))
            }
        }
    }

    @Test
    fun `a streak ends only when a day was missed on both time zones' calendars`() {
        forEachTripAndNextRead { firstRead, nextRead ->
            val streak = DailyStreak().recordRead(firstRead)
            val missedOnFirstCalendar = firstRead.toLocalDate()
                .isBefore(nextRead.withZoneSameInstant(firstRead.zone).toLocalDate().minusDays(1))
            val missedOnNewCalendar = firstRead.withZoneSameInstant(nextRead.zone).toLocalDate()
                .isBefore(nextRead.toLocalDate().minusDays(1))
            val expected = if (missedOnFirstCalendar && missedOnNewCalendar) 0 else 1
            assertEquals("$firstRead -> $nextRead", expected, streak.ongoingStreak(nextRead))
        }
    }

    /**
     * Calls [block] with a first read in every zone of [TRIP_ZONES], at every hour of every date in
     * [TRIP_DATES], and a next read in every zone of [TRIP_ZONES], every hour for the next four days.
     */
    private fun forEachTripAndNextRead(block: (firstRead: ZonedDateTime, nextRead: ZonedDateTime) -> Unit) {
        TRIP_ZONES.forEach { firstZone ->
            TRIP_ZONES.forEach { nextZone ->
                TRIP_DATES.forEach { date ->
                    (0..23).forEach { hour ->
                        val firstRead = ZonedDateTime.of(date, LocalTime.of(hour, 0), firstZone)
                        (1..96).forEach { hoursLater ->
                            block(firstRead, firstRead.plusHours(hoursLater.toLong()).withZoneSameInstant(nextZone))
                        }
                    }
                }
            }
        }
    }

    private fun newYork(year: Int, month: Int, day: Int, hour: Int) = ZonedDateTime.of(year, month, day, hour, 0, 0, 0, NEW_YORK)

    private fun tokyo(year: Int, month: Int, day: Int, hour: Int) = ZonedDateTime.of(year, month, day, hour, 0, 0, 0, TOKYO)

    companion object {
        private val NEW_YORK = ZoneId.of("America/New_York")
        private val TOKYO = ZoneId.of("Asia/Tokyo")

        // Whole, half and quarter hour offsets from UTC-11 to UTC+14, with and without daylight saving.
        private val TRIP_ZONES = listOf(
            "Pacific/Pago_Pago", "Pacific/Honolulu", "America/Los_Angeles", "America/New_York",
            "America/St_Johns", "UTC", "Europe/London", "Asia/Kolkata", "Asia/Kathmandu",
            "Asia/Tokyo", "Australia/Lord_Howe", "Pacific/Chatham", "Pacific/Kiritimati"
        ).map { ZoneId.of(it) }

        // Daylight saving starts and ends in the US, a day with no change, and the end of a year.
        private val TRIP_DATES = listOf(
            LocalDate.of(2026, 3, 8), LocalDate.of(2026, 6, 15), LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 31)
        )
    }
}
