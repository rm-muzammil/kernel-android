package com.rm.kernel.ui.settings

import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rm.kernel.BuildConfig
import com.rm.kernel.reminders.ReminderChannel
import com.rm.kernel.reminders.ReminderPreferences
import com.rm.kernel.ui.theme.BrandGreen
import com.rm.kernel.ui.theme.Card
import com.rm.kernel.ui.theme.TextMuted
import com.rm.kernel.ui.theme.TextPrimary
import com.rm.kernel.ui.theme.TextSecondary

@Composable
fun SettingsScreen(viewModel: SettingsViewModel = viewModel()) {
    val savedUrl by viewModel.baseUrl.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val testing by viewModel.testing.collectAsStateWithLifecycle()
    val testResult by viewModel.testResult.collectAsStateWithLifecycle()
    val channelSettings by viewModel.channelSettings.collectAsStateWithLifecycle()
    val customSoundStatus by viewModel.customSoundStatus.collectAsStateWithLifecycle()
    val notificationPermissionGranted by viewModel.notificationPermissionGranted.collectAsStateWithLifecycle()
    val exactAlarmsAllowed by viewModel.exactAlarmsAllowed.collectAsStateWithLifecycle()
    val batteryOptimizationIgnored by viewModel.batteryOptimizationIgnored.collectAsStateWithLifecycle()

    // Re-seeded whenever the saved value changes (save, reset, first load).
    var urlField by remember(savedUrl) { mutableStateOf(savedUrl) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        SectionTitle("Server")
        SectionCard {
            OutlinedTextField(
                value = urlField,
                onValueChange = {
                    urlField = it
                    viewModel.clearMessage()
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Backend address") },
                colors = fieldColors()
            )
            Row(
                modifier = Modifier.padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { viewModel.saveBaseUrl(urlField) },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandGreen)
                ) {
                    Text("Save", color = Color(0xFF09090B))
                }
                OutlinedButton(onClick = { viewModel.resetBaseUrl() }) {
                    Text("Use default", color = TextPrimary)
                }
            }
            message?.let {
                Text(
                    text = it,
                    style = TextStyle(color = TextSecondary, fontSize = 12.sp),
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            Text(
                text = "HTTPS only. The home screen widgets use this address too.",
                style = TextStyle(color = TextMuted, fontSize = 11.sp),
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        SectionTitle("Connection", topPadding = 20.dp)
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { viewModel.testConnection() }, enabled = !testing) {
                    Text("Test connection", color = TextPrimary)
                }
                if (testing) {
                    CircularProgressIndicator(
                        modifier = Modifier.padding(start = 12.dp).size(20.dp),
                        color = BrandGreen,
                        strokeWidth = 2.dp
                    )
                }
            }
            testResult?.let {
                Text(
                    text = it,
                    style = TextStyle(color = TextSecondary, fontSize = 12.sp),
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }

        SectionTitle("Account", topPadding = 20.dp)
        SectionCard {
            OutlinedButton(onClick = { viewModel.signOut() }) {
                Text("Sign out", color = Color(0xFFEF4444))
            }
        }

        SectionTitle("Reminders", topPadding = 20.dp)
        SectionCard {
            // Channel toggles
            ChannelToggleRow(
                label = "Prayers",
                enabled = channelSettings.prayersEnabled,
                onChange = { viewModel.setChannelEnabled(ReminderChannel.PRAYERS, it) }
            )
            ChannelToggleRow(
                label = "Tasks",
                enabled = channelSettings.tasksEnabled,
                onChange = { viewModel.setChannelEnabled(ReminderChannel.TASKS, it) }
            )
            ChannelToggleRow(
                label = "Commitments",
                enabled = channelSettings.commitmentsEnabled,
                onChange = { viewModel.setChannelEnabled(ReminderChannel.COMMITMENTS, it) }
            )

            // Test notification buttons
            Row(
                modifier = Modifier.padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { viewModel.sendTestNotification(ReminderChannel.PRAYERS) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Test Prayer", color = TextPrimary)
                }
                OutlinedButton(
                    onClick = { viewModel.sendTestNotification(ReminderChannel.TASKS) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Test Task", color = TextPrimary)
                }
                OutlinedButton(
                    onClick = { viewModel.sendTestNotification(ReminderChannel.COMMITMENTS) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Test Commitment", color = TextPrimary)
                }
            }

            // Custom sound status
            Text(
                text = "Custom sounds: ${if (customSoundStatus.prayersCustom) "Prayer chime active" else "Prayer using system default"} | ${if (customSoundStatus.tasksCustom) "Task chime active" else "Task using system default"} | ${if (customSoundStatus.commitmentsCustom) "Commitment chime active" else "Commitment using system default"}",
                style = TextStyle(color = TextMuted, fontSize = 11.sp),
                modifier = Modifier.padding(top = 12.dp)
            )
        }

        SectionTitle("System Permissions", topPadding = 20.dp)
        SectionCard {
            PermissionStatusRow(
                label = "Notifications",
                granted = notificationPermissionGranted,
                onFix = { viewModel.openNotificationSettings() },
                fixLabel = "Open settings"
            )
            PermissionStatusRow(
                label = "Exact alarms",
                granted = exactAlarmsAllowed,
                onFix = { viewModel.openExactAlarmSettings() },
                fixLabel = "Allow exact alarms"
            )
            PermissionStatusRow(
                label = "Battery optimization",
                granted = batteryOptimizationIgnored,
                onFix = { viewModel.openBatteryOptimizationSettings() },
                fixLabel = "Set to Unrestricted"
            )
        }

        SectionTitle("OPPO / ColorOS", topPadding = 20.dp)
        SectionCard {
            Text(
                text = "On OPPO/ColorOS devices, enable Auto-start and set Battery usage to Unrestricted for this app so background refreshes and alarms are not killed.",
                style = TextStyle(color = TextSecondary, fontSize = 12.sp)
            )
        }

        if (BuildConfig.DEBUG) {
            SectionTitle("Debug", topPadding = 20.dp)
            SectionCard {
                OutlinedButton(onClick = { viewModel.simulateExpiredToken() }) {
                    Text("Simulate expired token", color = TextPrimary)
                }
                Text(
                    text = "Swaps the stored token for an invalid one. Then tap Test connection: " +
                        "you should see the sign-in refresh and then a successful connection.",
                    style = TextStyle(color = TextMuted, fontSize = 11.sp),
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }

        SectionTitle("About", topPadding = 20.dp)
        SectionCard {
            Text(
                text = "Kernel ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                style = TextStyle(color = TextPrimary, fontSize = 13.sp)
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String, topPadding: Dp = 0.dp) {
    Text(
        text = text,
        style = TextStyle(color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold),
        modifier = Modifier.padding(top = topPadding, bottom = 8.dp)
    )
}

@Composable
private fun SectionCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Card, RoundedCornerShape(16.dp))
            .padding(16.dp)
    ) {
        content()
    }
}

@Composable
private fun ChannelToggleRow(
    label: String,
    enabled: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = TextStyle(color = TextPrimary, fontSize = 14.sp))
        Switch(
            checked = enabled,
            onCheckedChange = onChange,
            colors = androidx.compose.material3.SwitchDefaults.colors(
                checkedThumbColor = BrandGreen,
                checkedTrackColor = BrandGreen.copy(alpha = 0.3f),
                uncheckedThumbColor = TextMuted,
                uncheckedTrackColor = TextMuted.copy(alpha = 0.3f)
            )
        )
    }
}

@Composable
private fun PermissionStatusRow(
    label: String,
    granted: Boolean,
    onFix: () -> Unit,
    fixLabel: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.layout.Box(
                modifier = Modifier.size(12.dp)
                    .background(
                        if (granted) BrandGreen else Color(0xFFEF4444),
                        RoundedCornerShape(6.dp)
                    )
            )
            androidx.compose.foundation.layout.Spacer(modifier = Modifier.padding(start = 8.dp))
            Text(text = label, style = TextStyle(color = TextPrimary, fontSize = 14.sp))
        }
        if (!granted) {
            OutlinedButton(onClick = onFix) {
                Text(fixLabel, color = TextPrimary)
            }
        } else {
            Text(text = "Granted", style = TextStyle(color = BrandGreen, fontSize = 12.sp))
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedBorderColor = BrandGreen,
    unfocusedBorderColor = TextMuted,
    focusedLabelColor = BrandGreen,
    unfocusedLabelColor = TextMuted
)
