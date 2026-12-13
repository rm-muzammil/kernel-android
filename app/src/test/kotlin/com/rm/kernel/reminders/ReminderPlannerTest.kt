package com.rm.kernel.reminders

import com.rm.kernel.data.schedule.ScheduleResponse
import com.rm.kernel.data.schedule.ScheduledTask
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.TimeZone

class ReminderPlannerTest {

    private lateinit var originalTimeZone: TimeZone
    private val pktZone = ZoneId.of("Asia/Karachi")
    private val scheduleDate = "2026-12-14"

    @Before
    fun setUp() {
        originalTimeZone = TimeZone.getDefault()
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(originalTimeZone)
    }

    private fun pktMillis(hour: Int, minute: Int, dayOffset: Long = 0): Long =
        ZonedDateTime.of(2026, 12, 14, hour, minute, 0, 0, pktZone)
            .plusDays(dayOffset)
            .toInstant()
            .toEpochMilli()

    @Test
    fun `routes prayers tasks and commitments including locked commitments at expected PKT trigger times`() {
        val now = pktMillis(4, 0)
        val fajr = ScheduledTask(
            id = "prayer-fajr",
            kind = "prayer",
            type = "prayer",
            title = "Fajr",
            time = "05:15",
            notifyAt = "05:30",
            status = "pending"
        )
        val asrByTypeOnly = ScheduledTask(
            id = "prayer-asr",
            kind = "faith",
            type = "prayer",
            title = "Asr",
            time = "15:10",
            notifyAt = "15:25",
            status = "pending"
        )
        val taskWithNotifyAt = ScheduledTask(
            id = "task-1",
            kind = "track",
            type = "deep-work",
            title = "Deep Work",
            time = "09:00",
            notifyAt = "08:55",
            status = "pending"
        )
        val taskFallbackToTime = ScheduledTask(
            id = "task-2",
            kind = "flexible",
            type = "task",
            title = "Review notes",
            time = "10:00",
            notifyAt = "  ",
            status = "pending"
        )
        val lockedCommitment = ScheduledTask(
            id = "commit-1",
            kind = "commitment",
            type = "event",
            title = "Standup",
            time = "11:30",
            startTime = "11:00",
            locked = true,
            status = "pending"
        )
        val commitmentFromGroupFallback = ScheduledTask(
            id = "commit-2",
            kind = "flexible",
            type = "task",
            title = "Doctor",
            time = "14:00",
            startTime = null,
            locked = true,
            status = "pending"
        )

        val schedule = ScheduleResponse(
            date = scheduleDate,
            tasks = listOf(taskFallbackToTime, lockedCommitment, fajr, taskWithNotifyAt, asrByTypeOnly),
            commitments = listOf(commitmentFromGroupFallback)
        )

        val result = ReminderPlanner.plan(schedule, nowMillis = now)

        assertEquals(
            listOf(
                PlannedReminder("prayer-fajr", "Fajr", ReminderChannel.PRAYERS, pktMillis(5, 30)),
                PlannedReminder("task-1", "Deep Work", ReminderChannel.TASKS, pktMillis(8, 55)),
                PlannedReminder("task-2", "Review notes", ReminderChannel.TASKS, pktMillis(10, 0)),
                PlannedReminder("commit-1", "Standup", ReminderChannel.COMMITMENTS, pktMillis(10, 50)),
                PlannedReminder("commit-2", "Doctor", ReminderChannel.COMMITMENTS, pktMillis(13, 50)),
                PlannedReminder("prayer-asr", "Asr", ReminderChannel.PRAYERS, pktMillis(15, 25))
            ),
            result
        )
    }

    @Test
    fun `commitment just after midnight subtracts 10 minutes onto previous PKT day`() {
        val now = pktMillis(23, 45, dayOffset = -1)
        val midnightCommitment = ScheduledTask(
            id = "commit-midnight",
            kind = "commitment",
            title = "Late sync",
            startTime = "00:05",
            status = "pending"
        )

        val schedule = ScheduleResponse(date = scheduleDate, tasks = listOf(midnightCommitment))
        val result = ReminderPlanner.plan(schedule, nowMillis = now)

        assertEquals(1, result.size)
        assertEquals(pktMillis(23, 55, dayOffset = -1), result.single().triggerTimeMillis)
    }

