package org.wikipedia.widgets.dailystreak

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * Redraws the widget just after midnight in the reader's local time, so that "read today" moves to
 * "not read yet" and an ended streak shows as "Start a streak" without the app being opened.
 */
class DailyStreakWidgetWorker(
    context: Context,
    workerParameters: WorkerParameters
) : CoroutineWorker(context, workerParameters) {

    override suspend fun doWork(): Result {
        DailyStreakWidget().updateAll(applicationContext)
        scheduleNextUpdate(applicationContext)
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "DailyStreakWidgetWorker"

        fun scheduleNextUpdate(context: Context) {
            val now = ZonedDateTime.now()
            val nextMidnight = now.toLocalDate().plusDays(1).atTime(LocalTime.MIDNIGHT).atZone(now.zone).plusMinutes(1)
            enqueue(context, Duration.between(now, nextMidnight))
        }

        fun updateNow(context: Context) {
            enqueue(context, Duration.ZERO)
        }

        private fun enqueue(context: Context, delay: Duration) {
            val workRequest = OneTimeWorkRequestBuilder<DailyStreakWidgetWorker>()
                .setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, workRequest)
        }

        fun cancelScheduledUpdates(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
