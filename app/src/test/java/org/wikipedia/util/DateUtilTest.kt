package org.wikipedia.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
class DateUtilTest {
    @Test
    @Throws(Throwable::class)
    fun testIso8601Identity() {
        assertEquals(
            "2017-05-25T21:13:47Z",
            DateUtil.iso8601DateParse("2017-05-25T21:13:47Z").toInstant().toString()
        )
        assertEquals(
            "2017-05-25T21:13:47Z",
            DateUtil.iso8601DateParse("2017-05-25T21:13:47.000Z").toInstant().toString()
        )
    }

    @Test
    fun testMonthNameWithYearUsesGivenLocale() {
        val date = DateUtil.iso8601DateParse("2026-11-15T12:00:00Z")
        assertTrue(DateUtil.getMonthNameWithYearString(date, Locale.ENGLISH).contains("November"))
        assertFalse(DateUtil.getMonthNameWithYearString(date, Locale.forLanguageTag("ar")).contains("November"))
    }

    companion object {
        private const val HTTP_DATE_HEADER = "Thu, 25 May 2017 21:13:47 GMT"
    }
}
