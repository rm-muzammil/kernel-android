package com.rm.kernel.reminders

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.net.Uri
import android.provider.Settings

data class CustomSoundStatus(
    val prayersCustom: Boolean,
    val tasksCustom: Boolean,
    val commitmentsCustom: Boolean
)

object NotificationChannels {

    private const val RAW_PRAYER_CHIME = "prayer_chime"
    private const val RAW_TASK_CHIME = "task_chime"
    private const val RAW_COMMITMENT_CHIME = "commitment_chime"

    fun getChannelId(context: Context, channel: ReminderChannel): String {
        val version = ReminderPreferences.getChannelVersion(context, channel)
        return formatChannelId(channel, version)
    }

    fun formatChannelId(channel: ReminderChannel, version: Int): String =
        "${channel.name.lowercase()}_v$version"

    fun areCustomSoundsActive(context: Context): CustomSoundStatus = CustomSoundStatus(
        prayersCustom = hasCustomSoundResource(context, RAW_PRAYER_CHIME),
        tasksCustom = hasCustomSoundResource(context, RAW_TASK_CHIME),
        commitmentsCustom = hasCustomSoundResource(context, RAW_COMMITMENT_CHIME)
    )

    fun hasCustomSound(context: Context, channel: ReminderChannel): Boolean = when (channel) {
        ReminderChannel.PRAYERS -> hasCustomSoundResource(context, RAW_PRAYER_CHIME)
        ReminderChannel.TASKS -> hasCustomSoundResource(context, RAW_TASK_CHIME)
        ReminderChannel.COMMITMENTS -> hasCustomSoundResource(context, RAW_COMMITMENT_CHIME)
    }

    fun ensureChannels(context: Context) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        // Delete any old v1 channels before creating v2 channels
        deleteOldChannels(notificationManager)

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

        ensureChannelWithSoundCheck(
            context = context,
            notificationManager = notificationManager,
            channel = ReminderChannel.COMMITMENTS,
            channelName = "Commitment Reminders",
            channelDescription = "Lead time reminders for upcoming commitments",
            importance = NotificationManager.IMPORTANCE_HIGH,
            rawResourceName = RAW_COMMITMENT_CHIME
        )
    }

    private fun deleteOldChannels(notificationManager: NotificationManager) {
        // Delete old v1 channels that existed before the version bump
        val oldChannelIds = listOf(
            "prayers_v1",
            "tasks_v1",
            "commitments_v1"
        )
        oldChannelIds.forEach { notificationManager.deleteNotificationChannel(it) }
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
            .setUsage(AudioAttributes.USAGE_ALARM)
            .build()

        val notificationChannel = NotificationChannel(channelId, channelName, importance).apply {
            description = channelDescription
            setSound(soundUri, audioAttributes)
            enableVibration(true)
        }
        notificationManager.createNotificationChannel(notificationChannel)
    }

    private fun hasCustomSoundResource(context: Context, resName: String): Boolean {
        val resId = context.resources.getIdentifier(resName, "raw", context.packageName)
        return resId != 0
    }
}
