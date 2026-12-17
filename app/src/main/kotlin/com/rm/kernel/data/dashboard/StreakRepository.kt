package com.rm.kernel.data.dashboard

import com.rm.kernel.auth.SessionManager
import com.rm.kernel.data.ApiClient
import com.rm.kernel.data.NetResult
import com.rm.kernel.util.PktClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

data class StreakState(
    val streak: PrayerStreak? = null,
    val savedAtMillis: Long? = null,
    val loading: Boolean = false,
    val fromCache: Boolean = false,
    val error: String? = null
)

object StreakRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val running = AtomicBoolean(false)
    private val _state = MutableStateFlow(StreakState())
    val state: StateFlow<StreakState> = _state.asStateFlow()

    fun requestRefresh() {
        scope.launch { refreshNow() }
    }

    suspend fun refreshNow() {
        if (!running.compareAndSet(false, true)) return
        try {
            refresh()
        } finally {
            running.set(false)
        }
    }

    fun reset() {
        _state.value = StreakState()
    }

    private suspend fun refresh() {
        _state.update { it.copy(loading = true, error = null) }
        var cached = _state.value.streak
        if (cached == null) {
            val saved = DashboardCache.readStreak()
            if (saved != null) {
                cached = saved.streak
                _state.update {
                    it.copy(streak = saved.streak, savedAtMillis = saved.savedAtMillis, fromCache = true)
                }
            }
        }

        val result = SessionManager.withReauthRetry { ApiClient.get("/streak") }
        when (result) {
            is NetResult.Success -> {
                val parsed = parseStreak(result.value)
                if (parsed != null) {
                    val now = System.currentTimeMillis()
                    DashboardCache.saveStreak(result.value, now)
                    _state.update {
                        it.copy(streak = parsed, savedAtMillis = now, loading = false, fromCache = false, error = null)
                    }
                } else {
                    _state.update { it.copy(loading = false, error = "The prayer streak could not be read") }
                }
            }
            else -> {
                val fallback = streakFallbackFor(result, cached, mockPrayerStreak())
                _state.update {
                    it.copy(
                        streak = fallback,
                        loading = false,
                        fromCache = fallback != null && fallback === cached,
                        error = when (result) {
                            is NetResult.NetworkError -> "No connection to the server"
                            NetResult.Unauthorized -> "Your session expired"
                            is NetResult.HttpError -> result.message ?: "The server answered HTTP ${result.code}"
                            is NetResult.ServiceUnavailable -> result.message ?: "The server is unavailable"
                            is NetResult.Conflict -> result.message ?: "The server could not load the prayer streak"
                            is NetResult.Success -> null
                        }
                    )
                }
            }
        }
    }
}

internal fun streakFallbackFor(
    result: NetResult<String>,
    cached: PrayerStreak?,
    mock: PrayerStreak
): PrayerStreak? = when {
    result is NetResult.HttpError && result.code == 404 -> mock
    result is NetResult.NetworkError -> cached ?: mock
    else -> cached
}

internal fun mockPrayerStreak(): PrayerStreak {
    val today = PktClock.today()
    val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
    val week = (0L..6L).map { offset ->
        val date = monday.plusDays(offset)
        StreakWeekDay(
            date = date.toString(),
            weekday = PktClock.weekdayShort(date),
            status = when {
                date.isBefore(today) -> "missed"
                date == today -> "today"
                else -> "upcoming"
            }
        )
    }
    return PrayerStreak(
        date = PktClock.todayString(),
        current = 0,
        longest = 0,
        todayQualified = false,
        todayPrayersDone = 0,
        rule = "five_prayers",
        freeze = StreakFreeze(balance = 0, max = 2, earnedEvery = 7, usedToday = false),
        week = week,
        updatedAt = "${PktClock.todayString()}T00:00:00+05:00",
        isMock = true
    )
}
