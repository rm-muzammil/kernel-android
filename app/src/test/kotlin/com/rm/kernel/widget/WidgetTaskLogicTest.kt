package com.rm.kernel.widget

import com.rm.kernel.data.schedule.ScheduleResponse
import com.rm.kernel.data.schedule.ScheduledTask
import com.rm.kernel.data.dashboard.Guidance
import com.rm.kernel.data.dashboard.GuidanceHadith
import com.rm.kernel.data.dashboard.GuidanceVerse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    @Test
    fun `missed list includes missed and overdue pending tasks in PKT time order`() {
        val schedule = ScheduleResponse(
            tasks = listOf(
                task("future", start = "14:00", end = "15:00"),
                task("done", start = "08:00", end = "09:00", status = "done"),
                task("overdue", start = "09:00", end = "10:00"),
                task("skipped", start = "07:00", end = "08:00", status = "skipped"),
                task("explicit", start = "08:00", end = "08:30", status = "missed"),
                task("explicit-bad-time", start = "bad", end = null, status = "missed"),
                task("missing-end", start = "06:00", end = null),
                task("malformed-end", start = "06:30", end = "25:00")
            )
        )

        assertEquals(
            listOf("explicit", "overdue", "explicit-bad-time"),
            selectMissedTasks(schedule, nowMinutes = 11 * 60).map { it.id }
        )
    }

    @Test
    fun `next list contains only future pending tasks sorted by PKT start`() {
        val schedule = ScheduleResponse(
            tasks = listOf(
                task("later", start = "15:00", end = "16:00"),
                task("active", start = "10:00", end = "12:00"),
                task("first", start = "13:00", end = "13:30"),
                task("overdue", start = "08:00", end = "09:00"),
                task("done", start = "14:00", end = "15:00", status = "done"),
                task("missed", start = "14:30", end = "15:00", status = "missed"),
                task("missing-start", start = null, end = "18:00"),
                task("bad-start", start = "noon", end = "18:00")
            )
        )

        assertEquals(
            listOf("first", "later"),
            selectNextTasks(schedule, nowMinutes = 11 * 60).map { it.id }
        )
    }

    @Test
    fun `linked adhkar selection prefers active pending then earliest pending then any href`() {
        val active = task("active-adhkar", start = "10:00", end = "12:00", href = "/adhkar/active")
        val schedule = ScheduleResponse(
            tasks = listOf(
                task("earlier", start = "08:00", end = "09:00", href = "/adhkar/earlier"),
                active,
                task("done", status = "done", href = "/adhkar/done")
            )
        )
        assertEquals(active, selectPrimaryAdhkarTask(schedule, nowMinutes = 11 * 60))

        val fallbackSchedule = ScheduleResponse(
            tasks = listOf(
                task("later", start = "15:00", end = "16:00", href = "/adhkar/later"),
                task("first", start = "13:00", end = "14:00", href = "/adhkar/first"),
                task("ordinary")
            )
        )
        assertEquals(
            "first",
            selectPrimaryAdhkarTask(fallbackSchedule, nowMinutes = 11 * 60)?.id
        )

        val anyHrefSchedule = ScheduleResponse(
            tasks = listOf(task("finished", status = "done", href = "/adhkar/finished"))
        )
        assertEquals(
            "finished",
            selectPrimaryAdhkarTask(anyHrefSchedule, nowMinutes = 11 * 60)?.id
        )
        assertNull(selectPrimaryAdhkarTask(ScheduleResponse(tasks = listOf(task("none"))), 11 * 60))
    }

    @Test
    fun `malformed and missing times are safe and excluded from time-derived lists`() {
        val schedule = ScheduleResponse(
            tasks = listOf(
                task("bad-start", start = "99:90", end = "08:00"),
                task("missing-start", start = null, end = "08:00"),
                task("bad-end", start = "08:00", end = "bad"),
                task("missing-end", start = "08:00", end = null)
            )
        )

        assertEquals(
            listOf("bad-start", "missing-start"),
            selectMissedTasks(schedule, nowMinutes = 12 * 60).map { it.id }
        )
        assertEquals(
            listOf("bad-end", "missing-end"),
            selectNextTasks(schedule, nowMinutes = 7 * 60).map { it.id }
        )
    }

    @Test
    fun `faith guidance formatting trims fields and omits blanks`() {
        val display = formatFaithGuidance(
            Guidance(
                greeting = "  Assalamu alaikum  ",
                focusToday = "  ",
                weaknessAlert = null,
                verse = GuidanceVerse(" Arabic ", " Translation ", " Reference "),
                hadith = GuidanceHadith(" Hadith ", " "),
                specialDay = " Eid ",
                actionItems = emptyList(),
                generatedAt = null
            )
        )

        assertEquals("Assalamu alaikum", display.greeting)
        assertNull(display.focusToday)
        assertEquals("Arabic", display.verseArabic)
        assertEquals("Translation", display.verseTranslation)
        assertEquals("Reference", display.verseReference)
        assertEquals("Hadith", display.hadithText)
        assertNull(display.hadithSource)
        assertEquals("Eid", display.specialDay)
        assertTrue(display.hasContent)
        assertFalse(formatFaithGuidance(null).hasContent)
    }

    private fun task(
        id: String,
        start: String? = null,
        end: String? = null,
        href: String? = null,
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
        href = href,
        locked = locked
    )
}
