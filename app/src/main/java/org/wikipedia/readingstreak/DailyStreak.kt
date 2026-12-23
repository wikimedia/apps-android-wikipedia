package org.wikipedia.readingstreak

import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * A reader's daily reading streak, shared by the Activity tab and the streak widget.
 *
 * [currentStreak] is the count as of [lastRead], so it can be stale: a streak that ended
 * still holds its old count until the next read. Use [ongoingStreak] to show it.
 *
 * [lastRead] keeps the time zone the reader was in, so its date is the calendar day where the reader
 * was at the time, e.g. March 1 in New York, and it can still be turned into a date in any other time zone.
 */
data class DailyStreak(
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val lastRead: ZonedDateTime? = null
) {
    // Checks on the calendar of the reader's current time zone
    fun hasReadToday(now: ZonedDateTime): Boolean {
        return lastRead != null && !lastRead.withZoneSameInstant(now.zone).toLocalDate().isBefore(now.toLocalDate())
    }

    fun ongoingStreak(now: ZonedDateTime): Int {
        return if (isStreakOngoing(now)) currentStreak else 0
    }

    fun recordRead(now: ZonedDateTime): DailyStreak {
        if (hasReadToday(now)) {
            return this
        }
        val newStreak = if (isStreakOngoing(now)) currentStreak + 1 else 1
        return DailyStreak(
            currentStreak = newStreak,
            bestStreak = maxOf(bestStreak, newStreak),
            lastRead = now
        )
    }

    /**
     * Checks that no day was missed since the last read, i.e. the last read was today or yesterday.
     * After a time zone change there are two calendars the reader could go by, and the streak
     * continues if either of them shows no missed day:
     * 1. The calendar of the time zone of the last read.
     * 2. The calendar of the reader's current time zone.
     * Without a time zone change, both are the same.
     *
     * Example: the reader reads at 23:00 on March 1 in New York, flies to Tokyo,
     * and opens the app at 10:00 on March 3 Tokyo time. Only 21 hours have passed since the read.
     * Comparing March 1 in New York with March 3 in Tokyo would make March 2 look missed. But by 1
     * it's only March 2 in New York, and by 2 the read happened at 13:00 on March 2 in Tokyo,
     * so the streak continues.
     */
    private fun isStreakOngoing(now: ZonedDateTime): Boolean {
        val lastRead = lastRead ?: return false
        return isNotBeforeYesterday(lastRead.toLocalDate(), now.withZoneSameInstant(lastRead.zone).toLocalDate()) ||
                isNotBeforeYesterday(lastRead.withZoneSameInstant(now.zone).toLocalDate(), now.toLocalDate())
    }

    // if last read happen today or yesterday the streak is ongoing.
    private fun isNotBeforeYesterday(date: LocalDate, today: LocalDate): Boolean {
        return !date.isBefore(today.minusDays(1))
    }
}
