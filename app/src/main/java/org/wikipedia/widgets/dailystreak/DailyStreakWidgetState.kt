package org.wikipedia.widgets.dailystreak

import org.wikipedia.readingstreak.DailyStreak
import java.time.ZonedDateTime

sealed interface DailyStreakWidgetState {
    data object NoStreak : DailyStreakWidgetState
    data class ReadToday(val days: Int) : DailyStreakWidgetState
    data class NotReadYet(val days: Int) : DailyStreakWidgetState

    companion object {
        fun from(streak: DailyStreak, now: ZonedDateTime): DailyStreakWidgetState {
            val days = streak.ongoingStreak(now)
            return when {
                days == 0 -> NoStreak
                streak.hasReadToday(now) -> ReadToday(days)
                else -> NotReadYet(days)
            }
        }
    }
}
