package com.rm.kernel.reminders

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import com.rm.kernel.MainActivity
import com.rm.kernel.config.BaseUrlProvider
import com.rm.kernel.ui.today.openInCustomTab

object ReminderNotifier {

    const val EXTRA_TAB = "extra_tab"
    const val TAB_TODAY = "today"
    const val EXTRA_OPEN_URL = "extra_open_url"

    fun showNotification(
        context: Context,
        taskId: String,
        title: String,
        description: String?,
        channel: ReminderChannel,
        href: String? = null,
        kind: String? = null
    ) {
        NotificationChannels.ensureChannels(context)

        val channelId = NotificationChannels.getChannelId(context, channel)

        // Content intent - tapping notification body opens MainActivity on Today tab
        val contentIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TAB, TAB_TODAY)
        }

        val contentPendingIntent = PendingIntent.getActivity(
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
            .setContentIntent(contentPendingIntent)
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

        // Add action buttons based on conditions
        addActionButtons(context, builder, taskId, href, kind, channel)

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        notificationManager?.notify(taskId.hashCode(), builder.build())
    }

    private fun addActionButtons(
        context: Context,
        builder: NotificationCompat.Builder,
        taskId: String,
        href: String?,
        kind: String?,
        channel: ReminderChannel
    ) {
        val hasHref = !href.isNullOrBlank()
        val isCommitment = kind == "commitment" || channel == ReminderChannel.COMMITMENTS

        // "Done" button: only when no href and not a commitment (prayers ARE allowed)
        if (!hasHref && !isCommitment) {
            val doneIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_DONE
                putExtra(NotificationActionReceiver.EXTRA_TASK_ID, taskId)
            }
            val donePendingIntent = PendingIntent.getBroadcast(
                context,
                taskId.hashCode() + 1,
                doneIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                NotificationCompat.Action.Builder(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    "Done",
                    donePendingIntent
                ).build()
            )
        }

        // "Snooze 10m" button: for all reminders
        val snoozeIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_SNOOZE
            putExtra(NotificationActionReceiver.EXTRA_TASK_ID, taskId)
        }
        val snoozePendingIntent = PendingIntent.getBroadcast(
            context,
            taskId.hashCode() + 2,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        builder.addAction(
            NotificationCompat.Action.Builder(
                android.R.drawable.ic_lock_idle_alarm,
                "Snooze 10m",
                snoozePendingIntent
            ).build()
        )

        // "Open" button: only when href is non-blank (adhkar items)
        if (hasHref) {
            val baseUrl = BaseUrlProvider.current()
            val fullUrl = if (href!!.startsWith("http")) href else "$baseUrl$href"

            // Use an intent that MainActivity will handle to open in Custom Tab
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_URL, fullUrl)
                putExtra(EXTRA_TAB, TAB_TODAY)
            }
            val openPendingIntent = PendingIntent.getActivity(
                context,
                taskId.hashCode() + 3,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                NotificationCompat.Action.Builder(
                    android.R.drawable.ic_menu_send,
                    "Open",
                    openPendingIntent
                ).build()
            )
        }
    }

    /** Call from MainActivity.onNewIntent to handle the "Open" action deep link. */
    fun handleOpenUrlIntent(context: Context, intent: Intent) {
        val url = intent.getStringExtra(EXTRA_OPEN_URL) ?: return
        // Open in Chrome Custom Tab
        openInCustomTab(context as android.app.Activity, url)
        // Notification is auto-cancelled when the action button is clicked
    }
}
