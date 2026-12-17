package com.rm.kernel.data.dashboard

import com.rm.kernel.data.ApiJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

// These models are parsed by hand, field by field, instead of decoded
// automatically: a missing key, a null, or a value of an unexpected type then
// only affects that one field, never the whole response.

data class DimensionScore(
    val slug: String,
    val name: String,
    val weight: Double?,
    val score: Double?,
    val contribution: Double?
)

/** GET /api/life-score. Only ACTIVE provinces are counted by the server, so [dimensions] can be short, even a single entry. */
data class LifeScoreSummary(
    val lifeScore: Double?,
    val totalWeight: Double?,
    val dimensions: List<DimensionScore>,
    val characterScore: Double?,
    val missionScore: Double?,
    val isoWeek: String?
) {
    fun faithScore(): Int? = dimensions
        .firstOrNull { it.slug.equals("faith", ignoreCase = true) }
        ?.score
        ?.toBoundedScore()
}

private fun Double.toBoundedScore(): Int? =
    takeIf { isFinite() }?.toInt()?.coerceIn(0, 100)

/** One entry of GET /api/provinces. Inactive provinces are included by the server, carrying stale data. */
data class ProvinceSummary(
    val id: String,
    val name: String,
    val slug: String,
    val score: Double?,
    val streak: Int,
    val todayDone: Boolean,
    val stale: Boolean,
    val active: Boolean
)

data class GuidanceVerse(val arabic: String, val translation: String, val reference: String)

data class GuidanceHadith(val text: String, val source: String)

/** GET /api/faith/guidance. */
data class Guidance(
    val greeting: String?,
    val focusToday: String?,
    val weaknessAlert: String?,
    val verse: GuidanceVerse?,
    val hadith: GuidanceHadith?,
    val specialDay: String?,
    val actionItems: List<String>,
    val generatedAt: String?
)

/** GET /api/streak. */
data class PrayerStreak(
    val date: String,
    val current: Int,
    val longest: Int,
    val todayQualified: Boolean,
    val todayPrayersDone: Int,
    val rule: String,
    val freeze: StreakFreeze,
    val week: List<StreakWeekDay>,
    val updatedAt: String,
    /** True when this streak was generated locally because the endpoint is not deployed. */
    val isMock: Boolean = false
)

data class StreakFreeze(
    val balance: Int,
    val max: Int,
    val earnedEvery: Int,
    val usedToday: Boolean
)

data class StreakWeekDay(
    val date: String,
    val weekday: String,
    val status: String
)

// ---- field readers (all return null instead of throwing) ----

