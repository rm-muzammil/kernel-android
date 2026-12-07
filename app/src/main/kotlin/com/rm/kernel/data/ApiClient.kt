package com.rm.kernel.data

import com.rm.kernel.auth.SessionManager
import com.rm.kernel.auth.TokenManager
import com.rm.kernel.config.BaseUrlProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Authenticator
import okhttp3.ConnectionSpec
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * JSON settings used everywhere. Unknown fields are ignored, and a null or
 * wrong-typed value for a field that has a default falls back to that
 * default, so server additions and gaps never crash the app.
 */
val ApiJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
}

/** The outcome of one request. The body is returned raw; callers decode it with [ApiJson]. */
sealed class NetResult<out T> {
    data class Success<T>(val value: T, val code: Int) : NetResult<T>()

    /** 401. The session manager has already been notified. */
    data object Unauthorized : NetResult<Nothing>()

    /** 409, for example an action on a locked schedule item. */
    data class Conflict(val message: String?, val body: String = "") : NetResult<Nothing>()

    /** 503, for example schedule generation unavailable. */
    data class ServiceUnavailable(val message: String?, val body: String = "") : NetResult<Nothing>()

    data class HttpError(val code: Int, val message: String?, val body: String = "") : NetResult<Nothing>()
    data class NetworkError(val message: String?) : NetResult<Nothing>()
}

/**
 * The one OkHttp client for the whole app (screens and widgets).
 *
 * - HTTPS only: the connection spec list has no cleartext entry, so any
 *   http:// URL fails outright.
 * - Every request except the sign-in exchange carries
 *   `Authorization: Bearer <token>` when a token is stored.
 * - On a 401 for a request that carried a token, the token is cleared and
 *   SessionManager starts a silent re-auth. See SessionManager for why that
 *   work happens there and not inside this callback.
 *
 * Nothing in here logs tokens, headers or bodies.
 */
object ApiClient {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun Request.isAuthExchange(): Boolean = url.encodedPath.endsWith("/api/mobile-auth")

    private val tokenInterceptor = Interceptor { chain ->
        val original = chain.request()
        if (original.isAuthExchange()) {
            // The sign-in call has no session yet; never attach an old token.
            return@Interceptor chain.proceed(original)
        }
        val token = TokenManager.getTokenBlocking()
        val request = if (token != null) {
            original.newBuilder().header("Authorization", "Bearer $token").build()
        } else {
            original
        }
        chain.proceed(request)
    }

    private val tokenAuthenticator = Authenticator { _, response ->
        // One attempt per request chain.
        if (response.priorResponse != null) return@Authenticator null

        val request = response.request
        if (request.isAuthExchange()) return@Authenticator null // a 401 here is a failed sign-in, not an expired session

        val sentToken = request.header("Authorization")?.removePrefix("Bearer ")
            ?: return@Authenticator null // no token was sent, so nothing expired

        val currentToken = TokenManager.getTokenBlocking()
        if (currentToken != null && currentToken != sentToken) {
            // Another request already refreshed the session while this one was
            // in flight: retry once with the new token.
            return@Authenticator request.newBuilder()
                .header("Authorization", "Bearer $currentToken")
                .build()
        }

        // The token we sent was rejected. Clear it (only if it is still the
        // one we sent) and hand over to the session manager.
        if (TokenManager.clearIfMatchesBlocking(sentToken)) {
            SessionManager.onUnauthorized()
        }
        null
    }

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS, ConnectionSpec.COMPATIBLE_TLS))
        .addInterceptor(tokenInterceptor)
        .authenticator(tokenAuthenticator)
        .build()

    /** [path] is relative to "<base>/api", for example "/life-score". */
    suspend fun get(path: String): NetResult<String> =
        execute(path, null) { it.get() }

    /** [readTimeoutSeconds] overrides the default for slow endpoints such as schedule generation. */
    suspend fun post(path: String, jsonBody: String, readTimeoutSeconds: Long? = null): NetResult<String> =
        execute(path, readTimeoutSeconds) { it.post(jsonBody.toRequestBody(jsonMediaType)) }

    suspend fun patch(path: String, jsonBody: String): NetResult<String> =
        execute(path, null) { it.patch(jsonBody.toRequestBody(jsonMediaType)) }

    private suspend fun execute(
        path: String,
        readTimeoutSeconds: Long?,
        configure: (Request.Builder) -> Request.Builder
    ): NetResult<String> = withContext(Dispatchers.IO) {
        try {
            val request = configure(Request.Builder().url(BaseUrlProvider.current() + "/api" + path)).build()
            // newBuilder() shares the connection pool, interceptor and authenticator.
            val callClient = if (readTimeoutSeconds != null) {
                client.newBuilder().readTimeout(readTimeoutSeconds, TimeUnit.SECONDS).build()
            } else {
                client
            }
            callClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                when {
                    response.isSuccessful -> NetResult.Success(body, response.code)
                    response.code == 401 -> NetResult.Unauthorized
                    response.code == 409 -> NetResult.Conflict(errorMessage(body), body)
                    response.code == 503 -> NetResult.ServiceUnavailable(errorMessage(body), body)
                    else -> NetResult.HttpError(response.code, errorMessage(body), body)
                }
            }
        } catch (e: IOException) {
            NetResult.NetworkError(e.message)
        } catch (e: IllegalArgumentException) {
            NetResult.NetworkError("Invalid server address")
        }
    }

    /** Pulls the server's `{"error": "..."}` text out of an error body, if there is one. */
    private fun errorMessage(body: String): String? = try {
        ApiJson.parseToJsonElement(body).jsonObject["error"]?.jsonPrimitive?.contentOrNull
    } catch (e: Exception) {
        null
    }
}
