package com.rm.kernel.reminders

import android.content.Context
import android.content.SharedPreferences

object ReminderPreferences {

    private const val PREFS_REMINDERS = "kernel_reminders"
    private const val PREFS_SNOOZES = "kernel_reminder_snoozes"
    private const val PREFS_ACTIVE_ALARMS = "kernel_active_alarms"

    private const val KEY_PRAYERS_ENABLED = "channel_prayers_enabled"
    private const val KEY_TASKS_ENABLED = "channel_tasks_enabled"
    private const val KEY_COMMITMENTS_ENABLED = "channel_commitments_enabled"

    private const val KEY_VERSION_PREFIX = "channel_version_"
    private const val KEY_SOUND_STATE_PREFIX = "channel_sound_custom_"

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_REMINDERS, Context.MODE_PRIVATE)

    // --- Channel Enabled Toggles ---

    fun isChannelEnabled(context: Context, channel: ReminderChannel): Boolean {
        val p = prefs(context)
        return when (channel) {
            ReminderChannel.PRAYERS -> p.getBoolean(KEY_PRAYERS_ENABLED, true)
            ReminderChannel.TASKS -> p.getBoolean(KEY_TASKS_ENABLED, true)
            ReminderChannel.COMMITMENTS -> p.getBoolean(KEY_COMMITMENTS_ENABLED, true)
        }
    }

    fun setChannelEnabled(context: Context, channel: ReminderChannel, enabled: Boolean) {
        val key = when (channel) {
            ReminderChannel.PRAYERS -> KEY_PRAYERS_ENABLED
            ReminderChannel.TASKS -> KEY_TASKS_ENABLED
            ReminderChannel.COMMITMENTS -> KEY_COMMITMENTS_ENABLED
        }
        prefs(context).edit().putBoolean(key, enabled).apply()
    }

    fun getChannelSettings(context: Context): ReminderChannelSettings {
        val p = prefs(context)
        return ReminderChannelSettings(
            prayersEnabled = p.getBoolean(KEY_PRAYERS_ENABLED, true),
            tasksEnabled = p.getBoolean(KEY_TASKS_ENABLED, true),
            commitmentsEnabled = p.getBoolean(KEY_COMMITMENTS_ENABLED, true)
        )
    }

    // --- Channel Version & Custom Sound Tracking ---

    fun getChannelVersion(context: Context, channel: ReminderChannel): Int {
        val key = KEY_VERSION_PREFIX + channel.name.lowercase()
        return prefs(context).getInt(key, 1)
    }

    fun setChannelVersion(context: Context, channel: ReminderChannel, version: Int) {
        val key = KEY_VERSION_PREFIX + channel.name.lowercase()
        prefs(context).edit().putInt(key, version).apply()
    }

    /**
     * Returns null if sound state has never been recorded yet (first run).
     */
    fun getLastCustomSoundState(context: Context, channel: ReminderChannel): Boolean? {
        val key = KEY_SOUND_STATE_PREFIX + channel.name.lowercase()
        val p = prefs(context)
        return if (p.contains(key)) p.getBoolean(key, false) else null
    }

    fun setLastCustomSoundState(context: Context, channel: ReminderChannel, hasSound: Boolean) {
        val key = KEY_SOUND_STATE_PREFIX + channel.name.lowercase()
        prefs(context).edit().putBoolean(key, hasSound).apply()
    }

    // --- Local Snooze Overrides (taskId -> triggerEpochMillis) ---

    fun getSnoozeOverrides(context: Context): Map<String, Long> {
        val p = context.getSharedPreferences(PREFS_SNOOZES, Context.MODE_PRIVATE)
        return p.all.mapNotNull { (taskId, value) ->
            val millis = (value as? Number)?.toLong() ?: return@mapNotNull null
            taskId to millis
        }.toMap()
    }

    fun setSnoozeOverride(context: Context, taskId: String, triggerEpochMillis: Long) {
        context.getSharedPreferences(PREFS_SNOOZES, Context.MODE_PRIVATE)
            .edit()
            .putLong(taskId, triggerEpochMillis)
            .apply()
    }

    fun clearSnoozeOverride(context: Context, taskId: String) {
        context.getSharedPreferences(PREFS_SNOOZES, Context.MODE_PRIVATE)
            .edit()
            .remove(taskId)
            .apply()
    }

    fun clearAllSnoozes(context: Context) {
        context.getSharedPreferences(PREFS_SNOOZES, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
    }

    // --- Active Alarms (taskId -> requestCode) ---

    fun getActiveAlarms(context: Context): Map<String, Int> {
        val p = context.getSharedPreferences(PREFS_ACTIVE_ALARMS, Context.MODE_PRIVATE)
        return p.all.mapNotNull { (taskId, value) ->
            val reqCode = (value as? Number)?.toInt() ?: return@mapNotNull null
            taskId to reqCode
        }.toMap()
    }

    fun setActiveAlarms(context: Context, alarms: Map<String, Int>) {
        val editor = context.getSharedPreferences(PREFS_ACTIVE_ALARMS, Context.MODE_PRIVATE).edit()
        editor.clear()
        alarms.forEach { (taskId, reqCode) -> editor.putInt(taskId, reqCode) }
        editor.apply()
    }

    fun removeActiveAlarm(context: Context, taskId: String) {
        context.getSharedPreferences(PREFS_ACTIVE_ALARMS, Context.MODE_PRIVATE)
            .edit()
            .remove(taskId)
            .apply()
    }

    fun clearActiveAlarms(context: Context) {
        context.getSharedPreferences(PREFS_ACTIVE_ALARMS, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
    }
}
