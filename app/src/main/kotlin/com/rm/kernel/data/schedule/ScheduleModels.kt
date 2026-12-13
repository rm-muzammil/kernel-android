package com.rm.kernel.data.schedule

import com.rm.kernel.data.ApiJson
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/**
 * One schedule item. Only fields the app uses are modelled. Everything has a
 * safe default, and unknown fields in the response (onTimeUntil's siblings
 * such as onTimeCounted and faithSyncPrevious, or anything added later) are
 * ignored. This model is only ever sent to the screen and the local cache;
 * nothing from a task is ever sent back to the server except a new status.
 */
@Serializable
data class ScheduledTask(
    val id: String = "",
    /** prayer | commitment | roadmap | track | flexible (others tolerated) */
    val kind: String = "",
    /** prayer | sunnah | task | review | deep-work (others tolerated) */
    val type: String = "",
    val title: String = "",
    val description: String = "",
    /** "HH:MM" in PKT */
    val time: String = "",
    val startTime: String? = null,
    val endTime: String? = null,
    /** Latest time a prayer still counts as on time, "HH:MM" PKT. */
    val onTimeUntil: String? = null,
    val timeLabel: String = "",
    val province: String = "",
    /** 1 = highest */
    val priority: Int = 99,
    /** pending | done | skipped | missed | rescheduled (others tolerated) */
    val status: String = "pending",
    val originalTime: String? = null,
    val plannedMinutes: Int? = null,
    val locked: Boolean = false,
    val source: String = "",
    val notifyAt: String? = null,
    val visibleAfter: String? = null,
    val hideAfter: String? = null,
    val trackId: String? = null,
    val roadmapTaskId: String? = null,
    /**
     * Optional relative web path, for example "/faith/dhikr/morning" (the
     * adhkar). Such an item is finished on the website, where the server
     * marks it done, so the app offers Open instead of Done.
     */
    val href: String? = null,
    val extra: JsonElement? = null
)

/**
 * Today's schedule. `prayerTimes` is the server's masjid-adjusted map of
 * prayer name to "HH:MM" (possibly partial) and `currentPrayerWindow` its
 * description of where "now" falls ("Before Fajr", "Asr to Maghrib",
 * "After Isha", or none). The server also sends the same items pre-grouped
 * (visible, missed, upcoming, done, skipped, commitments, notes).
 */
@Serializable
data class ScheduleResponse(
    val date: String = "",
    val exists: Boolean = false,
    val status: String = "",
    val generationError: String? = null,
    val generatedAt: String? = null,
    val tasks: List<ScheduledTask> = emptyList(),
    val prayerTimes: Map<String, String> = emptyMap(),
    val currentPrayerWindow: String? = null,
    /** Server-provided groups for rendering. Empty when not provided. */
    val visible: List<ScheduledTask> = emptyList(),
    val upcoming: List<ScheduledTask> = emptyList(),
    val missed: List<ScheduledTask> = emptyList(),
    val done: List<ScheduledTask> = emptyList(),
    val skipped: List<ScheduledTask> = emptyList(),
    val commitments: List<ScheduledTask> = emptyList(),
    val notes: List<ScheduledTask> = emptyList()
) {
    fun updateTask(id: String, change: (ScheduledTask) -> ScheduledTask): ScheduleResponse =
        copy(
            tasks = tasks.map { if (it.id == id) change(it) else it },
            visible = visible.map { if (it.id == id) change(it) else it },
            upcoming = upcoming.map { if (it.id == id) change(it) else it },
            missed = missed.map { if (it.id == id) change(it) else it },
            done = done.map { if (it.id == id) change(it) else it },
            skipped = skipped.map { if (it.id == id) change(it) else it },
            commitments = commitments.map { if (it.id == id) change(it) else it },
            notes = notes.map { if (it.id == id) change(it) else it }
        )

    fun findTask(id: String): ScheduledTask? =
        allDistinctTasks().firstOrNull { it.id == id }

    fun isCommitmentTask(id: String): Boolean =
        id.isNotBlank() && commitments.any { it.id == id }

    fun allDistinctTasks(): List<ScheduledTask> =
        (tasks + visible + upcoming + missed + done + skipped + commitments + notes).distinctBy { it.id }
}

