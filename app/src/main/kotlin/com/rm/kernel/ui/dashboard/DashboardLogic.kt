package com.rm.kernel.ui.dashboard

// Pure logic for the Dashboard. Free of Android and Compose types so it can be
// checked on a plain JVM.

enum class ScoreBand { Good, Medium, Low, Unknown }

/** Green above 70, amber from 40 to 70, red below 40. A missing score is Unknown. */
fun scoreBand(score: Double?): ScoreBand = when {
    score == null || score.isNaN() -> ScoreBand.Unknown
    score > 70.0 -> ScoreBand.Good
    score >= 40.0 -> ScoreBand.Medium
    else -> ScoreBand.Low
}

/** A score as a whole number, or "--" when there is none. Built from Long.toString so device locale digits never appear. */
fun scoreText(score: Double?): String =
    if (score == null || score.isNaN()) "--" else Math.round(score).toString()

/** 0..100 as 0f..1f for the ring; a missing score is an empty ring. */
fun ringFraction(score: Double?): Float =
    if (score == null || score.isNaN()) 0f else (score / 100.0).coerceIn(0.0, 1.0).toFloat()

/** A 0..1 weight as "25%", or null when there is none. */
fun percentText(weight: Double?): String? =
    if (weight == null || weight.isNaN()) null else Math.round(weight * 100).toString() + "%"

/** Active items first, inactive ones after, each group keeping the server's order. */
fun <T> activeFirst(items: List<T>, isActive: (T) -> Boolean): List<T> =
    items.filter(isActive) + items.filterNot(isActive)

/** True if the text contains Arabic-script characters, so it should be laid out right to left. */
fun containsArabic(text: String): Boolean = text.any {
    it.code in 0x0600..0x06FF || it.code in 0x0750..0x077F ||
        it.code in 0xFB50..0xFDFF || it.code in 0xFE70..0xFEFF
}
