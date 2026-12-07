package com.rm.kernel.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rm.kernel.auth.AuthResult
import com.rm.kernel.auth.SessionManager
import com.rm.kernel.auth.SignedOutReason
import com.rm.kernel.ui.theme.Background
import com.rm.kernel.ui.theme.BrandGreen
import com.rm.kernel.ui.theme.TextMuted
import com.rm.kernel.ui.theme.TextPrimary
import kotlinx.coroutines.launch

@Composable
fun SignInScreen(reason: SignedOutReason) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val subtitle = when (reason) {
        SignedOutReason.SessionExpired -> "Your session expired. Sign in again to continue."
        SignedOutReason.UserSignedOut -> "You are signed out."
        SignedOutReason.NeverSignedIn -> "Sign in to sync your data."
    }

    Surface(color = Background, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Kernel",
                style = TextStyle(color = TextPrimary, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            )
            Text(
                text = subtitle,
                style = TextStyle(color = TextMuted, fontSize = 14.sp, textAlign = TextAlign.Center),
                modifier = Modifier.padding(top = 8.dp, bottom = 32.dp)
            )

            if (isLoading) {
                CircularProgressIndicator(color = BrandGreen)
            } else {
                Button(
                    onClick = {
                        val activity = context.findActivity()
                        if (activity == null) {
                            errorMessage = "Cannot start sign-in from here"
                        } else {
                            errorMessage = null
                            isLoading = true
                            scope.launch {
                                // Interactive: shows the account picker, because
                                // the user explicitly tapped "sign in".
                                when (val result = SessionManager.signInInteractive(activity)) {
                                    is AuthResult.Success -> Unit // state flips; AppRoot swaps screens
                                    is AuthResult.NoCredential -> errorMessage = "No Google account found on this device"
                                    is AuthResult.Failure -> errorMessage = result.message
                                }
                                isLoading = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandGreen)
                ) {
                    Text("Continue with Google", color = Color(0xFF09090B))
                }
            }

            errorMessage?.let { message ->
                Text(
                    text = message,
                    style = TextStyle(color = Color(0xFFEF4444), fontSize = 12.sp, textAlign = TextAlign.Center),
                    modifier = Modifier.padding(top = 16.dp)
                )
            }
        }
    }
}
