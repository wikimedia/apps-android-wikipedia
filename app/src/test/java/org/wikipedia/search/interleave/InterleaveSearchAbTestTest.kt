package org.wikipedia.search.interleave

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.wikipedia.analytics.ABTest
import org.wikipedia.settings.Prefs
import org.wikipedia.settings.PrefsIoUtil
import org.wikipedia.settings.RemoteConfig

@RunWith(RobolectricTestRunner::class)
class InterleaveSearchAbTestTest {
    private var enrollmentPercentage = 0.2
    private var isEnabled = true
    private var generatedEnrollmentValues = 0

    @Test
    fun testEnrollmentValueIsGeneratedOnceAndPersisted() {
        val abTest = abTest(enrollmentValue = 0.5f)

        assertFalse(abTest.isUserEnrolled())
        assertFalse(abTest.isUserEnrolled())
        assertEquals(1, generatedEnrollmentValues)
        assertEquals(0.5f, Prefs.interleaveSearchEnrollmentValue)
    }

    @Test
    fun testUserWithinEnrollmentPercentageIsEnrolledAndAssignedGroup() {
        val abTest = abTest(enrollmentValue = 0.1f)

        assertTrue(abTest.isInterleaveSearchEligible(SUPPORTED_LANGUAGE))
        assertTrue(assignedGroup(abTest) in 0 until abTest.groupCount)
    }

    @Test
    fun testUserOutsideEnrollmentPercentageIsNotAssignedGroup() {
        val abTest = abTest(enrollmentValue = 0.29f)

        assertFalse(abTest.isInterleaveSearchEligible(SUPPORTED_LANGUAGE))
        assertFalse(abTest.isInterleaveSearchEnabled(SUPPORTED_LANGUAGE))
        assertFalse(abTest.isInterleaveSearchSettingVisible())
        assertEquals(-1, assignedGroup(abTest))
    }

    @Test
    fun testZeroEnrollmentPercentageExcludesUserAtThreshold() {
        enrollmentPercentage = 0.0
        val abTest = abTest(enrollmentValue = 0f)

        assertFalse(abTest.isUserEnrolled())
        assertEquals(-1, assignedGroup(abTest))
    }

    @Test
    fun testEnrollmentPercentageAboveOneEnrollsNobody() {
        enrollmentPercentage = 20.0
        val abTest = abTest(enrollmentValue = 0.1f)

        assertFalse(abTest.isUserEnrolled())
        assertEquals(-1, assignedGroup(abTest))
    }

    @Test
    fun testRaisingEnrollmentPercentageEnrollsPreviouslyExcludedUser() {
        val abTest = abTest(enrollmentValue = 0.29f)
        assertFalse(abTest.isUserEnrolled())

        enrollmentPercentage = 0.3

        assertTrue(abTest.isUserEnrolled())
    }

    @Test
    fun testLoweringEnrollmentPercentageKeepsEnrolledUser() {
        val abTest = abTest(enrollmentValue = 0.1f)
        assertTrue(abTest.isUserEnrolled())

        enrollmentPercentage = 0.0

        assertTrue(abTest.isUserEnrolled())
    }

    @Test
    fun testInactiveTestDoesNotEnrollUser() {
        isEnabled = false
        val abTest = abTest(enrollmentValue = 0.1f)

        assertFalse(abTest.isInterleaveSearchEligible(SUPPORTED_LANGUAGE))
        assertEquals(-1, assignedGroup(abTest))
    }

    @Test
    fun testUnsupportedLanguageIsNotEligible() {
        val abTest = abTest(enrollmentValue = 0.1f)

        assertFalse(abTest.isInterleaveSearchEligible("en"))
    }

    @Test
    fun testSettingVisibilityCheckDoesNotEnrollUser() {
        val abTest = abTest(enrollmentValue = 0.1f)

        assertFalse(abTest.isInterleaveSearchSettingVisible())
        assertEquals(-1, assignedGroup(abTest))
    }

    @Test
    fun testSettingIsVisibleOnlyToTreatmentGroupWhileTestIsActive() {
        val abTest = abTest(enrollmentValue = 0.1f)

        PrefsIoUtil.setInt(abTest.preferenceKey, ABTest.GROUP_2)
        assertTrue(abTest.isInterleaveSearchSettingVisible())

        PrefsIoUtil.setInt(abTest.preferenceKey, ABTest.GROUP_1)
        assertFalse(abTest.isInterleaveSearchSettingVisible())

        PrefsIoUtil.setInt(abTest.preferenceKey, ABTest.GROUP_2)
        isEnabled = false
        assertFalse(abTest.isInterleaveSearchSettingVisible())
    }

    @Test
    fun testDeveloperOverrideEnrollsUserOutsideEnrollmentPercentage() {
        isEnabled = false
        Prefs.interleaveSearchIsTestActive = true
        val abTest = abTest(enrollmentValue = 0.9f)

        assertTrue(abTest.isInterleaveSearchEligible(SUPPORTED_LANGUAGE))
    }

    private fun abTest(enrollmentValue: Float): InterleaveSearchAbTest {
        return InterleaveSearchAbTest(
            semanticSearchConfig = {
                RemoteConfig.RemoteConfigSemanticSearch(enabled = isEnabled, languages = listOf(SUPPORTED_LANGUAGE), enrollmentPercentage = enrollmentPercentage)
            },
            newEnrollmentValue = {
                generatedEnrollmentValues++
                enrollmentValue
            }
        )
    }

    private fun assignedGroup(abTest: InterleaveSearchAbTest): Int {
        return PrefsIoUtil.getInt(abTest.preferenceKey, -1)
    }

    companion object {
        private const val SUPPORTED_LANGUAGE = "fr"
    }
}
