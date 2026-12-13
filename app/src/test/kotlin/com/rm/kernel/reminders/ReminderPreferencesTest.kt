package com.rm.kernel.reminders

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderPreferencesTest {

    @Test
    fun `channel formatting generates expected versioned channel ID`() {
        assertEquals("prayers_v1", NotificationChannels.formatChannelId(ReminderChannel.PRAYERS, 1))
        assertEquals("tasks_v2", NotificationChannels.formatChannelId(ReminderChannel.TASKS, 2))
        assertEquals("commitments_v3", NotificationChannels.formatChannelId(ReminderChannel.COMMITMENTS, 3))
    }

    @Test
    fun `channel settings data class defaults to true for all channels`() {
        val settings = ReminderChannelSettings()
        assertTrue(settings.prayersEnabled)
        assertTrue(settings.tasksEnabled)
        assertTrue(settings.commitmentsEnabled)
        assertTrue(settings.isEnabled(ReminderChannel.PRAYERS))
        assertTrue(settings.isEnabled(ReminderChannel.TASKS))
        assertTrue(settings.isEnabled(ReminderChannel.COMMITMENTS))
    }
}
