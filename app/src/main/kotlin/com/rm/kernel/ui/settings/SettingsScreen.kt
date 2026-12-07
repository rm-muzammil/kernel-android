package com.rm.kernel.ui.settings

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
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedBorderColor = BrandGreen,
    unfocusedBorderColor = TextMuted,
    focusedLabelColor = BrandGreen,
    unfocusedLabelColor = TextMuted
)
