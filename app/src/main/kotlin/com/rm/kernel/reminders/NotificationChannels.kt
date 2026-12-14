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

    private const val MIN_PRAYERS_VERSION = 2
    private const val MIN_TASKS_VERSION = 3
    private const val MIN_COMMITMENTS_VERSION = 3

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

        deleteOldChannels(notificationManager)

        ensureMinChannelVersion(context, ReminderChannel.PRAYERS, MIN_PRAYERS_VERSION)
        ensureMinChannelVersion(context, ReminderChannel.TASKS, MIN_TASKS_VERSION)
        ensureMinChannelVersion(context, ReminderChannel.COMMITMENTS, MIN_COMMITMENTS_VERSION)

        ensureChannelWithSoundCheck(
            context = context,
            notificationManager = notificationManager,
            channel = ReminderChannel.PRAYERS,
            channelName = "Prayer Reminders",
            channelDescription = "Reminders for scheduled prayers",
            importance = NotificationManager.IMPORTANCE_HIGH,
            rawResourceName = RAW_PRAYER_CHIME,
            audioUsage = AudioAttributes.USAGE_ALARM
        )

        ensureChannelWithSoundCheck(
            context = context,
            notificationManager = notificationManager,
            channel = ReminderChannel.TASKS,
            channelName = "Task Reminders",
            channelDescription = "Reminders for scheduled tasks",
            importance = NotificationManager.IMPORTANCE_HIGH,
            rawResourceName = RAW_TASK_CHIME,
            audioUsage = AudioAttributes.USAGE_NOTIFICATION
        )

        ensureChannelWithSoundCheck(
            context = context,
            notificationManager = notificationManager,
            channel = ReminderChannel.COMMITMENTS,
            channelName = "Commitment Reminders",
            channelDescription = "Lead time reminders for upcoming commitments",
            importance = NotificationManager.IMPORTANCE_HIGH,
            rawResourceName = RAW_COMMITMENT_CHIME,
            audioUsage = AudioAttributes.USAGE_NOTIFICATION
        )
    }

    private fun ensureMinChannelVersion(
        context: Context,
        channel: ReminderChannel,
        minVersion: Int
    ) {
        val current = ReminderPreferences.getChannelVersion(context, channel)
        if (current < minVersion) {
            ReminderPreferences.setChannelVersion(context, channel, minVersion)
        }
    }

    private fun deleteOldChannels(notificationManager: NotificationManager) {
        val oldChannelIds = listOf(
            "prayers_v1",
            "tasks_v1",
            "tasks_v2",
            "commitments_v1",
            "commitments_v2"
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
        rawResourceName: String,
        audioUsage: Int
    ) {
        val currentHasSound = hasCustomSoundResource(context, rawResourceName)
        val lastSoundState = ReminderPreferences.getLastCustomSoundState(context, channel)
        var version = ReminderPreferences.getChannelVersion(context, channel)

        if (lastSoundState == null) {
            ReminderPreferences.setLastCustomSoundState(context, channel, currentHasSound)
            ReminderPreferences.setChannelVersion(context, channel, version)
        } else if (lastSoundState != currentHasSound) {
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
            .setUsage(audioUsage)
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