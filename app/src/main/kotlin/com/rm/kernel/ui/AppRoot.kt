package com.rm.kernel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.rm.kernel.auth.SessionManager
import com.rm.kernel.auth.SessionState
import com.rm.kernel.ui.settings.SettingsScreen
import com.rm.kernel.ui.today.TodayScreen
import com.rm.kernel.ui.theme.Background
import com.rm.kernel.ui.theme.BrandGreen
import com.rm.kernel.ui.theme.Card
import com.rm.kernel.ui.theme.TextMuted
import com.rm.kernel.ui.theme.TextPrimary

@Composable
fun AppRoot() {
    val state by SessionManager.state.collectAsStateWithLifecycle()
    val activity = LocalContext.current.findActivity()

    // Decides the initial state once (and again after a configuration change
    // that interrupted it). Does nothing once the state has left Loading.
    LaunchedEffect(Unit) {
        if (activity != null) SessionManager.start(activity)
    }

    when (val s = state) {
        SessionState.Loading -> LoadingScreen()
        is SessionState.SignedOut -> SignInScreen(reason = s.reason)
        // One call site for both states, on purpose: separate branches would
        // make Compose discard the navigation state (and reset the selected
        // tab) every time a silent re-auth starts or finishes.
        SessionState.SignedIn, SessionState.Reauthenticating ->
            MainScaffold(reauthenticating = s is SessionState.Reauthenticating)
    }
}

@Composable
private fun LoadingScreen() {
    Surface(color = Background, modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = BrandGreen)
        }
    }
}

private enum class Tab(val route: String, val label: String, val glyph: String) {
    Today("today", "Today", "\uD83D\uDCC5"),
    Dashboard("dashboard", "Dashboard", "\uD83D\uDCCA"),
    Settings("settings", "Settings", "\u2699\uFE0F")
}

@Composable
private fun MainScaffold(reauthenticating: Boolean) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    Scaffold(
        containerColor = Background,
        bottomBar = {
            NavigationBar(containerColor = Card) {
                Tab.values().forEach { tab ->
                    NavigationBarItem(
                        selected = currentRoute == tab.route,
                        onClick = {
                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Text(tab.glyph) },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedTextColor = BrandGreen,
                            unselectedTextColor = TextMuted,
                            indicatorColor = Background
                        )
                    )
                }
            }
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            if (reauthenticating) ReauthBanner()
            NavHost(
                navController = navController,
                startDestination = Tab.Today.route,
                modifier = Modifier.fillMaxSize()
            ) {
                composable(Tab.Today.route) { TodayScreen() }
                composable(Tab.Dashboard.route) {
                    ComingSoon("Dashboard", "Life score, provinces and Faith guidance arrive in a later phase.")
                }
                composable(Tab.Settings.route) { SettingsScreen() }
            }
        }
    }
}

@Composable
private fun ReauthBanner() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Card)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "Refreshing your sign-in\u2026",
            style = TextStyle(color = TextPrimary, fontSize = 12.sp)
        )
    }
}

@Composable
private fun ComingSoon(title: String, detail: String) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = title, style = TextStyle(color = TextPrimary, fontSize = 22.sp))
        Text(
            text = detail,
            style = TextStyle(color = TextMuted, fontSize = 13.sp, textAlign = TextAlign.Center),
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}
