package com.rm.kernel.reminders

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        when (action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                NotificationChannels.ensureChannels(context)
                ReminderAlarmScheduler.rebuildFromCache(context)
                // Schedule the daily 00:30 PKT refresh
                com.rm.kernel.worker.RefreshWorker.scheduleDailyAt0030Pkt(context)
            }
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                // User granted/denied exact alarm permission - reschedule exact alarms
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? android.app.AlarmManager
                    if (alarmManager?.canScheduleExactAlarms() == true) {
                        ReminderAlarmScheduler.rebuildFromCache(context)
                    }
                }
            }
        }
    }
}
