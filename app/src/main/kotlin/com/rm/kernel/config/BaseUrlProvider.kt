package com.rm.kernel.config

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.rm.kernel.AppContext
import com.rm.kernel.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private val Context.settingsDataStore by preferencesDataStore(name = "kernel_settings")

/**
 * The backend address, shared by the app screens and the home screen widgets.
 *
 * Stored as a root URL ("https://host", no trailing slash, no "/api"); the
 * "/api" prefix is added by ApiClient. Network threads read it through
 * [current], which is synchronous (they cannot suspend); the Settings screen
 * observes [flow].
 */
object BaseUrlProvider {

    private val KEY_BASE_URL = stringPreferencesKey("base_url")

    private val loadMutex = Mutex()

    @Volatile
    private var loaded = false

    @Volatile
    private var cached: String = BuildConfig.DEFAULT_BASE_URL

    val default: String get() = BuildConfig.DEFAULT_BASE_URL

    suspend fun ensureLoaded() {
        if (loaded) return
        loadMutex.withLock {
            if (loaded) return
            val prefs = try {
                AppContext.instance.settingsDataStore.data.first()
            } catch (e: Exception) {
                emptyPreferences() // unreadable file: fall back to the default
            }
            cached = prefs[KEY_BASE_URL]?.takeIf { normalize(it) != null } ?: default
            loaded = true
        }
    }

    /** Synchronous read for OkHttp / worker threads. Never call this from the main thread before warm-up. */
    fun current(): String {
        if (!loaded) runBlocking { ensureLoaded() }
        return cached
    }

    fun flow(): Flow<String> = AppContext.instance.settingsDataStore.data.map { prefs ->
        prefs[KEY_BASE_URL]?.takeIf { normalize(it) != null } ?: default
    }

    /** @return false if [input] is not an acceptable base URL (nothing is saved in that case). */
    suspend fun set(input: String): Boolean {
        val normalized = normalize(input) ?: return false
        ensureLoaded()
        AppContext.instance.settingsDataStore.edit { it[KEY_BASE_URL] = normalized }
        cached = normalized
        return true
    }

    suspend fun reset() {
        ensureLoaded()
        AppContext.instance.settingsDataStore.edit { it.remove(KEY_BASE_URL) }
        cached = default
    }

    /**
     * Accepts "https://host" optionally followed by "/" or "/api" and returns
     * "https://host". Returns null for anything else: plain http (HTTPS only),
     * paths, queries, fragments, credentials, or unparseable input.
     */
    fun normalize(input: String): String? {
        var text = input.trim().trimEnd('/')
        if (text.endsWith("/api", ignoreCase = true)) text = text.dropLast(4).trimEnd('/')
        val url = text.toHttpUrlOrNull() ?: return null
        if (url.scheme != "https") return null
        if (url.encodedPath != "/" || url.query != null || url.fragment != null) return null
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) return null
        return url.toString().trimEnd('/')
    }
}
