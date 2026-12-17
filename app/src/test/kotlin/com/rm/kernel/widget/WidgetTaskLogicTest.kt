package com.rm.kernel.widget

import com.rm.kernel.data.schedule.ScheduleResponse
import com.rm.kernel.data.schedule.ScheduledTask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetTaskLogicTest {

    @Test
    fun `hero selects pending task active at the current PKT minute`() {
        val active = task("active", start = "09:00", end = "10:00")
        val schedule = ScheduleResponse(
            tasks = listOf(
                task("next", start = "10:30", end = "11:00"),
                active,
                task("finished", start = "08:00", end = "08:30", status = "done")
            )
        )

        assertEquals(active, selectHeroTask(schedule, nowMinutes = 9 * 60 + 59))
    }

    @Test
    fun `hero falls back to earliest future pending task`() {
        val firstUpcoming = task("first", start = "10:30", end = "11:00")
        val schedule = ScheduleResponse(
            tasks = listOf(
                task("later", start = "12:00", end = "12:30"),
                task("past", start = "08:00", end = "08:30"),
                firstUpcoming
            )
        )

        assertEquals(firstUpcoming, selectHeroTask(schedule, nowMinutes = 9 * 60))
    }

    @Test
    fun `hero is empty when there are no pending tasks remaining`() {
        val schedule = ScheduleResponse(
            tasks = listOf(
                task("done", start = "08:00", end = "08:30", status = "done"),
                task("past", start = "08:30", end = "09:00")
            )
        )

        assertNull(selectHeroTask(schedule, nowMinutes = 9 * 60))
        assertNull(selectHeroTask(null, nowMinutes = 9 * 60))
    }

    @Test
    fun `prayer count includes prayer kind or type and only done status capped at five`() {
        val tasks = (1..6).map { index ->
            task(
                id = "prayer$index",
                kind = if (index % 2 == 0) "other" else "prayer",
                type = if (index % 2 == 0) "prayer" else "task",
                status = if (index <= 5) "done" else "pending"
            )
        }

        assertEquals(
            5,
            deriveDashboardWidgetMetrics(ScheduleResponse(tasks = tasks), null, null).prayersDone
        )
    }

    @Test
    fun `completion excludes commitment and locked tasks and guards empty totals`() {
        val schedule = ScheduleResponse(
            tasks = listOf(
                task("done1", status = "done"),
                task("done2", status = "done"),
                task("pending1"),
                task("pending2"),
                task("commitment", status = "done", kind = "commitment"),
                task("locked", status = "done", locked = true),
                task("listed-commitment", status = "done")
            ),
            commitments = listOf(task("listed-commitment", status = "done"))
        )
        val metrics = deriveDashboardWidgetMetrics(schedule, faithScore = 109, prayerStreak = null)

        assertEquals(2, metrics.doneCount)
        assertEquals(4, metrics.totalCount)
        assertEquals(50, metrics.completionPercent)
        assertEquals(100, metrics.faithScore)

        val empty = deriveDashboardWidgetMetrics(ScheduleResponse(), null, null)
        assertEquals(0, empty.totalCount)
        assertEquals(0, empty.completionPercent)
    }

    private fun task(
        id: String,
        start: String? = null,
        end: String? = null,
        status: String = "pending",
        kind: String = "task",
        type: String = "",
        locked: Boolean = false
    ) = ScheduledTask(
        id = id,
        kind = kind,
        type = type,
        status = status,
        startTime = start,
        endTime = end,
        locked = locked
    )
}
