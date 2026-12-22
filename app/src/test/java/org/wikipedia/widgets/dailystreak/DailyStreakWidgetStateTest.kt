package org.wikipedia.widgets.dailystreak

import org.junit.Assert.assertEquals
import org.junit.Test
import org.wikipedia.readingstreak.DailyStreak
import java.time.ZoneId
import java.time.ZonedDateTime

class DailyStreakWidgetStateTest {

    @Test
    fun `a reader who never read has no streak`() {
        assertEquals(DailyStreakWidgetState.NoStreak, DailyStreakWidgetState.from(DailyStreak(), newYork(3, 4, 9)))
    }

    @Test
    fun `reading today shows the day count as read today`() {
        val streak = DailyStreak().recordRead(newYork(3, 4, 9)).recordRead(newYork(3, 5, 9))
        assertEquals(DailyStreakWidgetState.ReadToday(days = 2), DailyStreakWidgetState.from(streak, newYork(3, 5, 22)))
    }

    @Test
    fun `at the start of the next day the widget moves to not read yet`() {
        val streak = DailyStreak().recordRead(newYork(3, 4, 9)).recordRead(newYork(3, 5, 9))
        assertEquals(DailyStreakWidgetState.NotReadYet(days = 2), DailyStreakWidgetState.from(streak, newYork(3, 6, 0)))
    }

    @Test
    fun `a day without reading moves the widget back to no streak`() {
        val streak = DailyStreak().recordRead(newYork(3, 4, 9)).recordRead(newYork(3, 5, 9))
        assertEquals(DailyStreakWidgetState.NoStreak, DailyStreakWidgetState.from(streak, newYork(3, 7, 0)))
    }

    private fun newYork(month: Int, day: Int, hour: Int) = ZonedDateTime.of(2026, month, day, hour, 0, 0, 0, ZoneId.of("America/New_York"))
}
