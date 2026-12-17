package com.rm.kernel.worker

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.rm.kernel.data.schedule.LoadResult
import com.rm.kernel.data.schedule.ScheduleRepository
import com.rm.kernel.data.dashboard.GuidanceRepository
import com.rm.kernel.data.dashboard.ScoresRepository
import com.rm.kernel.data.dashboard.StreakRepository
import com.rm.kernel.reminders.ReminderAlarmScheduler
import com.rm.kernel.util.PktClock
import com.rm.kernel.widget.WidgetUpdater
import java.util.concurrent.TimeUnit

class RefreshWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            // Refresh schedule from server (which rebuilds alarms)
            val result = ScheduleRepository.load()
            when (result) {
                is LoadResult.Fresh -> {
                    ReminderAlarmScheduler.rebuild(applicationContext, result.schedule)
                }
                is LoadResult.FromCache -> {
                    // Use cached schedule to rebuild alarms
                    ReminderAlarmScheduler.rebuild(applicationContext, result.schedule)
                }
                is LoadResult.Failed -> {
                    // Still try to rebuild from cache
                    ReminderAlarmScheduler.rebuildFromCache(applicationContext)
                }
            }
            ScoresRepository.refreshNow()
            StreakRepository.refreshNow()
            GuidanceRepository.refreshForToday()
            WidgetUpdater.updateAllWidgets(applicationContext)
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_PERIODIC_WORK_NAME = "kernel_widget_periodic_refresh"
        private const val UNIQUE_DAILY_WORK_NAME = "kernel_daily_refresh_0030_pkt"

        /** Every 30 minutes, only while connected. Safe to call from multiple receivers. */
        fun schedulePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<RefreshWorker>(30, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.LINEAR, 1, TimeUnit.MINUTES)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun cancelPeriodic(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_PERIODIC_WORK_NAME)
        }

        /**
         * Schedules a one-time refresh at 00:30 PKT (Asia/Karachi).
         * When this worker runs, it refreshes the schedule (rebuilds alarms)
         * and schedules the next day's 00:30 PKT one-time run.
         */
        fun scheduleDailyAt0030Pkt(context: Context) {
            val workManager = WorkManager.getInstance(context)
            workManager.cancelUniqueWork(UNIQUE_DAILY_WORK_NAME)

            val nowPkt = java.time.Instant.now().atZone(PktClock.zone)
            var targetPkt = nowPkt.withHour(0).withMinute(30).withSecond(0).withNano(0)

            // If it's already past 00:30 PKT today, schedule for tomorrow
            if (nowPkt.isAfter(targetPkt)) {
                targetPkt = targetPkt.plusDays(1)
            }

            val delayMillis = java.time.Duration.between(nowPkt.toInstant(), targetPkt.toInstant()).toMillis()

            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<RefreshWorker>()
                .setConstraints(constraints)
                .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .build()

            workManager.enqueueUniqueWork(
                UNIQUE_DAILY_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun cancelDaily(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_DAILY_WORK_NAME)
        }
    }
}
