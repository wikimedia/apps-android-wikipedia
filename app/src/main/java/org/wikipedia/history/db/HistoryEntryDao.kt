package org.wikipedia.history.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import org.wikipedia.history.HistoryEntry

@Dao
interface HistoryEntryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntry(entry: HistoryEntry): Long

    @Query("SELECT * FROM HistoryEntry WHERE UPPER(displayTitle) LIKE UPPER(:term) ESCAPE '\\'")
    suspend fun findEntryBySearchTerm(term: String): HistoryEntry?

    @Query("SELECT * FROM HistoryEntry WHERE authority = :authority AND lang = :lang AND apiTitle = :apiTitle LIMIT 1")
    suspend fun findEntryBy(authority: String, lang: String, apiTitle: String): HistoryEntry?

    @Query("SELECT * FROM HistoryEntry ORDER BY RANDOM() DESC LIMIT :limit")
    suspend fun getHistoryEntriesByRandom(limit: Int): List<HistoryEntry>

    @Query("SELECT * FROM HistoryEntry WHERE authority = :authority AND lang = :lang AND apiTitle = :apiTitle AND timestamp = :timestamp LIMIT 1")
    suspend fun findEntryBy(authority: String, lang: String, apiTitle: String, timestamp: Long): HistoryEntry?

    @Query("SELECT COUNT(*) FROM (SELECT DISTINCT HistoryEntry.lang, HistoryEntry.apiTitle FROM HistoryEntry WHERE timestamp BETWEEN :startMillis AND :endMillis)")
    suspend fun getDistinctEntriesCountBetween(startMillis: Long, endMillis: Long = System.currentTimeMillis()): Int

    @Query("SELECT COUNT(*) FROM (SELECT DISTINCT lang, apiTitle FROM HistoryEntry WHERE namespace = '' AND apiTitle NOT IN (:excludedTitles) AND timestamp BETWEEN :startMillis AND :endMillis)")
    suspend fun getDistinctArticlesCountBetween(startMillis: Long, endMillis: Long, excludedTitles: List<String>): Int

    @Query("SELECT COUNT(DISTINCT date(timestamp / 1000, 'unixepoch', 'localtime')) FROM HistoryEntry WHERE timestamp BETWEEN :startMillis AND :endMillis")
    suspend fun getDistinctDaysCountBetween(startMillis: Long, endMillis: Long): Int

    // Each local day with any history, formatted as yyyy-MM-dd, oldest first.
    @Query("SELECT DISTINCT date(timestamp / 1000, 'unixepoch', 'localtime') AS day FROM HistoryEntry WHERE timestamp BETWEEN :startMillis AND :endMillis ORDER BY day")
    suspend fun getDistinctDaysBetween(startMillis: Long, endMillis: Long): List<String>

    @Query("SELECT id, prevId FROM HistoryEntry WHERE namespace = '' AND apiTitle NOT IN (:excludedTitles) AND timestamp BETWEEN :startMillis AND :endMillis")
    suspend fun getArticleLinksBetween(startMillis: Long, endMillis: Long, excludedTitles: List<String>): List<HistoryEntryLink>

    // The calendar month with the most distinct reading days. Months are grouped with their year, so a range that
    // spans a new year doesn't merge two Decembers; a tie goes to the more recent month. Null when there's no history.
    @Query("SELECT CAST(strftime('%m', timestamp / 1000, 'unixepoch', 'localtime') AS INTEGER) AS month, " +
            "COUNT(DISTINCT date(timestamp / 1000, 'unixepoch', 'localtime')) AS visitedDays " +
            "FROM HistoryEntry WHERE timestamp BETWEEN :startMillis AND :endMillis " +
            "GROUP BY strftime('%Y-%m', timestamp / 1000, 'unixepoch', 'localtime') " +
            "ORDER BY visitedDays DESC, MAX(timestamp) DESC LIMIT 1")
    suspend fun getPeakMonthByVisitedDaysBetween(startMillis: Long, endMillis: Long): MonthVisitedDays?

    @Query("SELECT COUNT(*) FROM (SELECT DISTINCT HistoryEntry.lang, HistoryEntry.apiTitle FROM HistoryEntry WHERE timestamp > :timestamp)")
    suspend fun getDistinctEntriesCountSince(timestamp: Long): Int?

    @Query("SELECT displayTitle FROM HistoryEntry WHERE timestamp BETWEEN :startMillis AND :endMillis GROUP BY displayTitle HAVING COUNT(displayTitle) > 1 ORDER BY COUNT(displayTitle) DESC LIMIT :limit")
    suspend fun getTopVisitedEntriesBetween(limit: Int, startMillis: Long, endMillis: Long = System.currentTimeMillis()): List<String>

    @Query("SELECT COUNT(*) FROM HistoryEntry")
    suspend fun getHistoryCount(): Int

    @Query("SELECT COALESCE(SUM(timeSpentSec), 0) FROM HistoryEntry WHERE timestamp BETWEEN :startMillis AND :endMillis")
    suspend fun getTimeSpentBetween(startMillis: Long, endMillis: Long = System.currentTimeMillis()): Long

    // The local day with the most time spent reading mainspace articles, excluding the given Main Pages; a tie goes to the more recent day.
    @Query("SELECT date(timestamp / 1000, 'unixepoch', 'localtime') AS day, SUM(timeSpentSec) AS timeSpentSec FROM HistoryEntry " +
            "WHERE timestamp BETWEEN :startMillis AND :endMillis AND namespace = '' AND apiTitle NOT IN (:mainPageApiTitles) " +
            "GROUP BY day HAVING SUM(timeSpentSec) > 0 ORDER BY SUM(timeSpentSec) DESC, day DESC LIMIT 1")
    suspend fun getBiggestReadingDayBetween(startMillis: Long, endMillis: Long, mainPageApiTitles: List<String>): DayTimeSpent?

    @Query("SELECT COUNT(*) FROM (SELECT DISTINCT date(timestamp / 1000, 'unixepoch', 'localtime') FROM HistoryEntry WHERE timestamp > :timestamp)")
    suspend fun getDistinctReadingDaysCountSince(timestamp: Long): Int

    @Query("WITH readingDays AS (SELECT DISTINCT CAST(julianday(date(timestamp / 1000, 'unixepoch', 'localtime')) AS INTEGER) AS day FROM HistoryEntry WHERE timestamp > :sinceMillis) SELECT EXISTS(SELECT 1 FROM readingDays a, readingDays b WHERE b.day - a.day > 0 AND b.day - a.day < :maxDaysApart AND a.day <= CAST(julianday(date(:firstDayOnOrBeforeMillis / 1000, 'unixepoch', 'localtime')) AS INTEGER))")
    suspend fun hasReadingDaysApartWithin(maxDaysApart: Int, firstDayOnOrBeforeMillis: Long, sinceMillis: Long): Boolean

    @Query("DELETE FROM HistoryEntry")
    suspend fun deleteAll()

    @Query("DELETE FROM HistoryEntry WHERE authority = :authority AND lang = :lang AND namespace = :namespace AND apiTitle = :apiTitle")
    suspend fun deleteBy(authority: String, lang: String, namespace: String?, apiTitle: String)

    @Query("SELECT * FROM HistoryEntry ORDER BY timestamp DESC LIMIT 1")
    suspend fun getMostRecentEntry(): HistoryEntry?

    @Query("UPDATE HistoryEntry SET timeSpentSec = timeSpentSec + :timeSpentSec WHERE id = :id")
    suspend fun addTimeSpentById(id: Long, timeSpentSec: Int): Int

    @Query("UPDATE HistoryEntry SET timeSpentSec = timeSpentSec + :timeSpentSec WHERE authority = :authority AND lang = :lang AND namespace = :namespace AND apiTitle = :apiTitle AND timestamp = :timestamp")
    suspend fun addTimeSpentByVisit(authority: String, lang: String, namespace: String, apiTitle: String, timestamp: Long, timeSpentSec: Int): Int

    // The entry's id is assigned asynchronously after it's first saved, so fall back to the fields that
    // identify the same visit in upsert().
    @Transaction
    suspend fun addTimeSpent(entry: HistoryEntry, timeSpentSec: Int) {
        if (timeSpentSec <= 0) {
            return
        }
        if (entry.id > 0 && addTimeSpentById(entry.id, timeSpentSec) > 0) {
            return
        }
        addTimeSpentByVisit(entry.authority, entry.lang, entry.namespace, entry.apiTitle, entry.timestamp.time, timeSpentSec)
    }

    // Article visits per local hour of the day. Hours without any visits are left out.
    @Query("SELECT CAST(strftime('%H', timestamp / 1000, 'unixepoch', 'localtime') AS INTEGER) AS hour, COUNT(*) AS visitCount " +
            "FROM HistoryEntry WHERE namespace = '' AND apiTitle NOT IN (:excludedTitles) AND timestamp BETWEEN :startMillis AND :endMillis " +
            "GROUP BY hour")
    suspend fun getArticleVisitCountsByHourBetween(startMillis: Long, endMillis: Long, excludedTitles: List<String>): List<HourVisitCount>

    @Query("SELECT CAST(strftime('%w', timestamp / 1000, 'unixepoch', 'localtime') AS INTEGER) AS dayOfWeek FROM HistoryEntry WHERE timestamp BETWEEN :startMillis AND :endMillis GROUP BY dayOfWeek ORDER BY COUNT(id) DESC LIMIT 1")
    suspend fun getFavoriteDayToReadBetween(startMillis: Long, endMillis: Long = System.currentTimeMillis()): Int?

    @Query("SELECT CAST(strftime('%m', timestamp / 1000, 'unixepoch', 'localtime') AS INTEGER) AS month FROM HistoryEntry WHERE timestamp BETWEEN :startMillis AND :endMillis GROUP BY month ORDER BY COUNT(id) DESC LIMIT 1")
    suspend fun getMostReadingMonthBetween(startMillis: Long, endMillis: Long = System.currentTimeMillis()): Int?

    @Query("SELECT EXISTS(SELECT 1 FROM HistoryEntry)")
    fun hasAnyEntries(): Flow<Boolean>

    @Transaction
    suspend fun insert(entries: List<HistoryEntry>) {
        entries.forEach {
            insertEntry(it)
        }
    }

    @Query("SELECT * FROM HistoryEntry WHERE authority = :authority AND lang = :lang AND namespace = :namespace AND apiTitle = :apiTitle")
    suspend fun findAllVisitsBy(authority: String, lang: String, namespace: String, apiTitle: String): List<HistoryEntry>

    suspend fun delete(entry: HistoryEntry) {
        deleteBy(entry.authority, entry.lang, entry.namespace, entry.apiTitle)
    }

    // Deletes every visit to the articles of the given entries, and returns the deleted visits so that they can be restored.
    @Transaction
    suspend fun deleteAllVisits(entries: List<HistoryEntry>): List<HistoryEntry> {
        return entries.flatMap { entry ->
            findAllVisitsBy(entry.authority, entry.lang, entry.namespace, entry.apiTitle).also {
                delete(entry)
            }
        }
    }

    @Transaction
    suspend fun upsert(entry: HistoryEntry): Long {
        val curEntry = findEntryBy(entry.authority, entry.lang, entry.apiTitle, entry.timestamp.time)
        return if (curEntry != null) {
            // If this entry already exists, it implies that the page was refreshed, so it's OK not to
            // create a new db entry. But just for good measure, lets update the displayTitle anyway,
            // since it might have changed.
            curEntry.displayTitle = entry.displayTitle
            insertEntry(curEntry)
        } else {
            // This is definitely a new visit to this page, so create a new db entry.
            insertEntry(entry)
        }
    }
}
