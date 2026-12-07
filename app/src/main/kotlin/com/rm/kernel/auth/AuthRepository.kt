package com.rm.kernel.auth

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.rm.kernel.AppContext
import com.rm.kernel.BuildConfig
import com.rm.kernel.data.ApiClient
import com.rm.kernel.data.ApiJson
import com.rm.kernel.data.MobileAuthResponse
import com.rm.kernel.data.NetResult
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

sealed class AuthResult {
    data object Success : AuthResult()
    data object NoCredential : AuthResult()
    data class Failure(val message: String) : AuthResult()
}

/**
 * Google sign-in through Credential Manager, then the exchange of the Google
 * ID token for the app JWT at POST /api/mobile-auth.
 *
 * The ID token is requested with the WEB client ID (BuildConfig), not the
 * Android client ID: Credential Manager always wants the server's client ID
 * as the audience, and the backend checks `aud` against it.
 */
object AuthRepository {

    /**
     * @param filterByAuthorizedAccounts true for the silent attempt (only
     * accounts that already signed in to this app, auto-selected when there
     * is exactly one, so normally no UI); false for the interactive account
     * picker.
     *
     * Pass an Activity as [context]: if Google does need to show UI, a plain
     * application context cannot host it.
     */
    suspend fun signIn(context: Context, filterByAuthorizedAccounts: Boolean): AuthResult {
        val idToken = try {
            fetchGoogleIdToken(context, filterByAuthorizedAccounts)
        } catch (e: NoCredentialException) {
            return AuthResult.NoCredential
        } catch (e: GetCredentialCancellationException) {
            return AuthResult.Failure("Sign-in was cancelled")
        } catch (e: GetCredentialException) {
            return AuthResult.Failure(failureText("Google sign-in failed", e.message))
        } ?: return AuthResult.Failure("Google did not return an ID token")

        return exchange(idToken)
    }

    /** Best effort: tells Credential Manager to forget the signed-in state so it doesn't auto-select again. */
    suspend fun clearCredentialState() {
        try {
            CredentialManager.create(AppContext.instance)
                .clearCredentialState(ClearCredentialStateRequest())
        } catch (e: Exception) {
            // Signing out locally already worked; this is only a courtesy.
        }
    }

    private suspend fun exchange(idToken: String): AuthResult {
        val body = buildJsonObject { put("idToken", idToken) }.toString()
        return when (val result = ApiClient.post("/mobile-auth", body)) {
            is NetResult.Success -> {
                val parsed = try {
                    ApiJson.decodeFromString(MobileAuthResponse.serializer(), result.value)
                } catch (e: Exception) {
                    null
                }
                when {
                    parsed == null || parsed.token.isBlank() ->
                        AuthResult.Failure(failureText("The server sent an unexpected sign-in response", null))
                    !TokenManager.saveToken(parsed.token) ->
                        AuthResult.Failure("Could not store the session securely on this device")
                    else -> AuthResult.Success
                }
            }
            NetResult.Unauthorized ->
                AuthResult.Failure(failureText("The server rejected the sign-in", "HTTP 401"))
            is NetResult.HttpError ->
                AuthResult.Failure(failureText("The server could not sign you in", "HTTP ${result.code}: ${result.message.orEmpty()}"))
            is NetResult.Conflict, is NetResult.ServiceUnavailable ->
                AuthResult.Failure(failureText("The server could not sign you in", "HTTP 409/503"))
            is NetResult.NetworkError ->
                AuthResult.Failure("No connection to the server")
        }
    }

    private suspend fun fetchGoogleIdToken(context: Context, filterByAuthorizedAccounts: Boolean): String? {
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(filterByAuthorizedAccounts)
            .setServerClientId(BuildConfig.GOOGLE_WEB_CLIENT_ID)
            .setAutoSelectEnabled(filterByAuthorizedAccounts)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        val result = CredentialManager.create(context).getCredential(context, request)

        val credential = result.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            return try {
                GoogleIdTokenCredential.createFrom(credential.data).idToken
            } catch (e: GoogleIdTokenParsingException) {
                null
            }
        }
        return null
    }

    /** Technical detail (status codes, server messages) is shown in debug builds only. */
    private fun failureText(summary: String, detail: String?): String =
        if (BuildConfig.DEBUG && !detail.isNullOrBlank()) "$summary ($detail)" else summary
}
