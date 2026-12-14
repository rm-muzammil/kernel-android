package com.rm.kernel.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.rm.kernel.data.schedule.ScheduleCache
import com.rm.kernel.data.schedule.ScheduleResponse
import com.rm.kernel.util.PktClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object ReminderAlarmScheduler {

    fun rebuild(context: Context, schedule: ScheduleResponse) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val nowMillis = System.currentTimeMillis()
        val channels = ReminderPreferences.getChannelSettings(context)
        val snoozes = ReminderPreferences.getSnoozeOverrides(context)

        val plannedList = ReminderPlanner.plan(
            schedule = schedule,
            nowMillis = nowMillis,
            channels = channels,
            snoozeOverrides = snoozes
        )

        val activeAlarms = ReminderPreferences.getActiveAlarms(context)
        val plannedTaskIds = plannedList.map { it.taskId }.toSet()

        // Cancel stale alarms
        activeAlarms.forEach { (taskId, reqCode) ->
            if (taskId !in plannedTaskIds) {
                cancelAlarm(context, alarmManager, reqCode)
            }
        }

        val newActiveAlarms = mutableMapOf<String, Int>()

        // Schedule planned reminders
        for (planned in plannedList) {
            val reqCode = planned.taskId.hashCode()
            scheduleAlarm(context, alarmManager, planned, reqCode, schedule)
            newActiveAlarms[planned.taskId] = reqCode
        }

        ReminderPreferences.setActiveAlarms(context, newActiveAlarms)
    }

    fun rebuildFromCache(context: Context) {
        CoroutineScope(Dispatchers.IO).launch {
            val cached = ScheduleCache.read() ?: return@launch
            rebuild(context, cached.schedule)
        }
    }

    private fun scheduleAlarm(
        context: Context,
        alarmManager: AlarmManager,
        planned: PlannedReminder,
        requestCode: Int,
        schedule: ScheduleResponse
    ) {
        // Find the original task to get href and kind
        val task = schedule.findTask(planned.taskId)

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(AlarmReceiver.EXTRA_TASK_ID, planned.taskId)
            putExtra(AlarmReceiver.EXTRA_TITLE, planned.title)
            putExtra(AlarmReceiver.EXTRA_DESCRIPTION, planned.description)
            putExtra(AlarmReceiver.EXTRA_CHANNEL, planned.channel.name)
            task?.href?.let { putExtra(AlarmReceiver.EXTRA_HREF, it) }
            task?.kind?.let { putExtra(AlarmReceiver.EXTRA_KIND, it) }
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val canScheduleExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        if (canScheduleExact) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                planned.triggerTimeMillis,
                pendingIntent
            )
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                planned.triggerTimeMillis,
                pendingIntent
            )
        }
    }

    private fun cancelAlarm(
        context: Context,
        alarmManager: AlarmManager,
        requestCode: Int
    ) {
        val intent = Intent(context, AlarmReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }
}