/**
 * Decodes a schedule one task at a time, so a single malformed item is
 * dropped instead of discarding the whole day, and reads the other fields
 * individually. Returns null only if the
 * body is not a JSON object at all.
 */
fun parseSchedule(raw: String): ScheduleResponse? {
    val root = try {
        ApiJson.parseToJsonElement(raw) as? JsonObject
    } catch (e: Exception) {
        null
    } ?: return null

    val tasks = (root["tasks"] as? JsonArray).orEmpty().mapNotNull { element ->
        try {
            ApiJson.decodeFromJsonElement(ScheduledTask.serializer(), element)
        } catch (e: Exception) {
            null
        }
    }

    // Parse server-provided groups (optional, for rendering)
    val visible = parseTaskList(root, "visible")
    val upcoming = parseTaskList(root, "upcoming")
    val missed = parseTaskList(root, "missed")
    val done = parseTaskList(root, "done")
    val skipped = parseTaskList(root, "skipped")
    val commitments = parseTaskList(root, "commitments")
    val notes = parseTaskList(root, "notes")

    val prayerTimes = (root["prayerTimes"] as? JsonObject)
        ?.mapNotNull { (name, value) ->
            val time = (value as? JsonPrimitive)?.contentOrNull?.trim()
            if (time.isNullOrEmpty()) null else name to time
        }
        ?.toMap()
        .orEmpty()
    val window = (root["currentPrayerWindow"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

    // Every top-level field is read by hand, so one with an unexpected type
    // only loses itself, never the rest of the day.
    return ScheduleResponse(
        date = (root["date"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty(),
        exists = (root["exists"] as? JsonPrimitive)?.booleanOrNull ?: false,
        status = (root["status"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty(),
        generationError = (root["generationError"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() },
        generatedAt = (root["generatedAt"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() },
        tasks = tasks,
        prayerTimes = prayerTimes,
        currentPrayerWindow = window,
        visible = visible,
        upcoming = upcoming,
        missed = missed,
        done = done,
        skipped = skipped,
        commitments = commitments,
        notes = notes
    )
}

/** Parses a list of tasks from a JSON array field, dropping malformed items. */
private fun parseTaskList(root: JsonObject, field: String): List<ScheduledTask> {
    return (root[field] as? JsonArray).orEmpty().mapNotNull { element ->
        try {
            ApiJson.decodeFromJsonElement(ScheduledTask.serializer(), element)
        } catch (e: Exception) {
            null
        }
    }
}

/** The updated task from a PATCH response (`{"task": {...}}`), or null if the body has none. */
fun parseTaskFromPatch(raw: String): ScheduledTask? {
    val root = try {
        ApiJson.parseToJsonElement(raw) as? JsonObject
    } catch (e: Exception) {
        null
    } ?: return null
    val element = root["task"] as? JsonObject ?: return null
    return try {
        ApiJson.decodeFromJsonElement(ScheduledTask.serializer(), element)
    } catch (e: Exception) {
        null
    }
}

/** `faithSync` from a PATCH reply: "ok", "failed" or "n/a". Null if absent. */
fun parseFaithSync(raw: String): String? {
    val root = try {
        ApiJson.parseToJsonElement(raw) as? JsonObject
    } catch (e: Exception) {
        null
    } ?: return null
    return (root["faithSync"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
}

/** Reads `{"confirmationRequired": true, "prompt": "..."}` from a generate response body, if that is what it is. */
fun parseConfirmationPrompt(raw: String): String? {
    val root = try {
        ApiJson.parseToJsonElement(raw) as? JsonObject
    } catch (e: Exception) {
        null
    } ?: return null
    val required = (root["confirmationRequired"] as? JsonPrimitive)?.booleanOrNull ?: return null
    if (!required) return null
    return (root["prompt"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        ?: "This will replace the current schedule. Continue?"
}

/** `taskCount` from a successful generate response, if present. */
fun parseTaskCount(raw: String): Int? {
    val root = try {
        ApiJson.parseToJsonElement(raw) as? JsonObject
    } catch (e: Exception) {
        null
    } ?: return null
    return (root["taskCount"] as? JsonPrimitive)?.intOrNull
}
