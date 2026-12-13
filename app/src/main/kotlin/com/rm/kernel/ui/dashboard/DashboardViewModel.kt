package com.rm.kernel.ui.dashboard

import androidx.lifecycle.ViewModel
import com.rm.kernel.data.dashboard.GuidanceRepository
import com.rm.kernel.data.dashboard.GuidanceState
import com.rm.kernel.data.dashboard.ScoresRepository
import com.rm.kernel.data.dashboard.ScoresState
import kotlinx.coroutines.flow.StateFlow

/**
 * Thin: the data and its refresh rules live in the repositories, which also
 * serve the Today screen (it asks for a scores refresh after Done or Undo).
 */
class DashboardViewModel : ViewModel() {

    val scores: StateFlow<ScoresState> = ScoresRepository.state
    val guidance: StateFlow<GuidanceState> = GuidanceRepository.state

    init {
        ScoresRepository.requestRefresh()
        GuidanceRepository.ensureForCurrentForeground()
    }

    /** Pull-to-refresh: scores and provinces only. The guidance is limited to once per app foreground. */
    fun refresh() {
        ScoresRepository.requestRefresh()
    }

    /** Called when the screen returns to the foreground. */
    fun onResume() {
        ScoresRepository.refreshIfStale()
        GuidanceRepository.ensureForCurrentForeground()
    }
}
