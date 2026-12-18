package org.wikipedia.readingstreak

import org.wikipedia.analytics.ABTest
import org.wikipedia.settings.Prefs
import org.wikipedia.settings.RemoteConfig

class DailyStreakAbTest : ABTest("daily-streak", GROUP_SIZE_2) {
    override fun getGroupName(): String {
        return when (group) {
            GROUP_2 -> "b"
            else -> "a"
        }
    }

    // @TODO: needs to add dailyStreakEnabled to RemoteConfig
    fun isTestActive(): Boolean {
        return Prefs.dailyStreakOverrideConfig || RemoteConfig.config.androidv1?.dailyStreakEnabled == true
    }

    fun isStreakEnabled(): Boolean {
        return isTestActive() && group == GROUP_2
    }

    fun maybeSendExposureEventIfActive() {
        if (isTestActive()) {
            maybeSendExposureEvent()
        }
    }
}
