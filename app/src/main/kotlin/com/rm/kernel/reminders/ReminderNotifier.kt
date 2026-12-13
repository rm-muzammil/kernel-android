package com.rm.kernel.reminders

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.rm.kernel.MainActivity

object ReminderNotifier {

    const val EXTRA_TAB = "extra_tab"
    const val TAB_TODAY = "today"

    fun showNotification(
        context: Context,
        taskId: String,
        title: String,
        description: String?,
        channel: ReminderChannel
    ) {
        NotificationChannels.ensureChannels(context)

        val channelId = NotificationChannels.getChannelId(context, channel)

        val contentIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TAB, TAB_TODAY)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            taskId.hashCode(),
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(description)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setPriority(
                if (channel == ReminderChannel.COMMITMENTS) {
                    NotificationCompat.PRIORITY_DEFAULT
                } else {
                    NotificationCompat.PRIORITY_HIGH
                }
            )

        if (!description.isNullOrBlank()) {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(description))
        }

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        notificationManager?.notify(taskId.hashCode(), builder.build())
    }
}
