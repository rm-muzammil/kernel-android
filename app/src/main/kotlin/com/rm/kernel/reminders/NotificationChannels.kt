package com.rm.kernel.reminders

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.net.Uri
import android.provider.Settings

data class CustomSoundStatus(
    val prayersCustom: Boolean,
    val tasksCustom: Boolean
)

object NotificationChannels {

    private const val RAW_PRAYER_CHIME = "prayer_chime"
    private const val RAW_TASK_CHIME = "task_chime"

    fun getChannelId(context: Context, channel: ReminderChannel): String {
        val version = ReminderPreferences.getChannelVersion(context, channel)
        return formatChannelId(channel, version)
    }

    fun formatChannelId(channel: ReminderChannel, version: Int): String =
        "${channel.name.lowercase()}_v$version"

    fun areCustomSoundsActive(context: Context): CustomSoundStatus = CustomSoundStatus(
        prayersCustom = hasCustomSoundResource(context, RAW_PRAYER_CHIME),
        tasksCustom = hasCustomSoundResource(context, RAW_TASK_CHIME)
    )

    fun hasCustomSound(context: Context, channel: ReminderChannel): Boolean = when (channel) {
        ReminderChannel.PRAYERS -> hasCustomSoundResource(context, RAW_PRAYER_CHIME)
        ReminderChannel.TASKS -> hasCustomSoundResource(context, RAW_TASK_CHIME)
        ReminderChannel.COMMITMENTS -> false
    }

    fun ensureChannels(context: Context) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        ensureChannelWithSoundCheck(
            context = context,
            notificationManager = notificationManager,
            channel = ReminderChannel.PRAYERS,
            channelName = "Prayer Reminders",
            channelDescription = "Reminders for scheduled prayers",
            importance = NotificationManager.IMPORTANCE_HIGH,
            rawResourceName = RAW_PRAYER_CHIME
        )

        ensureChannelWithSoundCheck(
            context = context,
            notificationManager = notificationManager,
            channel = ReminderChannel.TASKS,
            channelName = "Task Reminders",
            channelDescription = "Reminders for scheduled tasks",
            importance = NotificationManager.IMPORTANCE_HIGH,
            rawResourceName = RAW_TASK_CHIME
        )

        ensureCommitmentsChannel(context, notificationManager)
    }

    private fun ensureChannelWithSoundCheck(
        context: Context,
        notificationManager: NotificationManager,
        channel: ReminderChannel,
        channelName: String,
        channelDescription: String,
        importance: Int,
        rawResourceName: String
    ) {
        val currentHasSound = hasCustomSoundResource(context, rawResourceName)
        val lastSoundState = ReminderPreferences.getLastCustomSoundState(context, channel)
        var version = ReminderPreferences.getChannelVersion(context, channel)

        if (lastSoundState == null) {
            // First initialization
            ReminderPreferences.setLastCustomSoundState(context, channel, currentHasSound)
            ReminderPreferences.setChannelVersion(context, channel, version)
        } else if (lastSoundState != currentHasSound) {
            // Sound availability changed! Delete old channel and bump version
            val oldChannelId = formatChannelId(channel, version)
            notificationManager.deleteNotificationChannel(oldChannelId)
            version += 1
            ReminderPreferences.setChannelVersion(context, channel, version)
            ReminderPreferences.setLastCustomSoundState(context, channel, currentHasSound)
        }

        val channelId = formatChannelId(channel, version)
        val soundUri = if (currentHasSound) {
            Uri.parse("android.resource://${context.packageName}/raw/$rawResourceName")
        } else {
            Settings.System.DEFAULT_NOTIFICATION_URI
        }

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .build()

        val notificationChannel = NotificationChannel(channelId, channelName, importance).apply {
            description = channelDescription
            setSound(soundUri, audioAttributes)
            enableVibration(true)
        }
        notificationManager.createNotificationChannel(notificationChannel)
    }

    private fun ensureCommitmentsChannel(
        context: Context,
        notificationManager: NotificationManager
    ) {
        val version = ReminderPreferences.getChannelVersion(context, ReminderChannel.COMMITMENTS)
        val channelId = formatChannelId(ReminderChannel.COMMITMENTS, version)
        val channel = NotificationChannel(
            channelId,
            "Commitments",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Lead time reminders for upcoming commitments"
            setSound(
                Settings.System.DEFAULT_NOTIFICATION_URI,
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .build()
            )
            enableVibration(true)
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun hasCustomSoundResource(context: Context, resName: String): Boolean {
        val resId = context.resources.getIdentifier(resName, "raw", context.packageName)
        return resId != 0
    }
}