    @Test
    fun `skips non-pending locked non-commitments past times and malformed times`() {
        val now = pktMillis(10, 0)
        val tasks = listOf(
            ScheduledTask(id = "done-1", kind = "track", title = "Done", notifyAt = "12:00", status = "done"),
            ScheduledTask(id = "skip-1", kind = "track", title = "Skipped", notifyAt = "12:00", status = "skipped"),
            ScheduledTask(id = "miss-1", kind = "track", title = "Missed", notifyAt = "12:00", status = "missed"),
            ScheduledTask(id = "resch-1", kind = "track", title = "Rescheduled", notifyAt = "12:00", status = "rescheduled"),
            ScheduledTask(id = "locked-task", kind = "track", title = "Locked task", notifyAt = "12:00", locked = true, status = "pending"),
            ScheduledTask(id = "past-task", kind = "track", title = "Past", notifyAt = "09:59", status = "pending"),
            ScheduledTask(id = "exact-now", kind = "track", title = "Now", notifyAt = "10:00", status = "pending"),
            ScheduledTask(id = "bad-hour", kind = "track", title = "Bad", notifyAt = "24:00", status = "pending"),
            ScheduledTask(id = "bad-min", kind = "track", title = "Bad", notifyAt = "12:60", status = "pending"),
            ScheduledTask(id = "bad-pad", kind = "track", title = "Bad", notifyAt = "12:5", status = "pending"),
            ScheduledTask(id = "bad-sign", kind = "track", title = "Bad", notifyAt = "-0:30", status = "pending"),
            ScheduledTask(id = "bad-text", kind = "track", title = "Bad", notifyAt = "not-a-time", status = "pending"),
            ScheduledTask(id = "bad-empty", kind = "track", title = "Bad", time = "", notifyAt = null, status = "pending"),
            ScheduledTask(id = "prayer-no-notify", kind = "prayer", type = "prayer", title = "Dhuhr", time = "12:30", notifyAt = null, status = "pending"),
            ScheduledTask(id = "valid-b", kind = "track", title = "Valid B", notifyAt = "11:00", status = "pending"),
            ScheduledTask(id = "valid-a", kind = "track", title = "Valid A", notifyAt = "11:00", status = "pending")
        )

        val schedule = ScheduleResponse(date = scheduleDate, tasks = tasks)
        val result = ReminderPlanner.plan(schedule, nowMillis = now)

        assertEquals(listOf("valid-a", "valid-b"), result.map { it.taskId })
    }

    @Test
    fun `deduplicates by task id with first item winning`() {
        val now = pktMillis(6, 0)
        val firstTask = ScheduledTask(
            id = "dup-1",
            kind = "track",
            title = "First version",
            notifyAt = "09:00",
            status = "pending"
        )
        val duplicateInVisible = ScheduledTask(
            id = "dup-1",
            kind = "track",
            title = "Second version",
            notifyAt = "15:00",
            status = "pending"
        )
        val doneFirst = ScheduledTask(
            id = "dup-done",
            kind = "track",
            title = "Done first",
            notifyAt = "10:00",
            status = "done"
        )
        val pendingSecond = ScheduledTask(
            id = "dup-done",
            kind = "track",
            title = "Pending later",
            notifyAt = "11:00",
            status = "pending"
        )

        val schedule = ScheduleResponse(
            date = scheduleDate,
            tasks = listOf(firstTask, doneFirst),
            visible = listOf(duplicateInVisible, pendingSecond)
        )

        val result = ReminderPlanner.plan(schedule, nowMillis = now)

        assertEquals(1, result.size)
        assertEquals("dup-1", result.single().taskId)
        assertEquals("First version", result.single().title)
        assertEquals(pktMillis(9, 0), result.single().triggerTimeMillis)
    }

