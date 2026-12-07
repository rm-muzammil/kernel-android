package com.rm.kernel.auth

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * TokenAuthenticator runs on a background OkHttp thread with no Activity
 * context, so it can't directly launch Credential Manager's UI-capable,
 * suspend-based sign-in. Instead it clears the stored token and emits here;
 * the UI layer (which has both) observes this and reacts -- first trying a
 * silent re-auth, then falling back to the interactive sign-in screen.
 */
object AuthEvents {
    // extraBufferCapacity + tryEmit means the Authenticator's synchronous
    // callback never has to block waiting for a collector.
    private val _sessionExpired = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val sessionExpired: SharedFlow<Unit> = _sessionExpired.asSharedFlow()

    fun notifySessionExpired() {
        _sessionExpired.tryEmit(Unit)
    }
}
