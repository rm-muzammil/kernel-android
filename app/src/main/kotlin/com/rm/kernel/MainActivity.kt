package com.rm.kernel

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.rm.kernel.reminders.NotificationChannels
import com.rm.kernel.reminders.ReminderNotifier
import com.rm.kernel.ui.AppRoot
import com.rm.kernel.ui.theme.KernelTheme

/**
 * The single activity. Everything visible is composed from [AppRoot], which
 * switches between the sign-in screen and the signed-in app based on
 * SessionManager's state.
 */
class MainActivity : ComponentActivity() {

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        NotificationChannels.ensureChannels(this)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        // Handle "Open" action from notification
        handleOpenUrlIntent(intent)

        setContent {
            KernelTheme {
                AppRoot()
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOpenUrlIntent(intent)
    }

    private fun handleOpenUrlIntent(intent: android.content.Intent?) {
        intent?.let { ReminderNotifier.handleOpenUrlIntent(this, it) }
    }
}