    @Test
    fun `respects per-channel enable and disable toggles`() {
        val now = pktMillis(4, 0)
        val schedule = ScheduleResponse(
            date = scheduleDate,
            tasks = listOf(
                ScheduledTask(id = "p1", type = "prayer", title = "Fajr", notifyAt = "05:30", status = "pending"),
                ScheduledTask(id = "t1", kind = "track", title = "Task", notifyAt = "09:00", status = "pending"),
                ScheduledTask(id = "c1", kind = "commitment", title = "Meeting", startTime = "11:00", status = "pending")
            )
        )

        val prayersOnly = ReminderPlanner.plan(
            schedule,
            now,
            channels = ReminderChannelSettings(prayersEnabled = true, tasksEnabled = false, commitmentsEnabled = false)
        )
        assertEquals(listOf("p1"), prayersOnly.map { it.taskId })

        val tasksOnly = ReminderPlanner.plan(
            schedule,
            now,
            channels = ReminderChannelSettings(prayersEnabled = false, tasksEnabled = true, commitmentsEnabled = false)
        )
        assertEquals(listOf("t1"), tasksOnly.map { it.taskId })

        val commitmentsOnly = ReminderPlanner.plan(
            schedule,
            now,
            channels = ReminderChannelSettings(prayersEnabled = false, tasksEnabled = false, commitmentsEnabled = true)
        )
        assertEquals(listOf("c1"), commitmentsOnly.map { it.taskId })
    }

    @Test
    fun `applies local snooze overrides only to pending eligible tasks in the future`() {
        val now = pktMillis(10, 0)
        val pastPendingTask = ScheduledTask(
            id = "snooze-me",
            kind = "track",
            title = "Snoozed task",
            notifyAt = "09:30",
            status = "pending"
        )
        val doneTask = ScheduledTask(
            id = "done-snoozed",
            kind = "track",
            title = "Already done",
            notifyAt = "09:30",
            status = "done"
        )
        val lockedTask = ScheduledTask(
            id = "locked-snoozed",
            kind = "track",
            title = "Locked",
            notifyAt = "09:30",
            locked = true,
            status = "pending"
        )
        val pastSnoozeTask = ScheduledTask(
            id = "stale-snooze",
            kind = "track",
            title = "Stale snooze",
            notifyAt = "12:00",
            status = "pending"
        )
        val normalTask = ScheduledTask(
            id = "normal",
            kind = "track",
            title = "Normal",
            notifyAt = "10:15",
            status = "pending"
        )

        val schedule = ScheduleResponse(
            date = scheduleDate,
            tasks = listOf(pastPendingTask, doneTask, lockedTask, pastSnoozeTask, normalTask)
        )

        val snoozes = mapOf(
            "snooze-me" to pktMillis(10, 20),
            "done-snoozed" to pktMillis(10, 25),
            "locked-snoozed" to pktMillis(10, 30),
            "stale-snooze" to pktMillis(9, 55)
        )

        val result = ReminderPlanner.plan(schedule, nowMillis = now, snoozeOverrides = snoozes)

        assertEquals(2, result.size)
        assertEquals("normal", result[0].taskId)
        assertFalse(result[0].isSnoozed)
        assertEquals("snooze-me", result[1].taskId)
        assertEquals(pktMillis(10, 20), result[1].triggerTimeMillis)
        assertTrue(result[1].isSnoozed)
    }

    @Test
    fun `trigger times are independent of JVM default timezone`() {
        val now = pktMillis(4, 0)
        val schedule = ScheduleResponse(
            date = scheduleDate,
            tasks = listOf(
                ScheduledTask(id = "p1", type = "prayer", title = "Fajr", notifyAt = "05:30", status = "pending"),
                ScheduledTask(id = "t1", kind = "track", title = "Work", notifyAt = "09:15", status = "pending"),
                ScheduledTask(id = "c1", kind = "commitment", title = "Call", startTime = "14:00", locked = true, status = "pending")
            )
        )

        val resultsByZone = listOf("America/New_York", "Asia/Tokyo", "Asia/Karachi").map { zoneId ->
            TimeZone.setDefault(TimeZone.getTimeZone(zoneId))
            ReminderPlanner.plan(schedule, nowMillis = now)
        }

        assertEquals(resultsByZone[2], resultsByZone[0])
        assertEquals(resultsByZone[2], resultsByZone[1])
    }
}