private fun JsonElement?.text(): String? =
    (this as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

private fun JsonElement?.number(): Double? = (this as? JsonPrimitive)?.doubleOrNull

private fun JsonElement?.integer(): Int? = (this as? JsonPrimitive)?.intOrNull

private fun JsonElement?.flag(): Boolean? = (this as? JsonPrimitive)?.booleanOrNull

private fun parseObject(raw: String): JsonObject? = try {
    ApiJson.parseToJsonElement(raw) as? JsonObject
} catch (e: Exception) {
    null
}

/**
 * Turns a value of unknown shape into one line of text: a string as is, an
 * object as its string values joined with a dash, anything else as nothing.
 * Used where the response shape has not been confirmed (specialDay and the
 * entries of actionItems).
 */
internal fun describe(element: JsonElement?): String? = when (element) {
    null, JsonNull -> null
    is JsonPrimitive -> element.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
    is JsonObject -> element.values
        .mapNotNull { value ->
            (value as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        }
        .joinToString(" \u2014 ")
        .ifBlank { null }
    is JsonArray -> null
}

fun parseLifeScore(raw: String): LifeScoreSummary? {
    val root = parseObject(raw) ?: return null

    val dimensions = (root["dimensions"] as? JsonArray).orEmpty().mapNotNull { element ->
        val item = element as? JsonObject ?: return@mapNotNull null
        val slug = item["slug"].text() ?: ""
        val name = item["name"].text() ?: slug
        if (slug.isEmpty() && name.isEmpty()) return@mapNotNull null
        DimensionScore(
            slug = slug,
            name = name,
            weight = item["weight"].number(),
            score = item["score"].number(),
            contribution = item["contribution"].number()
        )
    }

    return LifeScoreSummary(
        lifeScore = root["lifeScore"].number(),
        totalWeight = root["totalWeight"].number(),
        dimensions = dimensions,
        characterScore = root["characterScore"].number(),
        missionScore = root["missionScore"].number(),
        isoWeek = root["isoWeek"].text()
    )
}

/** Accepts `{"provinces": [...]}` or a bare array. */
fun parseProvinces(raw: String): List<ProvinceSummary>? {
    val element = try {
        ApiJson.parseToJsonElement(raw)
    } catch (e: Exception) {
        return null
    }
    val array = when (element) {
        is JsonObject -> element["provinces"] as? JsonArray
        is JsonArray -> element
        else -> null
    } ?: return null

    return array.mapNotNull { entry ->
        val item = entry as? JsonObject ?: return@mapNotNull null
        val slug = item["slug"].text() ?: ""
        val name = item["name"].text() ?: slug
        if (slug.isEmpty() && name.isEmpty()) return@mapNotNull null
        ProvinceSummary(
            id = item["id"].text() ?: slug,
            name = name,
            slug = slug,
            score = item["cachedScore"].number() ?: item["score"].number(),
            streak = item["streak"].integer() ?: 0,
            todayDone = item["todayDone"].flag() ?: false,
            stale = item["stale"].flag() ?: false,
            active = item["active"].flag() ?: true
        )
    }
}

fun parseGuidance(raw: String): Guidance? {
    val root = parseObject(raw) ?: return null

    val verse = (root["verse"] as? JsonObject)?.let {
        val arabic = it["arabic"].text()
        val translation = it["translation"].text()
        val reference = it["reference"].text()
        if (arabic == null && translation == null) null else GuidanceVerse(arabic ?: "", translation ?: "", reference ?: "")
    }

    val hadith = (root["hadith"] as? JsonObject)?.let {
        val text = it["text"].text()
        if (text == null) null else GuidanceHadith(text, it["source"].text() ?: "")
    }

    return Guidance(
        greeting = root["greeting"].text(),
        focusToday = root["focusToday"].text(),
        weaknessAlert = root["weaknessAlert"].text(),
        verse = verse,
        hadith = hadith,
        specialDay = describe(root["specialDay"]),
        actionItems = (root["actionItems"] as? JsonArray).orEmpty().mapNotNull { describe(it) },
        generatedAt = root["generatedAt"].text()
    )
}

fun parseStreak(raw: String): PrayerStreak? {
    val root = parseObject(raw) ?: return null

    val freezeObj = root["freeze"] as? JsonObject ?: return null
    val freeze = StreakFreeze(
        balance = freezeObj["balance"].integer() ?: return null,
        max = freezeObj["max"].integer() ?: return null,
        earnedEvery = freezeObj["earnedEvery"].integer() ?: return null,
        usedToday = freezeObj["usedToday"].flag() ?: return null
    )

    val weekItems = root["week"] as? JsonArray ?: return null
    if (weekItems.size != 7) return null
    val validStatuses = setOf("qualified", "frozen", "missed", "today", "upcoming")
    val week = weekItems.map { entry ->
        val item = entry as? JsonObject ?: return null
        val date = item["date"].text() ?: ""
        val weekday = item["weekday"].text() ?: ""
        val status = item["status"].text() ?: ""
        if (date.isEmpty() || weekday.isEmpty() || status !in validStatuses) return null
        StreakWeekDay(date = date, weekday = weekday, status = status)
    }

    return PrayerStreak(
        date = root["date"].text() ?: return null,
        current = root["current"].integer() ?: return null,
        longest = root["longest"].integer() ?: return null,
        todayQualified = root["todayQualified"].flag() ?: return null,
        todayPrayersDone = root["todayPrayersDone"].integer() ?: return null,
        rule = root["rule"].text() ?: return null,
        freeze = freeze,
        week = week,
        updatedAt = root["updatedAt"].text() ?: return null
    )
}
