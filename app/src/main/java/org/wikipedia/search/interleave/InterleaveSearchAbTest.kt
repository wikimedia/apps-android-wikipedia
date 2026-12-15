package org.wikipedia.search.interleave

import org.wikimedia.testkitchen.instrument.InstrumentImpl
import org.wikipedia.Constants
import org.wikipedia.WikipediaApp
import org.wikipedia.analytics.ABTest
import org.wikipedia.analytics.testkitchen.TestKitchenAdapter
import org.wikipedia.settings.Prefs
import org.wikipedia.settings.PrefsIoUtil
import org.wikipedia.settings.RemoteConfig
import kotlin.random.Random

class InterleaveSearchAbTest(
    private val semanticSearchConfig: () -> RemoteConfig.RemoteConfigSemanticSearch = { RemoteConfig.config.semanticSearch },
    private val newEnrollmentValue: () -> Float = { Random.nextFloat() }
) : ABTest("semantic-search-phase-2-interleave", GROUP_SIZE_2) {
    override fun getGroupName(): String {
        return when (group) {
            GROUP_2 -> "treatment"
            else -> "control"
        }
    }

    private fun isTestActive(): Boolean {
        return Prefs.interleaveSearchIsTestActive || semanticSearchConfig().enabled
    }

    private val isGroupAssigned get() = PrefsIoUtil.getInt(preferenceKey, -1) != -1

    // A value outside 0-1, such as 20 meant as 20%, enrolls nobody, because enrollment cannot be undone.
    private val enrollmentPercentage get() = semanticSearchConfig().enrollmentPercentage.takeIf { it in 0.0..1.0 } ?: 0.0

    private val enrollmentValue: Float
        get() {
            if (Prefs.interleaveSearchEnrollmentValue < 0f) {
                Prefs.interleaveSearchEnrollmentValue = newEnrollmentValue()
            }
            return Prefs.interleaveSearchEnrollmentValue
        }

    /**
     * Only the share of users given by the remote enrollment percentage takes part in the test, and enrolled users
     * are then split between control and treatment. Because each install keeps the same enrollment value, raising
     * the percentage enrolls new users without moving existing ones, and lowering it never un-enrolls anyone.
     */
    fun isUserEnrolled(): Boolean {
        if (isGroupAssigned) {
            return true
        }
        if (!Prefs.interleaveSearchIsTestActive && enrollmentValue >= enrollmentPercentage) {
            return false
        }
        // Reading the group assigns and persists it, which keeps the user enrolled from now on.
        return group in 0 until groupCount
    }

    private fun isTestGroupUser(): Boolean {
        return group != GROUP_1
    }

    private fun isLanguageSupported(languageCode: String?): Boolean {
        return Prefs.interleaveSearchLanguageOverride || semanticSearchConfig().languages.any { it.equals(languageCode, true) }
    }

    // Only reads the group, so opening Settings never enrolls anyone. As on iOS, the app languages have no effect.
    fun isInterleaveSearchSettingVisible(): Boolean {
        return isTestActive() && isGroupAssigned && isTestGroupUser()
    }

    fun isInterleaveSearchEligible(languageCode: String?): Boolean {
        return isTestActive() && isLanguageSupported(languageCode) && isUserEnrolled()
    }

    fun isInterleaveSearchEnabled(languageCode: String?): Boolean {
        return isInterleaveSearchEligible(languageCode) && isTestGroupUser() && Prefs.isInterleaveSearchEnabled
    }

    fun runIfEligible(function: () -> Unit) {
        if (WikipediaApp.instance.languageState.appLanguageCodes.any { isInterleaveSearchEligible(it) }) {
            function.invoke()
        }
    }

    fun runIfEligible(invokeSource: Constants.InvokeSource, function: () -> Unit) {
        if (isSupportedInvokeSource(invokeSource)) {
            runIfEligible(function)
        }
    }

    fun setExperimentIfEligible(instrument: InstrumentImpl) {
        runIfEligible {
            instrument.setExperiment(TestKitchenAdapter.getExperiment(this))
        }
    }

    companion object {
        private val UNSUPPORTED_INVOKE_SOURCES = setOf(
            Constants.InvokeSource.PLACES,
            Constants.InvokeSource.EDIT_ACTIVITY,
            Constants.InvokeSource.FEED_INTEREST_SELECTION,
            Constants.InvokeSource.READING_LIST_ACTIVITY,
            Constants.InvokeSource.TALK_REPLY_ACTIVITY
        )

        fun isSupportedInvokeSource(invokeSource: Constants.InvokeSource?): Boolean {
            return invokeSource !in UNSUPPORTED_INVOKE_SOURCES
        }
    }
}
