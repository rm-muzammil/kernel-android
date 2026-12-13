package com.rm.kernel

import android.app.Application
import com.rm.kernel.auth.SessionManager
import com.rm.kernel.auth.TokenManager
import com.rm.kernel.config.BaseUrlProvider
import com.rm.kernel.util.AppForeground
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Holds the application Context for plain `object` singletons (TokenManager,
 * BaseUrlProvider, AuthRepository) that need one but are not built with
 * dependency injection in this codebase.
 */
object AppContext {
    lateinit var instance: Application
        private set

    fun init(application: Application) {
        instance = application
    }
}

class KernelApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppContext.init(this)
        SessionManager.init(this)
        AppForeground.init(this)

        // Load the stored token and base URL from disk off the main thread so
        // that the first network request (including a widget refresh in a
        // fresh process) already has both.
        CoroutineScope(Dispatchers.IO).launch {
            TokenManager.ensureLoaded()
            BaseUrlProvider.ensureLoaded()
        }
    }
}
