package com.rm.kernel.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The only place that asks "what time is it". Always Asia/Karachi (PKT),
 * whatever time zone the phone is set to, because the schedule's "HH:MM"
 * strings are PKT wall-clock times.
 */
object PktClock {
    val zone: ZoneId = ZoneId.of("Asia/Karachi")

    private val hhmm = DateTimeFormatter.ofPattern("HH:mm")
    private val isoDate = DateTimeFormatter.ISO_LOCAL_DATE
    private val weekday = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)

    fun today(): LocalDate = LocalDate.now(zone)

    fun todayString(): String = today().format(isoDate)

    fun weekdayShort(date: LocalDate): String = date.format(weekday)

    fun nowMinutes(): Int {
        val now = LocalTime.now(zone)
        return now.hour * 60 + now.minute
    }

    /** An epoch timestamp as "HH:mm" in PKT. */
    fun formatTime(epochMillis: Long): String =
        Instant.ofEpochMilli(epochMillis).atZone(zone).format(hhmm)

    /** An ISO-8601 instant such as "2026-12-05T01:58:20.360Z" as "HH:mm" in PKT, or null if it does not parse. */
    fun formatIso(text: String?): String? {
        if (text.isNullOrBlank()) return null
        return try {
            Instant.parse(text).atZone(zone).format(hhmm)
        } catch (e: Exception) {
            null
        }
    }

    /** "2026-12-05" to a date, or null if it is not one. */
    fun parseDate(text: String?): LocalDate? =
        if (text.isNullOrBlank()) null else try { LocalDate.parse(text) } catch (e: Exception) { null }
}
