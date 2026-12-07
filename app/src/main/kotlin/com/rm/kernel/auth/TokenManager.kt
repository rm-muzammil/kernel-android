package com.rm.kernel.auth

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.rm.kernel.AppContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Context.authDataStore by preferencesDataStore(name = "kernel_auth")

/**
 * Holds the app JWT returned by POST /api/mobile-auth.
 *
 * On disk the token is only ever stored as ciphertext (see SecureTokenStore;
 * the key lives in the Android Keystore). In memory, a plain `@Volatile`
 * copy is what network threads read, because OkHttp interceptors run
 * synchronously and cannot suspend.
 *
 * Network threads call [getTokenBlocking], which loads from disk on first
 * use, so the very first request after a cold start (for example a widget
 * refresh in a fresh process) still carries the token.
 */
object TokenManager {

    private val KEY_TOKEN_ENCRYPTED = stringPreferencesKey("jwt_enc")

    // Plaintext token written by builds from before encrypted storage existed.
    private val KEY_TOKEN_LEGACY = stringPreferencesKey("jwt")

    // Set when the user taps "Sign out", so the app does not silently sign
    // them straight back in on the next launch.
    private val KEY_USER_SIGNED_OUT = booleanPreferencesKey("user_signed_out")

    private val loadMutex = Mutex()
    private val store: SecureTokenStore by lazy { SecureTokenStore(AppContext.instance) }

    @Volatile
    private var loaded = false

    @Volatile
    private var cachedToken: String? = null

    @Volatile
    private var userSignedOut = false

    suspend fun ensureLoaded() {
        if (loaded) return
        loadMutex.withLock {
            if (loaded) return
            val dataStore = AppContext.instance.authDataStore
            val prefs = try {
                dataStore.data.first()
            } catch (e: Exception) {
                emptyPreferences() // unreadable file: behave as signed out
            }

            userSignedOut = prefs[KEY_USER_SIGNED_OUT] ?: false

            val storedCipher = prefs[KEY_TOKEN_ENCRYPTED]
            var token: String? = storedCipher?.let { store.decrypt(it) }

            val legacy = prefs[KEY_TOKEN_LEGACY]
            if (token == null && legacy != null) {
                // One-time migration: encrypt the old plaintext token. If
                // encryption is unavailable the token is dropped (the user
                // signs in again) rather than kept in plaintext.
                val cipher = store.encrypt(legacy)
                if (cipher != null) token = legacy
                dataStore.edit {
                    it.remove(KEY_TOKEN_LEGACY)
                    if (cipher != null) it[KEY_TOKEN_ENCRYPTED] = cipher
                }
            } else if (legacy != null) {
                dataStore.edit { it.remove(KEY_TOKEN_LEGACY) }
            }

            if (storedCipher != null && token == null) {
                // Ciphertext we can no longer decrypt (key lost): discard it.
                dataStore.edit { it.remove(KEY_TOKEN_ENCRYPTED) }
            }

            cachedToken = token
            loaded = true
        }
    }

    /** Memory-only read. May be null before [ensureLoaded] has run. */
    fun getTokenSync(): String? = cachedToken

    /** For OkHttp and worker threads only: loads from disk if needed, so it can block briefly once. */
    fun getTokenBlocking(): String? {
        if (!loaded) runBlocking { ensureLoaded() }
        return cachedToken
    }

    fun isUserSignedOut(): Boolean = userSignedOut

    /** @return false if the token could not be encrypted, in which case nothing was stored. */
    suspend fun saveToken(token: String): Boolean {
        ensureLoaded()
        val cipher = store.encrypt(token) ?: return false
        AppContext.instance.authDataStore.edit {
            it[KEY_TOKEN_ENCRYPTED] = cipher
            it.remove(KEY_TOKEN_LEGACY)
        }
        cachedToken = token
        return true
    }

    suspend fun clearToken() {
        ensureLoaded()
        cachedToken = null
        AppContext.instance.authDataStore.edit {
            it.remove(KEY_TOKEN_ENCRYPTED)
            it.remove(KEY_TOKEN_LEGACY)
        }
    }

    /**
     * Clears the token only if it is still [sent]. Used by the 401 handler so
     * that a slow failing request carrying an old token cannot wipe a fresh
     * token another request has just obtained.
     */
    fun clearIfMatchesBlocking(sent: String): Boolean = runBlocking {
        ensureLoaded()
        val shouldClear = synchronized(this@TokenManager) {
            if (cachedToken == sent) {
                cachedToken = null
                true
            } else {
                false
            }
        }
        if (shouldClear) {
            AppContext.instance.authDataStore.edit {
                it.remove(KEY_TOKEN_ENCRYPTED)
                it.remove(KEY_TOKEN_LEGACY)
            }
        }
        shouldClear
    }

    suspend fun setUserSignedOut(value: Boolean) {
        ensureLoaded()
        userSignedOut = value
        AppContext.instance.authDataStore.edit { it[KEY_USER_SIGNED_OUT] = value }
    }
}
