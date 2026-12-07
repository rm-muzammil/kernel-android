package com.rm.kernel.auth

import android.content.Context
import android.util.Base64
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import java.security.GeneralSecurityException

/**
 * Encrypts and decrypts the session token.
 *
 * Tink generates an AES-256-GCM keyset, encrypts that keyset with a master
 * key that lives in the Android Keystore (never leaves secure hardware where
 * the device has it), and keeps the wrapped keyset in a small private
 * SharedPreferences file. The token itself is stored by TokenManager as
 * base64 ciphertext in DataStore.
 *
 * Every failure path returns null instead of throwing. If the Keystore key is
 * ever lost or invalidated (rare; for example after a restore onto another
 * device), the stored token simply becomes unreadable, the user is treated as
 * signed out, and signing in again fixes it.
 */
class SecureTokenStore(private val context: Context) {

    private val aead: Aead? by lazy { createAead() }

    /** @return base64 ciphertext, or null if encryption is unavailable. */
    fun encrypt(plain: String): String? {
        val a = aead ?: return null
        return try {
            val cipherBytes = a.encrypt(plain.toByteArray(Charsets.UTF_8), ASSOCIATED_DATA)
            Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
        } catch (e: GeneralSecurityException) {
            null
        }
    }

    /** @return the plain token, or null if it cannot be decrypted (wrong key, corrupt, tampered). */
    fun decrypt(encoded: String): String? {
        val a = aead ?: return null
        return try {
            val cipherBytes = Base64.decode(encoded, Base64.NO_WRAP)
            String(a.decrypt(cipherBytes, ASSOCIATED_DATA), Charsets.UTF_8)
        } catch (e: GeneralSecurityException) {
            null
        } catch (e: IllegalArgumentException) {
            null // not valid base64
        }
    }

    private fun createAead(): Aead? {
        return try {
            buildAead()
        } catch (e: Exception) {
            // A broken keyset or an invalidated Keystore key: discard the old
            // keyset and start fresh once. Previously stored tokens become
            // unreadable, which just means signing in again.
            try {
                context.deleteSharedPreferences(KEYSET_PREFS)
                buildAead()
            } catch (e2: Exception) {
                null
            }
        }
    }

    private fun buildAead(): Aead {
        AeadConfig.register()
        val keysetHandle = AndroidKeysetManager.Builder()
            .withSharedPref(context, KEYSET_NAME, KEYSET_PREFS)
            .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
            .withMasterKeyUri(MASTER_KEY_URI)
            .build()
            .keysetHandle
        return keysetHandle.getPrimitive(RegistryConfiguration.get(), Aead::class.java)
    }

    private companion object {
        const val KEYSET_NAME = "kernel_token_keyset"
        const val KEYSET_PREFS = "kernel_token_keyset_prefs"
        const val MASTER_KEY_URI = "android-keystore://kernel_token_master_key"

        // Binds the ciphertext to its purpose, so a blob copied from elsewhere
        // in the app's storage cannot be decrypted as a token.
        val ASSOCIATED_DATA = "kernel-session-token-v1".toByteArray(Charsets.UTF_8)
    }
}
