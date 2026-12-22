package org.wikipedia.readingstreak

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import org.wikipedia.analytics.ABTest
import org.wikipedia.settings.Prefs
import org.wikipedia.settings.RemoteConfig
import org.wikipedia.widgets.dailystreak.DailyStreakWidgetWorker

class DailyStreakAbTest : ABTest("daily-streak", GROUP_SIZE_2) {
    override fun getGroupName(): String {
        return when (group) {
            GROUP_2 -> "b"
            else -> "a"
        }
    }

    // @TODO: daily streak needs to add dailyStreakEnabled to RemoteConfig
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

    // The widget's receiver should declare android:enabled="@bool/daily_streak_widget_enabled_by_default".
    // It starts disabled on API 31+ (values-v31/bools.xml) so it stays out of the widget picker until this
    // enables it for the treatment group. Below API 31 the widget service ignores a runtime enable when the manifest
    // says disabled, so there it starts enabled and this disables it for everyone else.
    fun updateWidgetAvailability(context: Context, widgetReceiver: Class<out BroadcastReceiver>) {
        val newState = if (isStreakEnabled()) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        val component = ComponentName(context, widgetReceiver)
        if (context.packageManager.getComponentEnabledSetting(component) != newState) {
            context.packageManager.setComponentEnabledSetting(component, newState, PackageManager.DONT_KILL_APP)
            // Disabling removes placed widgets without calling the receiver's onDisabled.
            if (newState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                DailyStreakWidgetWorker.cancelScheduledUpdates(context)
            }
        }
    }
}
