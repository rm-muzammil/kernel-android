package com.rm.kernel.widget

import com.rm.kernel.data.dashboard.Guidance
import com.rm.kernel.data.dashboard.PrayerStreak
import com.rm.kernel.data.schedule.ScheduleResponse
import com.rm.kernel.data.schedule.ScheduledTask
import com.rm.kernel.ui.today.formatHm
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

data class FaithGuidanceDisplay(
    val greeting: String?,
    val focusToday: String?,
    val weaknessAlert: String?,
    val verseArabic: String?,
    val verseTranslation: String?,
    val verseReference: String?,
    val hadithText: String?,
    val hadithSource: String?,
    val specialDay: String?
) {
    val hasContent: Boolean
        get() = listOf(
            greeting,
            focusToday,
            weaknessAlert,
            verseArabic,
            verseTranslation,
            verseReference,
            hadithText,
            hadithSource,
            specialDay
        ).any { it != null }
}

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

/** Explicitly missed tasks and pending tasks whose PKT end time has passed. */
fun selectMissedTasks(
    schedule: ScheduleResponse?,
    nowMinutes: Int = PktClock.nowMinutes()
): List<ScheduledTask> {
    val missed = schedule?.allDistinctTasks().orEmpty().filter { task ->
        task.status == "missed" ||
            (task.status == "pending" && (parseHm(task.endTime)?.let { it < nowMinutes } == true))
    }
    return missed.withIndex()
        .sortedWith(
            compareBy<IndexedValue<ScheduledTask>>(
                { parseHm(it.value.startTime) ?: Int.MAX_VALUE },
                { parseHm(it.value.endTime) ?: Int.MAX_VALUE },
                { it.index }
            )
        )
        .map { it.value }
}

/** Pending tasks whose PKT start time is in the future, in chronological order. */
fun selectNextTasks(
    schedule: ScheduleResponse?,
    nowMinutes: Int = PktClock.nowMinutes()
): List<ScheduledTask> =
    schedule?.allDistinctTasks()
        .orEmpty()
        .withIndex()
        .filter { (_, task) ->
            task.status == "pending" && (parseHm(task.startTime)?.let { it > nowMinutes } == true)
        }
        .sortedWith(
            compareBy<IndexedValue<ScheduledTask>>(
                { parseHm(it.value.startTime) ?: Int.MAX_VALUE },
                { parseHm(it.value.endTime) ?: Int.MAX_VALUE },
                { it.index }
            )
        )
        .map { it.value }

/** Chooses an active linked adhkar task, then the earliest pending one, then any linked task. */
fun selectPrimaryAdhkarTask(
    schedule: ScheduleResponse?,
    nowMinutes: Int = PktClock.nowMinutes()
): ScheduledTask? {
    val linked = schedule?.tasks
        ?.filter { !it.href.isNullOrBlank() }
        .orEmpty()
    val pending = linked.filter { it.status == "pending" }
    val active = pending.filter { task ->
        val start = parseHm(task.startTime)
        val end = parseHm(task.endTime)
        start != null && end != null && nowMinutes >= start && nowMinutes < end
    }
    if (active.isNotEmpty()) {
        return active.withIndex()
            .minWithOrNull(
                compareBy<IndexedValue<ScheduledTask>>(
                    { parseHm(it.value.startTime) ?: Int.MAX_VALUE },
                    { parseHm(it.value.endTime) ?: Int.MAX_VALUE },
                    { it.index }
                )
            )
            ?.value
    }

    return pending.withIndex()
        .minWithOrNull(
            compareBy<IndexedValue<ScheduledTask>>(
                { parseHm(it.value.startTime) ?: Int.MAX_VALUE },
                { parseHm(it.value.endTime) ?: Int.MAX_VALUE },
                { it.index }
            )
        )
        ?.value
        ?: linked.firstOrNull()
}

/** Trims cached guidance fields and turns blank strings into absent sections. */
fun formatFaithGuidance(guidance: Guidance?): FaithGuidanceDisplay {
    fun clean(value: String?): String? = value?.trim()?.takeIf(String::isNotEmpty)

    return FaithGuidanceDisplay(
        greeting = clean(guidance?.greeting),
        focusToday = clean(guidance?.focusToday),
        weaknessAlert = clean(guidance?.weaknessAlert),
        verseArabic = clean(guidance?.verse?.arabic),
        verseTranslation = clean(guidance?.verse?.translation),
        verseReference = clean(guidance?.verse?.reference),
        hadithText = clean(guidance?.hadith?.text),
        hadithSource = clean(guidance?.hadith?.source),
        specialDay = clean(guidance?.specialDay)
    )
}

fun formatTaskTimeSlot(task: ScheduledTask): String {
    val start = task.startTime?.takeIf(String::isNotBlank)
    val end = task.endTime?.takeIf(String::isNotBlank)
    val startMinutes = parseHm(start)
    val endMinutes = parseHm(end)
    return if (startMinutes != null && endMinutes != null) {
        "${formatHm(startMinutes)}\u2013${formatHm(endMinutes)}"
    } else {
        task.timeLabel.ifBlank { task.time.ifBlank { "Time not set" } }
    }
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
