package com.rm.kernel

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.rm.kernel.ui.AppRoot
import com.rm.kernel.ui.theme.KernelTheme

/**
 * The single activity. Everything visible is composed from [AppRoot], which
 * switches between the sign-in screen and the signed-in app based on
 * SessionManager's state.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            KernelTheme {
                AppRoot()
            }
        }
    }
}
