package com.rm.kernel.widget

import com.rm.kernel.data.dashboard.PrayerStreak
import com.rm.kernel.data.schedule.ScheduleResponse
import com.rm.kernel.data.schedule.ScheduledTask
import com.rm.kernel.ui.today.parseHm
import com.rm.kernel.util.PktClock

data class DashboardWidgetMetrics(
    val prayersDone: Int,
    val doneCount: Int,
    val totalCount: Int,
    val completionPercent: Int,
    val faithScore: Int?,
    val prayerStreak: PrayerStreak?
)

/** Selects an active pending task, or the next pending task by PKT start time. */
fun selectHeroTask(
    schedule: ScheduleResponse?,
    nowMinutes: Int = PktClock.nowMinutes()
): ScheduledTask? {
    val pending = schedule?.allDistinctTasks()?.filter { it.status == "pending" }.orEmpty()
    val active = pending.filter { task ->
        val start = parseHm(task.startTime)
        val end = parseHm(task.endTime)
        start != null && end != null && nowMinutes >= start && nowMinutes < end
    }
    if (active.isNotEmpty()) {
        return active.withIndex()
            .minWithOrNull(compareBy<IndexedValue<ScheduledTask>>(
                { parseHm(it.value.startTime) ?: Int.MAX_VALUE },
                { it.index }
            ))
            ?.value
    }

    return pending.withIndex()
        .mapNotNull { (index, task) ->
            val start = parseHm(task.startTime) ?: return@mapNotNull null
            if (start > nowMinutes) index to task else null
        }
        .minWithOrNull(compareBy<Pair<Int, ScheduledTask>>({ parseHm(it.second.startTime) }, { it.first }))
        ?.second
}

fun deriveDashboardWidgetMetrics(
    schedule: ScheduleResponse?,
    faithScore: Int?,
    prayerStreak: PrayerStreak?
): DashboardWidgetMetrics {
    val tasks = schedule?.allDistinctTasks().orEmpty()
    val commitmentIds = schedule?.commitments
        ?.mapNotNull { it.id.takeIf(String::isNotBlank) }
        ?.toSet()
        .orEmpty()
    val eligible = tasks.filterNot { task ->
        task.locked || task.kind == "commitment" || task.id in commitmentIds
    }
    val doneCount = eligible.count { it.status == "done" }
    val totalCount = eligible.size

    return DashboardWidgetMetrics(
        prayersDone = tasks.count {
            (it.kind == "prayer" || it.type == "prayer") && it.status == "done"
        }.coerceAtMost(5),
        doneCount = doneCount,
        totalCount = totalCount,
        completionPercent = if (totalCount == 0) 0 else doneCount * 100 / totalCount,
        faithScore = faithScore?.coerceIn(0, 100),
        prayerStreak = prayerStreak
    )
}
