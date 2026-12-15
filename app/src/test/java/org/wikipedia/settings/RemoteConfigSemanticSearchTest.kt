package org.wikipedia.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.wikipedia.json.JsonUtil

@RunWith(RobolectricTestRunner::class)
class RemoteConfigSemanticSearchTest {
    @Test
    fun testSemanticSearchConfigIsParsed() {
        val config = JsonUtil.decodeFromString<RemoteConfig.RemoteConfigImpl>("""
            {"androidv1":{"semanticSearchv3":{"enabled":false,"languages":["ar","fr","ja"],"listLength":12,
            "debounceMillis":500,"timeoutMillis":5000,"enrollmentPercentage":0.2,"generation":1}}}
        """.trimIndent())!!.semanticSearch

        assertFalse(config.enabled)
        assertEquals(listOf("ar", "fr", "ja"), config.languages)
        assertEquals(12, config.listLength)
        assertEquals(500L, config.debounceMillis)
        assertEquals(5000L, config.timeoutMillis)
        assertEquals(0.2, config.enrollmentPercentage, 0.0)
        assertEquals(1, config.generation)
    }

    @Test
    fun testMissingSemanticSearchConfigFallsBackToDefaults() {
        val config = JsonUtil.decodeFromString<RemoteConfig.RemoteConfigImpl>("{\"androidv1\":{}}")!!.semanticSearch

        assertFalse(config.enabled)
        assertEquals(10, config.listLength)
        assertEquals(0.0, config.enrollmentPercentage, 0.0)
    }
}
