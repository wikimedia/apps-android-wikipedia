package org.wikipedia.readingstreak

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.wikipedia.WikipediaApp
import org.wikipedia.extensions.dataStore
import java.time.ZonedDateTime

object DailyStreakRepository {
    private val currentStreakKey = intPreferencesKey("daily_streak_current")
    private val bestStreakKey = intPreferencesKey("daily_streak_best")
    private val lastReadKey = stringPreferencesKey("daily_streak_last_read")
    private val dataStore = WikipediaApp.instance.dataStore

    val streak: Flow<DailyStreak> = dataStore.data
        .map { it.toDailyStreak() }
        .distinctUntilChanged()

    // Returns true when the read changed the streak, i.e. it was the first read of the day.
    suspend fun recordRead(now: ZonedDateTime = ZonedDateTime.now()): Boolean {
        var changed = false
        dataStore.edit { preferences ->
            val streak = preferences.toDailyStreak()
            val updated = streak.recordRead(now)
            if (updated != streak) {
                preferences.write(updated)
                changed = true
            }
        }
        return changed
    }

    suspend fun clear() {
        dataStore.edit { preferences ->
            preferences.remove(currentStreakKey)
            preferences.remove(bestStreakKey)
            preferences.remove(lastReadKey)
        }
    }

    private fun Preferences.toDailyStreak() = DailyStreak(
        currentStreak = this[currentStreakKey] ?: 0,
        bestStreak = this[bestStreakKey] ?: 0,
        lastRead = this[lastReadKey]?.let { ZonedDateTime.parse(it) }
    )

    private fun MutablePreferences.write(streak: DailyStreak) {
        this[currentStreakKey] = streak.currentStreak
        this[bestStreakKey] = streak.bestStreak
        streak.lastRead?.let { this[lastReadKey] = it.toString() }
    }
}
