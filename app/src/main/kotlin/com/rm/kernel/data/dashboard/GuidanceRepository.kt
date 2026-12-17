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

data class GuidanceState(
    val guidance: Guidance? = null,
    val guidanceDay: String? = null,
    /** When the guidance on screen was received (or saved, for the offline copy). */
    val receivedAtMillis: Long? = null,
    val loading: Boolean = false,
    /** True when [guidance] is the saved copy because the request did not succeed. */
    val fromCache: Boolean = false,
    val error: String? = null
)

/** Provides one server guidance request per PKT date, with an explicit force path. */
object GuidanceRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val running = AtomicBoolean(false)
    private val _state = MutableStateFlow(GuidanceState())
    val state: StateFlow<GuidanceState> = _state.asStateFlow()

    fun ensureForCurrentForeground() {
        requestRefresh()
    }

    fun requestRefresh(force: Boolean = false) {
        scope.launch { refreshForToday(force) }
    }

    suspend fun refreshForToday(force: Boolean = false) {
        if (!running.compareAndSet(false, true)) return
        try {
            fetch(PktClock.todayString(), force)
        } finally {
            running.set(false)
        }
    }

    /** Forget everything in memory (sign-out). */
    fun reset() {
        _state.value = GuidanceState()
    }

    private suspend fun fetch(day: String, force: Boolean) {
        _state.update { it.copy(loading = true) }

        if (_state.value.guidance == null) {
            DashboardCache.readGuidance()?.let { saved ->
                _state.update {
                    it.copy(
                        guidance = saved.guidance,
                        guidanceDay = saved.day,
                        receivedAtMillis = saved.savedAtMillis,
                        fromCache = saved.day != day
                    )
                }
            }
        }
        _state.update {
            it.copy(fromCache = it.guidance != null && it.guidanceDay != day)
        }

        if (!force && DashboardCache.guidanceAttemptedOn(day)) {
            _state.update { it.copy(loading = false, error = null) }
            return
        }

        DashboardCache.markGuidanceAttempted(day)
        when (val result = SessionManager.withReauthRetry { ApiClient.get("/faith/guidance") }) {
            is NetResult.Success -> {
                val parsed = parseGuidance(result.value)
                if (parsed != null) {
                    val now = System.currentTimeMillis()
                    DashboardCache.saveGuidance(result.value, now, day)
                    _state.update {
                        it.copy(
                            guidance = parsed,
                            guidanceDay = day,
                            receivedAtMillis = now,
                            loading = false,
                            fromCache = false,
                            error = null
                        )
                    }
                } else {
                    _state.update { it.copy(loading = false, error = "The guidance could not be read") }
                }
            }
            is NetResult.NetworkError ->
                _state.update { it.copy(loading = false, error = "No connection to the server") }
            NetResult.Unauthorized ->
                _state.update { it.copy(loading = false, error = "Your session expired") }
            is NetResult.ServiceUnavailable -> {
                _state.update { it.copy(loading = false, error = result.message ?: "Guidance is unavailable right now") }
            }
            is NetResult.HttpError -> {
                _state.update { it.copy(loading = false, error = result.message ?: "The server answered HTTP ${result.code}") }
            }
            is NetResult.Conflict -> {
                _state.update { it.copy(loading = false, error = result.message ?: "Guidance is unavailable right now") }
            }
        }
    }
}
