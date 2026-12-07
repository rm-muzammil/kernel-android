package com.rm.kernel.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rm.kernel.data.schedule.GenerateOutcome
import com.rm.kernel.data.schedule.LoadResult
import com.rm.kernel.data.schedule.RegenMode
import com.rm.kernel.data.schedule.ScheduleCache
import com.rm.kernel.data.schedule.ScheduleRepository
import com.rm.kernel.data.schedule.ScheduleResponse
import com.rm.kernel.data.schedule.ScheduledTask
import com.rm.kernel.data.schedule.StatusResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ConfirmRegenerate(val mode: RegenMode, val prompt: String)

data class TodayUiState(
    /** True until the first load attempt has finished. */
    val initialLoading: Boolean = true,
    val refreshing: Boolean = false,
    val schedule: ScheduleResponse? = null,
    /** True when [schedule] is the saved copy because the network failed. Actions are hidden then. */
    val fromCache: Boolean = false,
    val savedAtMillis: Long? = null,
    val offlineReason: String? = null,
    /** Set only when there is nothing at all to show. */
    val loadError: String? = null,
    /** Items with a change in flight, mapped to the status being applied. */
    val pending: Map<String, String> = emptyMap(),
    val generating: Boolean = false,
    val confirm: ConfirmRegenerate? = null,
    val message: String? = null
)

class TodayViewModel : ViewModel() {

    private val _state = MutableStateFlow(TodayUiState())
    val state: StateFlow<TodayUiState> = _state.asStateFlow()

    private var lastFetchMillis = 0L

    init {
        refresh()
    }

    fun refresh() {
        if (_state.value.refreshing) return
        _state.update { it.copy(refreshing = true) }
        viewModelScope.launch { load() }
    }

    /** Called when the screen comes back to the foreground. */
    fun refreshIfStale() {
        if (System.currentTimeMillis() - lastFetchMillis > STALE_AFTER_MILLIS) refresh()
    }

    private suspend fun load() {
        when (val result = ScheduleRepository.load()) {
            is LoadResult.Fresh -> {
                lastFetchMillis = result.fetchedAtMillis
                _state.update {
                    it.copy(
                        initialLoading = false,
                        refreshing = false,
                        schedule = result.schedule.withPending(it.pending),
                        fromCache = false,
                        savedAtMillis = result.fetchedAtMillis,
                        offlineReason = null,
                        loadError = null
                    )
                }
            }
            is LoadResult.FromCache -> _state.update {
                it.copy(
                    initialLoading = false,
                    refreshing = false,
                    schedule = result.schedule,
                    fromCache = true,
                    savedAtMillis = result.savedAtMillis,
                    offlineReason = result.reason,
                    loadError = null
                )
            }
            is LoadResult.Failed -> _state.update {
                it.copy(initialLoading = false, refreshing = false, loadError = result.reason)
            }
        }
    }

    fun onAction(task: ScheduledTask, action: TaskAction) {
        val current = _state.value
        if (current.fromCache || current.pending.containsKey(task.id)) return
        val before = current.schedule?.tasks?.firstOrNull { it.id == task.id } ?: return

        val target = when (action) {
            TaskAction.Done -> "done"
            TaskAction.Skip -> "skipped"
            TaskAction.Undo -> "pending"
        }

        // Optimistic: show the new status immediately.
        _state.update {
            it.copy(
                schedule = it.schedule?.updateTask(task.id) { t -> t.copy(status = target) },
                pending = it.pending + (task.id to target)
            )
        }

        viewModelScope.launch {
            when (val result = ScheduleRepository.setStatus(task.id, target)) {
                is StatusResult.Ok -> {
                    // Adopt the server's word on the status, if it gave one.
                    val confirmed = result.serverStatus ?: target
                    _state.update {
                        it.copy(
                            schedule = it.schedule?.updateTask(task.id) { t -> t.copy(status = confirmed) },
                            pending = it.pending - task.id
                        )
                    }
                    persistCache()
                }
                StatusResult.Locked -> rollback(before, "This item is locked and cannot be changed.")
                is StatusResult.Failed -> rollback(before, result.message)
            }
        }
    }

    private fun rollback(before: ScheduledTask, message: String) {
        _state.update {
            it.copy(
                schedule = it.schedule?.updateTask(before.id) { _ -> before },
                pending = it.pending - before.id,
                message = message
            )
        }
    }

    private suspend fun persistCache() {
        val state = _state.value
        val schedule = state.schedule ?: return
        if (state.fromCache) return
        ScheduleCache.write(schedule, state.savedAtMillis ?: System.currentTimeMillis())
    }

    // ---- Regenerate ----

    fun regenerate(mode: RegenMode) {
        runGenerate(mode, confirmedReplaceAi = false)
    }

    fun confirmRegenerate() {
        val request = _state.value.confirm ?: return
        _state.update { it.copy(confirm = null) }
        runGenerate(request.mode, confirmedReplaceAi = true)
    }

    fun dismissConfirm() {
        _state.update { it.copy(confirm = null) }
    }

    private fun runGenerate(mode: RegenMode, confirmedReplaceAi: Boolean) {
        if (_state.value.generating) return
        _state.update { it.copy(generating = true) }
        viewModelScope.launch {
            when (val outcome = ScheduleRepository.generate(mode, confirmedReplaceAi)) {
                is GenerateOutcome.Done -> {
                    val count = outcome.taskCount?.let { " ($it items)" }.orEmpty()
                    _state.update { it.copy(generating = false, message = "Schedule regenerated$count") }
                    // Load the schedule that was just generated.
                    _state.update { it.copy(refreshing = true) }
                    load()
                }
                is GenerateOutcome.NeedsConfirmation -> _state.update {
                    it.copy(generating = false, confirm = ConfirmRegenerate(mode, outcome.prompt))
                }
                is GenerateOutcome.Failed -> _state.update {
                    it.copy(generating = false, message = outcome.message)
                }
            }
        }
    }

    fun consumeMessage() {
        _state.update { it.copy(message = null) }
    }

    private companion object {
        const val STALE_AFTER_MILLIS = 2 * 60 * 1000L
    }
}

/** Re-applies the optimistic statuses of changes that are still in flight, so a refresh does not flicker them back. */
private fun ScheduleResponse.withPending(pending: Map<String, String>): ScheduleResponse {
    if (pending.isEmpty()) return this
    return copy(tasks = tasks.map { task -> pending[task.id]?.let { task.copy(status = it) } ?: task })
}
