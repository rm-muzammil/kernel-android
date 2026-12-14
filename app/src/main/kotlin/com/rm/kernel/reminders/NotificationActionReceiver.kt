package com.rm.kernel.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.BackoffPolicy
import java.util.concurrent.TimeUnit

/**
 * Receives notification action clicks and delegates to workers.
 * Actions:
 * - "done": enqueues TaskActionWorker to call setStatus(taskId, "done")
 * - "snooze": saves local snooze override and rebuilds alarms from cache
 * - "open": handled by MainActivity via intent extra (not this receiver)
 */
class NotificationActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_DONE = "com.rm.kernel.ACTION_DONE"
        const val ACTION_SNOOZE = "com.rm.kernel.ACTION_SNOOZE"
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_HREF = "extra_href"
        const val EXTRA_KIND = "extra_kind"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: return

        when (action) {
            ACTION_DONE -> {
                // Cancel the notification
                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
                notificationManager?.cancel(taskId.hashCode())

                // Enqueue TaskActionWorker to call setStatus(taskId, "done")
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()

                val request = OneTimeWorkRequestBuilder<TaskActionWorker>()
                    .setConstraints(constraints)
                    .setInputData(androidx.work.Data.Builder()
                        .putString(TaskActionWorker.INPUT_TASK_ID, taskId)
                        .putString(TaskActionWorker.INPUT_ACTION, "done")
                        .build())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                    .build()

                WorkManager.getInstance(context).enqueue(request)
            }
            ACTION_SNOOZE -> {
                // Cancel the notification
                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
                notificationManager?.cancel(taskId.hashCode())

                // Save local snooze override (now + 10 minutes)
                val snoozeTime = System.currentTimeMillis() + 10 * 60 * 1000
                ReminderPreferences.setSnoozeOverride(context, taskId, snoozeTime)

                // Rebuild alarms from cache (no server call)
                ReminderAlarmScheduler.rebuildFromCache(context)
            }
        }
    }
}