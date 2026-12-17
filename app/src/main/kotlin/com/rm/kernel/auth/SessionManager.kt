package com.rm.kernel.auth

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.rm.kernel.data.NetResult
import com.rm.kernel.data.dashboard.DashboardCache
import com.rm.kernel.data.dashboard.GuidanceRepository
import com.rm.kernel.data.dashboard.ScoresRepository
import com.rm.kernel.data.dashboard.StreakRepository
import com.rm.kernel.data.schedule.ScheduleCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.lang.ref.WeakReference

sealed interface SessionState {
    /** Deciding at launch whether there is a usable session. */
    data object Loading : SessionState

    data object SignedIn : SessionState

    /** The server rejected the token; a silent re-auth is running or waiting for the app to be visible. */
    data object Reauthenticating : SessionState

    data class SignedOut(val reason: SignedOutReason) : SessionState
}

enum class SignedOutReason { NeverSignedIn, UserSignedOut, SessionExpired }

/**
 * Owns the sign-in state for the whole app.
 *
 * Why re-auth is not done inside OkHttp's Authenticator: that callback runs
 * on a background thread with no Activity, while Credential Manager is
 * suspend-based and may need an Activity to show UI. So the Authenticator
 * only calls [onUnauthorized] (synchronously flipping the state), and this
 * object does the actual silent sign-in using the Activity that is currently
 * on screen. If a 401 happens while the app is in the background (for
 * example during a widget refresh), the re-auth waits until the app is next
 * opened.
 *
 * Screens that call the API should wrap calls in [withReauthRetry].
 */
object SessionManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val reauthMutex = Mutex()

    private val _state = MutableStateFlow<SessionState>(SessionState.Loading)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    @Volatile
    private var foregroundActivity: WeakReference<Activity>? = null

    @Volatile
    private var reauthWaitingForForeground = false

    /** Call once from Application.onCreate. */
    fun init(application: Application) {
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                foregroundActivity = WeakReference(activity)
                if (reauthWaitingForForeground) {
                    scope.launch { runReauth(activity) }
                }
            }

            override fun onActivityPaused(activity: Activity) {
                if (foregroundActivity?.get() === activity) foregroundActivity = null
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityStarted(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }

    /**
     * Decides the initial state. Safe to call again after a configuration
     * change: it does nothing once the state has left Loading.
     */
    suspend fun start(activity: Activity) {
        if (_state.value !is SessionState.Loading) return
        TokenManager.ensureLoaded()
        when {
            TokenManager.getTokenSync() != null ->
                _state.value = SessionState.SignedIn

            TokenManager.isUserSignedOut() ->
                _state.value = SessionState.SignedOut(SignedOutReason.UserSignedOut)

            else -> {
                // No token but the user never signed out: try a silent sign-in
                // (for example after a background 401 cleared the token).
                val result = withContext(Dispatchers.Main) {
                    AuthRepository.signIn(activity, filterByAuthorizedAccounts = true)
                }
                _state.value = if (result is AuthResult.Success) {
                    SessionState.SignedIn
                } else {
                    SessionState.SignedOut(SignedOutReason.NeverSignedIn)
                }
            }
        }
    }

    suspend fun signInInteractive(activity: Activity): AuthResult {
        val result = withContext(Dispatchers.Main) {
            AuthRepository.signIn(activity, filterByAuthorizedAccounts = false)
        }
        if (result is AuthResult.Success) {
            TokenManager.setUserSignedOut(false)
            _state.value = SessionState.SignedIn
        }
        return result
    }

    suspend fun signOut() {
        TokenManager.setUserSignedOut(true)
        TokenManager.clearToken()
        AuthRepository.clearCredentialState()
        // Do not leave the previous account's data on the device or in memory.
        ScheduleCache.clear()
        DashboardCache.clear()
        ScoresRepository.reset()
        GuidanceRepository.reset()
        StreakRepository.reset()
        _state.value = SessionState.SignedOut(SignedOutReason.UserSignedOut)
    }

    /**
     * Called by the OkHttp Authenticator, on a network thread, after it has
     * cleared a token the server rejected. Flipping the state here (not on a
     * later coroutine) guarantees that by the time the failed call returns to
     * its caller, [awaitReauthOutcome] already sees Reauthenticating.
     */
    fun onUnauthorized() {
        if (_state.compareAndSet(SessionState.SignedIn, SessionState.Reauthenticating)) {
            val activity = foregroundActivity?.get()
            if (activity != null) {
                scope.launch { runReauth(activity) }
            } else {
                reauthWaitingForForeground = true
            }
        }
    }

    private suspend fun runReauth(activity: Activity) {
        reauthMutex.withLock {
            if (_state.value !is SessionState.Reauthenticating) return
            reauthWaitingForForeground = false
            val result = withContext(Dispatchers.Main) {
                AuthRepository.signIn(activity, filterByAuthorizedAccounts = true)
            }
            _state.value = if (result is AuthResult.Success) {
                SessionState.SignedIn
            } else {
                SessionState.SignedOut(SignedOutReason.SessionExpired)
            }
        }
    }

    /**
     * Suspends until a re-auth that is in progress finishes.
     * @return true if there is a signed-in session with a token afterwards.
     */
    suspend fun awaitReauthOutcome(timeoutMillis: Long = 20_000): Boolean =
        withTimeoutOrNull(timeoutMillis) {
            // The token check covers a tiny window where one thread has cleared
            // the token but has not yet flipped the state.
            state.first { s ->
                s is SessionState.SignedOut ||
                    (s is SessionState.SignedIn && TokenManager.getTokenSync() != null)
            }
            state.value is SessionState.SignedIn
        } ?: false

    /**
     * Runs [call]; if the server answers 401, waits for the silent re-auth
     * and retries exactly once. Any other result is returned unchanged.
     */
    suspend fun <T> withReauthRetry(call: suspend () -> NetResult<T>): NetResult<T> {
        val first = call()
        if (first !is NetResult.Unauthorized) return first
        return if (awaitReauthOutcome()) call() else first
    }
}
