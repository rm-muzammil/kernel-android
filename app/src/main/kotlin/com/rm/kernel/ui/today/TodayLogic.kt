package com.rm.kernel.ui.today

// Pure logic for the Today screen. Deliberately free of Android, Compose and
// serialization types so it can be checked on a plain JVM.

/** "HH:MM" (PKT wall-clock text from the server) to minutes since midnight, or null if it is not a valid time of day. */
fun parseHm(text: String?): Int? {
    if (text == null) return null
    val parts = text.trim().split(":")
    if (parts.size != 2) return null
    if (parts[1].length != 2) return null
    val hours = parts[0].toIntOrNull() ?: return null
    val minutes = parts[1].toIntOrNull() ?: return null
    if (hours !in 0..23 || minutes !in 0..59) return null
    return hours * 60 + minutes
}

enum class TaskAction { Done, Skip, Undo }

/**
 * Which buttons an item shows.
 *
 * - Locked items and kind=commitment items are informational: no buttons
 *   (the server answers 409 if you try).
 * - Prayers get Done and Undo only, never Skip.
 * - Every other item gets Done, Skip and Undo.
 * - Undo moves a done or skipped item back to pending, so it only appears
 *   for those two statuses.
 * - Nothing is offered while showing the offline cache (read-only), and an
 *   unknown status offers nothing rather than guessing.
 */
fun availableActions(
    kind: String,
    type: String,
    locked: Boolean,
    status: String,
    readOnly: Boolean
): List<TaskAction> {
    if (readOnly || locked || kind == "commitment") return emptyList()
    val isPrayer = kind == "prayer" || type == "prayer"
    return when (status) {
        "done", "skipped" -> listOf(TaskAction.Undo)
        "pending", "missed", "rescheduled" ->
            if (isPrayer) listOf(TaskAction.Done) else listOf(TaskAction.Done, TaskAction.Skip)
        else -> emptyList()
    }
}

/** Stable sort by start time (invalid or missing times last), then priority (1 = highest), then original order. */
fun <T> sortedForDisplay(items: List<T>, timeOf: (T) -> String?, priorityOf: (T) -> Int): List<T> =
    items.withIndex()
        .sortedWith(
            compareBy<IndexedValue<T>>(
                { parseHm(timeOf(it.value)) ?: Int.MAX_VALUE },
                { priorityOf(it.value) },
                { it.index }
            )
        )
        .map { it.value }

/** Groups neighbouring items that share a label, keeping order. A blank label becomes "Other". */
fun <T> groupConsecutive(items: List<T>, labelOf: (T) -> String): List<Pair<String, List<T>>> {
    val groups = mutableListOf<Pair<String, MutableList<T>>>()
    for (item in items) {
        val label = labelOf(item).ifBlank { "Other" }
        val last = groups.lastOrNull()
        if (last != null && last.first == label) {
            last.second.add(item)
        } else {
            groups.add(label to mutableListOf(item))
        }
    }
    return groups
}

data class PrayerState<T>(
    /** The prayer whose window contains "now", if any. */
    val current: T?,
    /** The end of the current window in minutes since midnight. */
    val currentUntilMin: Int?,
    /** The first prayer that starts after "now", if any. */
    val next: T?,
    val nextStartMin: Int?
)

private data class PrayerSlot<T>(val item: T, val start: Int, val until: Int?)

/**
 * Works out the current and next prayer from the schedule's own prayer items.
 *
 * A prayer's window runs from its start time to its on-time-until time. If
 * that is missing it runs until the next prayer starts, or the end of the
 * day for the last one. When several windows contain "now" the one that
 * started latest wins.
 */
fun <T> prayerState(
    items: List<T>,
    isPrayer: (T) -> Boolean,
    startOf: (T) -> String?,
    untilOf: (T) -> String?,
    nowMin: Int
): PrayerState<T> {
    val slots = items.filter(isPrayer)
        .mapNotNull { item ->
            val start = parseHm(startOf(item)) ?: return@mapNotNull null
            PrayerSlot(item, start, parseHm(untilOf(item)))
        }
        .sortedBy { it.start }

    val windows = slots.mapIndexed { index, slot ->
        val end = slot.until ?: slots.getOrNull(index + 1)?.start ?: (24 * 60 - 1)
        slot to end
    }

    val current = windows.lastOrNull { (slot, end) -> nowMin >= slot.start && nowMin <= end }
    val next = slots.firstOrNull { it.start > nowMin }

    return PrayerState(
        current = current?.first?.item,
        currentUntilMin = current?.second,
        next = next?.item,
        nextStartMin = next?.start
    )
}

/** Minutes since midnight to "HH:MM". Built by hand so device locale digits (for example Arabic-Indic) never appear. */
fun formatHm(minutes: Int): String {
    val clamped = minutes.coerceIn(0, 24 * 60 - 1)
    val hours = (clamped / 60).toString().padStart(2, '0')
    val mins = (clamped % 60).toString().padStart(2, '0')
    return "$hours:$mins"
}
