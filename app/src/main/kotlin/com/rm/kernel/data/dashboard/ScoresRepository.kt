package com.rm.kernel.data.dashboard

import com.rm.kernel.auth.SessionManager
import com.rm.kernel.data.ApiClient
import com.rm.kernel.data.NetResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicBoolean

data class ScoresState(
    val lifeScore: LifeScoreSummary? = null,
    val provinces: List<ProvinceSummary> = emptyList(),
    /** When this data was fetched from the server (or saved, if it came from the offline copy). */
    val fetchedAtMillis: Long? = null,
    val refreshing: Boolean = false,
    /** True once a load attempt has finished, successful or not. */
    val loadedOnce: Boolean = false,
    /** Set when the latest refresh did not fully succeed; the data on screen is then older than the user may assume. */
    val error: String? = null
) {
    val hasData: Boolean get() = lifeScore != null || provinces.isNotEmpty()
}

/**
 * The one source of life score and province data, shared by the Dashboard
 * and by the Today screen (which asks for a refresh after Done or Undo, since
 * the server updates Faith scores immediately).
 *
 * It lives in an app-wide scope on purpose: a refresh requested from Today
 * must finish even if the user switches tabs.
 */
object ScoresRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val running = AtomicBoolean(false)
    private val refreshMutex = Mutex()

    @Volatile
    private var rerunRequested = false

    private val _state = MutableStateFlow(ScoresState())
    val state: StateFlow<ScoresState> = _state.asStateFlow()

    /** Fire and forget. Requests that arrive while one is running collapse into one more refresh afterwards. */
    fun requestRefresh() {
        if (!running.compareAndSet(false, true)) {
            rerunRequested = true
            return
        }
        scope.launch {
            try {
                refreshOnce()
            } finally {
                running.set(false)
                if (rerunRequested) {
                    rerunRequested = false
                    requestRefresh()
                }
            }
        }
    }

    fun refreshIfStale(maxAgeMillis: Long = 2 * 60 * 1000L) {
        if (running.get()) return // a refresh is already on its way
        val fetchedAt = _state.value.fetchedAtMillis
        if (fetchedAt == null || System.currentTimeMillis() - fetchedAt > maxAgeMillis) requestRefresh()
    }

    suspend fun refreshNow() {
        refreshOnce()
    }

    /** Forget everything in memory (sign-out). */
    fun reset() {
        _state.value = ScoresState()
    }

    private suspend fun refreshOnce() = refreshMutex.withLock {
        refreshLocked()
    }

    private suspend fun refreshLocked() {
        _state.update { it.copy(refreshing = true) }

        // Show the saved copy straight away if there is nothing on screen yet.
        if (!_state.value.hasData) {
            DashboardCache.readScores()?.let { saved ->
                _state.update {
                    it.copy(
                        lifeScore = saved.lifeScore,
                        provinces = saved.provinces,
                        fetchedAtMillis = saved.savedAtMillis
                    )
                }
            }
        }

        val (lifeResult, provincesResult) = coroutineScope {
            val life = async { SessionManager.withReauthRetry { ApiClient.get("/life-score") } }
            val provinces = async { SessionManager.withReauthRetry { ApiClient.get("/provinces") } }
            life.await() to provinces.await()
        }

        val lifeRaw = (lifeResult as? NetResult.Success)?.value
        val provincesRaw = (provincesResult as? NetResult.Success)?.value
        val life = lifeRaw?.let { parseLifeScore(it) }
        val provinces = provincesRaw?.let { parseProvinces(it) }

        if (life == null && provinces == null) {
            val reason = failureReason(lifeResult, provincesResult)
            _state.update { it.copy(refreshing = false, loadedOnce = true, error = reason) }
            return
        }

        val now = System.currentTimeMillis()
        DashboardCache.saveScores(
            lifeScoreRaw = if (life != null) lifeRaw else null,
            provincesRaw = if (provinces != null) provincesRaw else null,
            savedAtMillis = now
        )
        _state.update {
            it.copy(
                lifeScore = life ?: it.lifeScore,
                provinces = provinces ?: it.provinces,
                fetchedAtMillis = now,
                refreshing = false,
                loadedOnce = true,
                error = if (life == null || provinces == null) "Some of the data could not be refreshed" else null
            )
        }
    }

    private fun failureReason(vararg results: NetResult<String>): String = when {
        results.any { it is NetResult.Unauthorized } -> "Your session expired"
        results.any { it is NetResult.NetworkError } -> "No connection to the server"
        results.any { it is NetResult.ServiceUnavailable } -> "The server is unavailable"
        results.any { it is NetResult.Success } -> "The server sent a response the app could not read"
        else -> "The server could not be reached"
    }
}
