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

enum class TaskAction { Done, Skip, Undo, Open }

/**
 * Which buttons an item shows.
 *
 * - Locked items and kind=commitment items are informational: no buttons
 *   (the server answers 409 if you try).
 * - Prayers get Done and Undo only, never Skip.
 * - Every other item gets Done, Skip and Undo.
 * - An item with a web link ([hasHref], the adhkar) gets Open in place of
 *   Done: it is finished on the website, where the server marks it done, so
 *   the app must never send a done request for it. Skip stays.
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
    readOnly: Boolean,
    hasHref: Boolean = false,
    isCommitment: Boolean = false
): List<TaskAction> {
    if (readOnly || locked || kind == "commitment" || isCommitment) return emptyList()
    val isPrayer = kind == "prayer" || type == "prayer"
    return when (status) {
        "done", "skipped" -> listOf(TaskAction.Undo)
        "pending", "missed", "rescheduled" -> {
            val actions = if (isPrayer) listOf(TaskAction.Done) else listOf(TaskAction.Done, TaskAction.Skip)
            if (hasHref) actions.map { if (it == TaskAction.Done) TaskAction.Open else it } else actions
        }
        else -> emptyList()
    }
}

data class TaskGroup<T>(
    val label: String,
    val tasks: List<T>,
    val isCommitment: Boolean = false
)

/**
 * Uses the server-provided partition lists in web-page order whenever at least
 * one partition list is present and non-empty; otherwise falls back to sorting
 * and grouping [tasks] by time label.
 */
fun <T> buildScheduleGroups(
    tasks: List<T>,
    visible: List<T>,
    upcoming: List<T>,
    missed: List<T>,
    done: List<T>,
    skipped: List<T>,
    commitments: List<T>,
    notes: List<T>,
    timeOf: (T) -> String?,
    priorityOf: (T) -> Int,
    timeLabelOf: (T) -> String
): Pair<List<TaskGroup<T>>, Boolean> {
    val hasServerGroups = visible.isNotEmpty() ||
        upcoming.isNotEmpty() ||
        missed.isNotEmpty() ||
        done.isNotEmpty() ||
        skipped.isNotEmpty() ||
        commitments.isNotEmpty() ||
        notes.isNotEmpty()

    if (hasServerGroups) {
        val serverGroups = listOf(
            TaskGroup("Visible", visible),
            TaskGroup("Upcoming", upcoming),
            TaskGroup("Missed", missed),
            TaskGroup("Done", done),
            TaskGroup("Skipped", skipped),
            TaskGroup("Commitments", commitments, isCommitment = true),
            TaskGroup("Notes", notes)
        ).filter { it.tasks.isNotEmpty() }
        return serverGroups to true
    }

    val sorted = sortedForDisplay(tasks, timeOf, priorityOf)
    val derived = groupConsecutive(sorted, timeLabelOf).map { (label, groupTasks) ->
        TaskGroup(label = label, tasks = groupTasks, isCommitment = false)
    }
    return derived to false
}

/**
 * The full address for an item's relative web path: the backend base URL
 * plus [href]. Returns null unless the result is an https address on the
 * same host as the base URL, so a malformed or hostile value can never send
 * the user to another site. Only a path that starts with a single "/" is accepted.
 */
fun buildOpenUrl(baseUrl: String, href: String?): String? {
    val path = href?.trim().orEmpty()
    if (path.isEmpty() || !path.startsWith("/") || path.startsWith("//")) return null
    return try {
        val base = java.net.URI(baseUrl.trim().trimEnd('/'))
        val full = java.net.URI(baseUrl.trim().trimEnd('/') + path)
        val sameHost = base.host != null && full.host != null && full.host.equals(base.host, ignoreCase = true)
        if (full.scheme == "https" && sameHost && full.userInfo == null) full.toString() else null
    } catch (e: java.net.URISyntaxException) {
        null
    }
}

/**
 * Makes the planner's machine-readable drop reason readable. "no-window"
 * means it found no free time slot for the item. Any other text is left
 * exactly as the server sent it.
 */
fun friendlyReason(text: String?): String? {
    if (text == null) return null
    val token = "no-window"
    if (text.trim().equals(token, ignoreCase = true)) return "No free time window today"
    return text.replace(token, "no free time window today", ignoreCase = true)
}

/**
 * True if an item that was not done before is done now: something finished
 * elsewhere (for example on the website), so scores may have changed. Items
 * that are new, for example after a replan, do not count, and neither does
 * the first load ([before] is null).
 */
fun <T> hasNewlyDone(before: List<T>?, after: List<T>, idOf: (T) -> String, statusOf: (T) -> String): Boolean {
    if (before == null) return false
    val previous = before.associate { idOf(it) to statusOf(it) }
    return after.any { item ->
        val old = previous[idOf(item)]
        statusOf(item) == "done" && old != null && old != "done"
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

/**
 * The prayer a window written "Asr [arrow] Maghrib" starts at ("Asr"), taken from the
 * server's `currentPrayerWindow`. Windows with no prayer at the start
 * ("Before Fajr", "After Isha") and a missing window give null, because
 * there is no prayer item to highlight then.
 */
fun windowStartName(window: String?): String? {
    val text = window?.trim().orEmpty()
    if (text.isEmpty()) return null
    val parts = text.split("\u2192", "->").map { it.trim() }
    if (parts.size < 2) return null
    return parts[0].ifBlank { null }
}

/** Whether a schedule item is the prayer called [name]: its time label matches, or one word of its title does. */
fun isPrayerNamed(name: String?, timeLabel: String, title: String): Boolean {
    if (name.isNullOrBlank()) return false
    if (timeLabel.trim().equals(name.trim(), ignoreCase = true)) return true
    return title.split(" ", "-", "\u00B7").any { it.trim().equals(name.trim(), ignoreCase = true) }
}

data class NextPrayer(val name: String, val minutes: Int)

/**
 * The first entry of the server's `prayerTimes` map (masjid-adjusted
 * "HH:MM", possibly partial) that starts after [nowMin]. Entries whose value
 * is not a valid time are skipped. The key is shown as the name with its
 * first letter capitalised.
 */
fun nextPrayer(times: Map<String, String>, nowMin: Int): NextPrayer? =
    times.mapNotNull { (key, value) ->
        val minutes = parseHm(value) ?: return@mapNotNull null
        if (key.isBlank()) null else NextPrayer(key.trim().replaceFirstChar { it.uppercase() }, minutes)
    }
        .sortedBy { it.minutes }
        .firstOrNull { it.minutes > nowMin }

/**
 * True if any prayer time falls after [fromMin] and at or before [toMin]:
 * the server's "current window" has changed since the schedule was fetched
 * and it is worth fetching again. A clock that went backwards (midnight)
 * never counts.
 */
fun crossedPrayerTime(times: Collection<String>, fromMin: Int, toMin: Int): Boolean {
    if (toMin <= fromMin) return false
    return times.any { value ->
        val minutes = parseHm(value)
        minutes != null && minutes > fromMin && minutes <= toMin
    }
}

/** Minutes since midnight to "HH:MM". Built by hand so device locale digits (for example Arabic-Indic) never appear. */
fun formatHm(minutes: Int): String {
    val clamped = minutes.coerceIn(0, 24 * 60 - 1)
    val hours = (clamped / 60).toString().padStart(2, '0')
    val mins = (clamped % 60).toString().padStart(2, '0')
    return "$hours:$mins"
}
