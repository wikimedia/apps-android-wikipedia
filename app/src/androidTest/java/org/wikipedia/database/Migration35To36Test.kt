package org.wikipedia.database

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Migration35To36Test {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test
    fun timeSpentIsSplitAcrossVisits() {
        helper.createDatabase(DB_NAME, 35).use { db ->
            // Three visits share 100 seconds; the most recent (id 3) also gets the remainder.
            insertHistoryEntry(db, id = 1, apiTitle = "Foo", timestamp = 1000)
            insertHistoryEntry(db, id = 2, apiTitle = "Foo", timestamp = 2000)
            insertHistoryEntry(db, id = 3, apiTitle = "Foo", timestamp = 3000)
            insertPageImage(db, apiTitle = "Foo", timeSpentSec = 100, imageName = "Foo.jpg")

            insertHistoryEntry(db, id = 4, apiTitle = "Bar", timestamp = 4000)
            insertPageImage(db, apiTitle = "Bar", timeSpentSec = 42)

            // A visit to an article with no time spent on it.
            insertHistoryEntry(db, id = 5, apiTitle = "Baz", timestamp = 5000)
            insertPageImage(db, apiTitle = "Baz", timeSpentSec = 0)

            // A visit to an article with no PageImage row.
            insertHistoryEntry(db, id = 6, apiTitle = "Qux", timestamp = 6000)

            // Same title in another namespace is a different article.
            insertHistoryEntry(db, id = 7, apiTitle = "Foo", namespace = "Talk", timestamp = 7000)
            insertPageImage(db, apiTitle = "Foo", namespace = "Talk", timeSpentSec = 7)

            // Visits whose ids aren't in timestamp order; the remainder goes to the latest by timestamp (id 8).
            insertHistoryEntry(db, id = 8, apiTitle = "Quux", timestamp = 9000)
            insertHistoryEntry(db, id = 9, apiTitle = "Quux", timestamp = 8000)
            insertPageImage(db, apiTitle = "Quux", timeSpentSec = 11)

            // An article whose visits were all deleted from history.
            insertPageImage(db, apiTitle = "Deleted", timeSpentSec = 500)
        }

        helper.runMigrationsAndValidate(DB_NAME, 36, true, AppDatabase.MIGRATION_35_36).use { db ->
            val timeSpentById = mutableMapOf<Long, Int>()
            db.query("SELECT id, timeSpentSec FROM HistoryEntry").use { cursor ->
                while (cursor.moveToNext()) {
                    timeSpentById[cursor.getLong(0)] = cursor.getInt(1)
                }
            }
            assertEquals(mapOf(1L to 33, 2L to 33, 3L to 34, 4L to 42, 5L to 0, 6L to 0, 7L to 7, 8L to 6, 9L to 5), timeSpentById)

            db.query("SELECT imageName FROM PageImage WHERE apiTitle = 'Foo' AND namespace = ''").use { cursor ->
                cursor.moveToFirst()
                assertEquals("Foo.jpg", cursor.getString(0))
            }
            db.query("SELECT COUNT(*) FROM PageImage").use { cursor ->
                cursor.moveToFirst()
                assertEquals(6, cursor.getInt(0))
            }
            db.query("SELECT name FROM pragma_table_info('PageImage')").use { cursor ->
                val columns = mutableListOf<String>()
                while (cursor.moveToNext()) {
                    columns.add(cursor.getString(0))
                }
                assertFalse(columns.contains("timeSpentSec"))
            }
        }
    }

    private fun insertHistoryEntry(db: SupportSQLiteDatabase, id: Long, apiTitle: String, timestamp: Long, namespace: String = "") {
        db.execSQL("INSERT INTO HistoryEntry (id, authority, lang, apiTitle, displayTitle, namespace, timestamp, source, prevId)" +
                " VALUES (?, 'en.wikipedia.org', 'en', ?, ?, ?, ?, 2, -1)", arrayOf<Any?>(id, apiTitle, apiTitle, namespace, timestamp))
    }

    private fun insertPageImage(db: SupportSQLiteDatabase, apiTitle: String, timeSpentSec: Int, namespace: String = "", imageName: String? = null) {
        db.execSQL("INSERT INTO PageImage (lang, namespace, apiTitle, imageName, description, timeSpentSec, geoLat, geoLon)" +
                " VALUES ('en', ?, ?, ?, NULL, ?, 0.0, 0.0)", arrayOf<Any?>(namespace, apiTitle, imageName, timeSpentSec))
    }

    companion object {
        private const val DB_NAME = "migration-test.db"
    }
}
