package com.rm.kernel.data

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

data class FaithDetails(
    val salahDone: Int,
    val salahTotal: Int,
    val streak: Int,
    val rakuDoneToday: Boolean,
    val verseDoneToday: Boolean,
    val verseArabic: String,
    val verseTranslation: String,
    val verseReference: String,
    val faithScore: Double?
)

object FaithFallback {
    // An-Najm 53:39 — used whenever the API has no "today's verse" set.
    const val ARABIC = "وَأَن لَّيْسَ لِلْإِنسَانِ إِلَّا مَا سَعَىٰ"
    const val TRANSLATION = "And that man will only have what he strove for."
    const val REFERENCE = "An-Najm 53:39"
}

/**
 * NOTE ON FIELD NAMES: the spec doesn't give the exact shape of a Province's
 * `cachedDetails` blob, so the keys below are best-effort guesses based on
 * the widget mockups (salah count, raku, verse-of-the-day). Each lookup
 * tries a couple of likely key names and falls back gracefully. Once you can
 * inspect a real response (e.g. `curl https://self-khilafah.vercel.app/api/provinces`),
 * update the key names marked TODO to match exactly.
 */
fun extractFaithDetails(province: Province?): FaithDetails {
    val details = province?.cachedDetails as? JsonObject

    fun JsonObject.intOr(vararg keys: String): Int? =
        keys.firstNotNullOfOrNull { this[it]?.jsonPrimitive?.intOrNull }

    fun JsonObject.boolOr(vararg keys: String): Boolean? =
        keys.firstNotNullOfOrNull { this[it]?.jsonPrimitive?.booleanOrNull }

    fun JsonObject.stringOr(vararg keys: String): String? =
        keys.firstNotNullOfOrNull { this[it]?.jsonPrimitive?.contentOrNull }

    val salahDone = details?.intOr("salahCount", "salahCompleted", "salahDone") ?: 0 // TODO: confirm key
    val salahTotal = details?.intOr("salahTotal", "salahGoal") ?: 5
    val rakuDone = details?.boolOr("rakuDoneToday", "rakuDone", "rakatDoneToday") ?: false // TODO: confirm key
    val verseDone = details?.boolOr("verseDoneToday", "verseDone", "quranDoneToday") ?: false // TODO: confirm key

    val verseArabic = details?.stringOr("verseArabic", "todayVerseArabic", "verseText")
        ?: FaithFallback.ARABIC
    val verseTranslation = details?.stringOr("verseTranslation", "todayVerseTranslation")
        ?: FaithFallback.TRANSLATION
    val verseReference = details?.stringOr("verseReference", "todayVerseReference", "verseRef")
        ?: FaithFallback.REFERENCE

    return FaithDetails(
        salahDone = salahDone.coerceIn(0, salahTotal),
        salahTotal = salahTotal,
        streak = province?.streak ?: 0,
        rakuDoneToday = rakuDone,
        verseDoneToday = verseDone,
        verseArabic = verseArabic,
        verseTranslation = verseTranslation,
        verseReference = verseReference,
        faithScore = province?.cachedScore
    )
}
