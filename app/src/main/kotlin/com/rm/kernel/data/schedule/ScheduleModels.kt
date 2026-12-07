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
    val extra: JsonElement? = null
)

/**
 * Today's schedule. `prayerTimes` and `currentPrayerWindow` are kept as raw
 * JSON because their exact shape has not been confirmed yet; nothing reads
 * them. The Today screen works out the prayer window from the prayer items
 * instead.
 */
@Serializable
data class ScheduleResponse(
    val date: String = "",
    val exists: Boolean = false,
    val status: String = "",
    val generationError: String? = null,
    val generatedAt: String? = null,
    val tasks: List<ScheduledTask> = emptyList(),
    val prayerTimes: JsonElement? = null,
    val currentPrayerWindow: JsonElement? = null
) {
    fun updateTask(id: String, change: (ScheduledTask) -> ScheduledTask): ScheduleResponse =
        copy(tasks = tasks.map { if (it.id == id) change(it) else it })
}

/**
 * Decodes a schedule one task at a time, so a single malformed item is
 * dropped instead of discarding the whole day. Returns null only if the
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

    val withoutTasks = JsonObject(root - "tasks")
    val meta = try {
        ApiJson.decodeFromJsonElement(ScheduleResponse.serializer(), withoutTasks)
    } catch (e: Exception) {
        ScheduleResponse()
    }
    return meta.copy(tasks = tasks)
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
