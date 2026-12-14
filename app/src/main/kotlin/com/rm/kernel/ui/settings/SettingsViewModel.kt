package com.rm.kernel.ui.settings

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rm.kernel.AppContext
import com.rm.kernel.auth.SessionManager
import com.rm.kernel.auth.TokenManager
import com.rm.kernel.config.BaseUrlProvider
import com.rm.kernel.data.NetResult
import com.rm.kernel.data.ApiClient
import com.rm.kernel.reminders.CustomSoundStatus
import com.rm.kernel.reminders.NotificationChannels
import com.rm.kernel.reminders.ReminderAlarmScheduler
import com.rm.kernel.reminders.ReminderChannel
import com.rm.kernel.reminders.ReminderNotifier
import com.rm.kernel.reminders.ReminderPreferences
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

    // Reminder channel settings
    private val _channelSettings = MutableStateFlow(ReminderPreferences.getChannelSettings(AppContext.instance))
    val channelSettings: StateFlow<com.rm.kernel.reminders.ReminderChannelSettings> = _channelSettings.asStateFlow()

    // Custom sound status
    private val _customSoundStatus = MutableStateFlow(NotificationChannels.areCustomSoundsActive(AppContext.instance))
    val customSoundStatus: StateFlow<CustomSoundStatus> = _customSoundStatus.asStateFlow()

    // System permission statuses
    private val _notificationPermissionGranted = MutableStateFlow(false)
    val notificationPermissionGranted: StateFlow<Boolean> = _notificationPermissionGranted.asStateFlow()

    private val _exactAlarmsAllowed = MutableStateFlow(false)
    val exactAlarmsAllowed: StateFlow<Boolean> = _exactAlarmsAllowed.asStateFlow()

    private val _batteryOptimizationIgnored = MutableStateFlow(false)
    val batteryOptimizationIgnored: StateFlow<Boolean> = _batteryOptimizationIgnored.asStateFlow()

    init {
        refreshPermissionStatuses()
    }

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

    // --- Reminder Channel Settings ---

    fun setChannelEnabled(channel: ReminderChannel, enabled: Boolean) {
        ReminderPreferences.setChannelEnabled(AppContext.instance, channel, enabled)
        _channelSettings.value = ReminderPreferences.getChannelSettings(AppContext.instance)
        ReminderAlarmScheduler.rebuildFromCache(AppContext.instance)
    }

    fun sendTestNotification(channel: ReminderChannel) {
        val context = AppContext.instance
        val (title, description) = when (channel) {
            ReminderChannel.PRAYERS -> "Test Prayer" to "This is a test prayer reminder"
            ReminderChannel.TASKS -> "Test Task" to "This is a test task reminder"
            ReminderChannel.COMMITMENTS -> "Test Commitment" to "This is a test commitment reminder"
        }
        ReminderNotifier.showNotification(
            context = context,
            taskId = "test_${channel.name.lowercase()}_${System.currentTimeMillis()}",
            title = title,
            description = description,
            channel = channel
        )
    }

    // --- System Permission Status ---

    fun refreshPermissionStatuses() {
        val context = AppContext.instance

        // Notification permission
        val notificationGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        } else {
            true // Pre-Android 13 doesn't have this permission
        }
        _notificationPermissionGranted.value = notificationGranted

        // Exact alarms permission
        val exactAlarms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
        _exactAlarmsAllowed.value = exactAlarms

        // Battery optimization
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val batteryIgnored = powerManager.isIgnoringBatteryOptimizations(context.packageName)
        _batteryOptimizationIgnored.value = batteryIgnored

        // Custom sound status
        _customSoundStatus.value = NotificationChannels.areCustomSoundsActive(context)
    }

    fun openNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, AppContext.instance.packageName)
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        AppContext.instance.startActivity(intent)
    }

    fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.fromParts("package", AppContext.instance.packageName, null)
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            AppContext.instance.startActivity(intent)
        }
    }

    fun openBatteryOptimizationSettings() {
        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            data = Uri.fromParts("package", AppContext.instance.packageName, null)
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        AppContext.instance.startActivity(intent)
    }
}
