package com.rm.kernel.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rm.kernel.AppContext
import com.rm.kernel.auth.SessionManager
import com.rm.kernel.auth.TokenManager
import com.rm.kernel.config.BaseUrlProvider
import com.rm.kernel.data.NetResult
import com.rm.kernel.data.ApiClient
import com.rm.kernel.widget.WidgetUpdater
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel : ViewModel() {

    /** The saved base URL (or the default). */
    val baseUrl: StateFlow<String> = BaseUrlProvider.flow()
        .stateIn(viewModelScope, SharingStarted.Eagerly, BaseUrlProvider.default)

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _testing = MutableStateFlow(false)
    val testing: StateFlow<Boolean> = _testing.asStateFlow()

    private val _testResult = MutableStateFlow<String?>(null)
    val testResult: StateFlow<String?> = _testResult.asStateFlow()

    fun saveBaseUrl(input: String) {
        viewModelScope.launch {
            if (BaseUrlProvider.set(input)) {
                _message.value = "Saved"
                refreshWidgets()
            } else {
                _message.value = "Enter a full https:// address with no path, for example https://example.com"
            }
        }
    }

    fun resetBaseUrl() {
        viewModelScope.launch {
            BaseUrlProvider.reset()
            _message.value = "Reset to the default"
            refreshWidgets()
        }
    }

    /** Calls a harmless authenticated endpoint end to end, including the silent re-auth path. */
    fun testConnection() {
        viewModelScope.launch {
            _testing.value = true
            _testResult.value = null
            val result = SessionManager.withReauthRetry { ApiClient.get("/life-score") }
            _testResult.value = when (result) {
                is NetResult.Success -> "Connected (HTTP ${result.code}). Signed in."
                NetResult.Unauthorized -> "The server rejected the session (401) and it could not be refreshed."
                is NetResult.NetworkError -> "No connection to the server."
                is NetResult.HttpError -> "The server answered HTTP ${result.code}."
                is NetResult.Conflict -> "The server answered HTTP 409."
                is NetResult.ServiceUnavailable -> "The server is unavailable (503)."
            }
            _testing.value = false
        }
    }

    /**
     * Debug builds only (the button is hidden in release): replaces the stored
     * token with one the server will reject, so the 401 -> silent re-auth ->
     * retry path can be tested on demand. Follow it with "Test connection".
     */
    fun simulateExpiredToken() {
        viewModelScope.launch {
            TokenManager.saveToken("expired.invalid.token")
            _testResult.value = "Token replaced with an invalid one. Tap Test connection."
        }
    }

    fun signOut() {
        viewModelScope.launch { SessionManager.signOut() }
    }

    fun clearMessage() {
        _message.value = null
    }

    // Widgets read the same base URL, so nudge them to pick up the change now.
    private suspend fun refreshWidgets() {
        try {
            WidgetUpdater.updateAllWidgets(AppContext.instance)
        } catch (e: Exception) {
            // Cosmetic only: the widgets also refresh on their own schedule.
        }
    }
}
