package org.wikipedia.widgets.dailystreak

import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

class DailyStreakWidgetReceiver : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget
        get() = DailyStreakWidget()

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        // A new time zone or clock time moves midnight, so redraw now and move the next midnight update.
        if (intent.action == Intent.ACTION_TIMEZONE_CHANGED || intent.action == Intent.ACTION_TIME_CHANGED) {
            DailyStreakWidgetWorker.updateNow(context)
        }
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        DailyStreakWidgetWorker.scheduleNextUpdate(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        DailyStreakWidgetWorker.cancelScheduledUpdates(context)
    }
}
