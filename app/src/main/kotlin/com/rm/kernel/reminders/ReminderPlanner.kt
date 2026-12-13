package com.rm.kernel.reminders

import com.rm.kernel.data.schedule.ScheduleResponse
import com.rm.kernel.data.schedule.ScheduledTask
import com.rm.kernel.util.PktClock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

enum class ReminderChannel {
    PRAYERS,
    TASKS,
    COMMITMENTS
}

data class ReminderChannelSettings(
    val prayersEnabled: Boolean = true,
    val tasksEnabled: Boolean = true,
    val commitmentsEnabled: Boolean = true
) {
    fun isEnabled(channel: ReminderChannel): Boolean = when (channel) {
        ReminderChannel.PRAYERS -> prayersEnabled
        ReminderChannel.TASKS -> tasksEnabled
        ReminderChannel.COMMITMENTS -> commitmentsEnabled
    }
}

data class PlannedReminder(
    val taskId: String,
    val title: String,
    val channel: ReminderChannel,
    val triggerTimeMillis: Long,
    val isSnoozed: Boolean = false,
    val description: String? = null
)

object ReminderPlanner {
    private const val COMMITMENT_LEAD_MINUTES = 10L

    fun plan(
        schedule: ScheduleResponse,
        nowMillis: Long,
        channels: ReminderChannelSettings = ReminderChannelSettings(),
        snoozeOverrides: Map<String, Long> = emptyMap()
    ): List<PlannedReminder> {
        val scheduleDate = PktClock.parseDate(schedule.date) ?: return emptyList()
        return plan(
            scheduleDate = scheduleDate,
            tasks = schedule.allDistinctTasks(),
            nowMillis = nowMillis,
            isCommitmentTask = { id -> schedule.isCommitmentTask(id) },
            channels = channels,
            snoozeOverrides = snoozeOverrides
        )
    }

    fun plan(
        scheduleDate: LocalDate,
        tasks: List<ScheduledTask>,
        nowMillis: Long,
        isCommitmentTask: (String) -> Boolean = { false },
        channels: ReminderChannelSettings = ReminderChannelSettings(),
        snoozeOverrides: Map<String, Long> = emptyMap()
    ): List<PlannedReminder> {
        // Deduplicate before status filtering so the first occurrence always wins.
        val distinctTasks = tasks.distinctBy { it.id }

        val planned = mutableListOf<PlannedReminder>()
        for (task in distinctTasks) {
            if (task.id.isBlank()) continue
            if (task.status != "pending") continue

            val channel = resolveChannel(task, isCommitmentTask)
            if (task.locked && channel != ReminderChannel.COMMITMENTS) continue
            if (!channels.isEnabled(channel)) continue

            val snoozedAt = snoozeOverrides[task.id]
            val triggerMillis = if (snoozedAt != null) {
                snoozedAt
            } else {
                computeTriggerMillis(scheduleDate, task, channel) ?: continue
            }

            if (triggerMillis <= nowMillis) continue

            planned.add(
                PlannedReminder(
                    taskId = task.id,
                    title = task.title,
                    channel = channel,
                    triggerTimeMillis = triggerMillis,
                    isSnoozed = snoozedAt != null,
                    description = task.description.takeIf { it.isNotBlank() }
                )
            )
        }

        return planned.sortedWith(
            compareBy<PlannedReminder>({ it.triggerTimeMillis }, { it.taskId })
        )
    }

    private fun resolveChannel(
        task: ScheduledTask,
        isCommitmentTask: (String) -> Boolean
    ): ReminderChannel = when {
        task.type == "prayer" || task.kind == "prayer" -> ReminderChannel.PRAYERS
        task.kind == "commitment" || isCommitmentTask(task.id) -> ReminderChannel.COMMITMENTS
        else -> ReminderChannel.TASKS
    }

    private fun computeTriggerMillis(
        scheduleDate: LocalDate,
        task: ScheduledTask,
        channel: ReminderChannel
    ): Long? {
        val rawTime = when (channel) {
            ReminderChannel.PRAYERS -> task.notifyAt
            ReminderChannel.COMMITMENTS -> task.startTime?.takeIf { it.isNotBlank() } ?: task.time
            ReminderChannel.TASKS -> task.notifyAt?.takeIf { it.isNotBlank() } ?: task.time
        }
        val localTime = parseLocalTime(rawTime) ?: return null
        val triggerZdt = ZonedDateTime.of(scheduleDate, localTime, PktClock.zone)
        val adjustedZdt = if (channel == ReminderChannel.COMMITMENTS) {
            triggerZdt.minusMinutes(COMMITMENT_LEAD_MINUTES)
        } else {
            triggerZdt
        }
        return adjustedZdt.toInstant().toEpochMilli()
    }

    private fun parseLocalTime(text: String?): LocalTime? {
        if (text.isNullOrBlank()) return null
        val parts = text.trim().split(":")
        if (parts.size != 2) return null
        val hourPart = parts[0]
        val minutePart = parts[1]
        if (hourPart.length !in 1..2 || minutePart.length != 2) return null
        if (!hourPart.all { it.isDigit() } || !minutePart.all { it.isDigit() }) return null
        val hour = hourPart.toIntOrNull() ?: return null
        val minute = minutePart.toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return LocalTime.of(hour, minute)
    }
}
