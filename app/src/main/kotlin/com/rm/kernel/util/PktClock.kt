package com.rm.kernel.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * The only place that asks "what time is it". Always Asia/Karachi (PKT),
 * whatever time zone the phone is set to, because the schedule's "HH:MM"
 * strings are PKT wall-clock times.
 */
object PktClock {
    val zone: ZoneId = ZoneId.of("Asia/Karachi")

    private val hhmm = DateTimeFormatter.ofPattern("HH:mm")

    fun today(): LocalDate = LocalDate.now(zone)

    fun nowMinutes(): Int {
        val now = LocalTime.now(zone)
        return now.hour * 60 + now.minute
    }

    /** An epoch timestamp as "HH:mm" in PKT. */
    fun formatTime(epochMillis: Long): String =
        Instant.ofEpochMilli(epochMillis).atZone(zone).format(hhmm)

    /** "2026-12-05" to a date, or null if it is not one. */
    fun parseDate(text: String?): LocalDate? =
        if (text.isNullOrBlank()) null else try { LocalDate.parse(text) } catch (e: Exception) { null }
}
