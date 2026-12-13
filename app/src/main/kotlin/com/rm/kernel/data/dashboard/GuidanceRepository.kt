package com.rm.kernel.data.dashboard

import com.rm.kernel.auth.SessionManager
import com.rm.kernel.data.ApiClient
import com.rm.kernel.data.NetResult
import com.rm.kernel.util.AppForeground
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
    /** When the guidance on screen was received (or saved, for the offline copy). */
    val receivedAtMillis: Long? = null,
    val loading: Boolean = false,
    /** True when [guidance] is the saved copy because the request did not succeed. */
    val fromCache: Boolean = false,
    val error: String? = null
)

/**
 * The server builds the Faith guidance once a day and caches it, so the app
 * asks at most once per app foreground (see AppForeground). Repeated calls to
 * [ensureForCurrentForeground] within the same foreground do nothing.
 *
 * An attempt counts as the foreground's one request once the server has
 * answered it, success or error. If there was no connection at all the
 * server never saw it, so it does not count and the next call tries again.
 */
object GuidanceRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val running = AtomicBoolean(false)

    @Volatile
    private var consumedEpoch = -1

    private val _state = MutableStateFlow(GuidanceState())
    val state: StateFlow<GuidanceState> = _state.asStateFlow()

    fun ensureForCurrentForeground() {
        val epoch = AppForeground.epoch
        if (epoch == consumedEpoch) return
        if (!running.compareAndSet(false, true)) return
        scope.launch {
            try {
                fetch(epoch)
            } finally {
                running.set(false)
            }
        }
    }

    /** Forget everything in memory (sign-out). */
    fun reset() {
        consumedEpoch = -1
        _state.value = GuidanceState()
    }

    private suspend fun fetch(epoch: Int) {
        _state.update { it.copy(loading = true) }

        if (_state.value.guidance == null) {
            DashboardCache.readGuidance()?.let { saved ->
                _state.update {
                    it.copy(guidance = saved.guidance, receivedAtMillis = saved.savedAtMillis, fromCache = true)
                }
            }
        }

        when (val result = SessionManager.withReauthRetry { ApiClient.get("/faith/guidance") }) {
            is NetResult.Success -> {
                consumedEpoch = epoch
                val parsed = parseGuidance(result.value)
                if (parsed != null) {
                    val now = System.currentTimeMillis()
                    DashboardCache.saveGuidance(result.value, now)
                    _state.update {
                        it.copy(guidance = parsed, receivedAtMillis = now, loading = false, fromCache = false, error = null)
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
                consumedEpoch = epoch
                _state.update { it.copy(loading = false, error = result.message ?: "Guidance is unavailable right now") }
            }
            is NetResult.HttpError -> {
                consumedEpoch = epoch
                _state.update { it.copy(loading = false, error = result.message ?: "The server answered HTTP ${result.code}") }
            }
            is NetResult.Conflict -> {
                consumedEpoch = epoch
                _state.update { it.copy(loading = false, error = result.message ?: "Guidance is unavailable right now") }
            }
        }
    }
}
