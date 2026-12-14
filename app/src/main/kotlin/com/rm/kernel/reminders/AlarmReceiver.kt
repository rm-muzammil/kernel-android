package com.rm.kernel.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmReceiver : BroadcastReceiver() {

    companion object {
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_DESCRIPTION = "extra_description"
        const val EXTRA_CHANNEL = "extra_channel"
        const val EXTRA_HREF = "extra_href"
        const val EXTRA_KIND = "extra_kind"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: return
        val title = intent.getStringExtra(EXTRA_TITLE) ?: ""
        val description = intent.getStringExtra(EXTRA_DESCRIPTION)
        val href = intent.getStringExtra(EXTRA_HREF)
        val kind = intent.getStringExtra(EXTRA_KIND)
        val channelName = intent.getStringExtra(EXTRA_CHANNEL) ?: ReminderChannel.TASKS.name
        val channel = runCatching { ReminderChannel.valueOf(channelName) }.getOrDefault(ReminderChannel.TASKS)

        ReminderPreferences.clearSnoozeOverride(context, taskId)
        ReminderPreferences.removeActiveAlarm(context, taskId)

        ReminderNotifier.showNotification(
            context = context,
            taskId = taskId,
            title = title,
            description = description,
            channel = channel,
            href = href,
            kind = kind
        )
    }
}
