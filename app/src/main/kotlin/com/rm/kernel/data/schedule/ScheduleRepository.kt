package com.rm.kernel.data.schedule

import android.net.Uri
import com.rm.kernel.auth.SessionManager
import com.rm.kernel.data.ApiClient
import com.rm.kernel.data.NetResult
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

sealed class LoadResult {
    data class Fresh(val schedule: ScheduleResponse, val fetchedAtMillis: Long) : LoadResult()

    /** The network failed; this is the last saved schedule. [reason] is a short, user-facing explanation. */
    data class FromCache(val schedule: ScheduleResponse, val savedAtMillis: Long, val reason: String) : LoadResult()

    data class Failed(val reason: String) : LoadResult()
}

sealed class StatusResult {
    /**
     * [serverStatus] is the status the server reports for the item, when its reply included one.
     * [faithSync] is "ok", "failed" or "n/a" for a Faith-linked item.
     */
    data class Ok(val serverStatus: String?, val faithSync: String?) : StatusResult()

    /** 409: the item is not actionable. [message] is the server's own text. */
    data class Locked(val message: String?) : StatusResult()

    data class Failed(val message: String) : StatusResult()
}

enum class RegenMode { FullDay, FromNow }

sealed class GenerateOutcome {
    data class Done(val taskCount: Int?) : GenerateOutcome()
    data class NeedsConfirmation(val prompt: String) : GenerateOutcome()
    data class Failed(val message: String) : GenerateOutcome()
}

object ScheduleRepository {

    /** Fetches today's schedule; on any failure falls back to the saved copy. */
    suspend fun load(): LoadResult {
        val result = SessionManager.withReauthRetry { ApiClient.get("/scheduler/today") }

        if (result is NetResult.Success) {
            val parsed = parseSchedule(result.value)
            if (parsed != null) {
                val now = System.currentTimeMillis()
                ScheduleCache.write(parsed, now)
                return LoadResult.Fresh(parsed, now)
            }
        }

        val reason = when (result) {
            is NetResult.Success -> "The server sent a response the app could not read"
            NetResult.Unauthorized -> "Your session expired"
            is NetResult.NetworkError -> "No connection to the server"
            is NetResult.ServiceUnavailable -> "The server is unavailable"
            else -> "The server could not be reached"
        }
        val cached = ScheduleCache.read()
        return if (cached != null) {
            LoadResult.FromCache(cached.schedule, cached.savedAtMillis, reason)
        } else {
            LoadResult.Failed(reason)
        }
    }

    /**
     * Sets one item's status. Only the status is ever sent. The task id is
     * opaque and long, so it is URL-encoded and never parsed.
     */
    suspend fun setStatus(taskId: String, status: String): StatusResult {
        val body = buildJsonObject { put("status", status) }.toString()
        val path = "/scheduler/tasks/" + Uri.encode(taskId)
        val result = SessionManager.withReauthRetry { ApiClient.patch(path, body) }
        return when (result) {
            is NetResult.Success -> StatusResult.Ok(
                serverStatus = parseTaskFromPatch(result.value)?.status?.takeIf { it.isNotBlank() },
                faithSync = parseFaithSync(result.value)
            )
            is NetResult.Conflict -> StatusResult.Locked(result.message)
            NetResult.Unauthorized -> StatusResult.Failed("Your session expired. Sign in again.")
            is NetResult.NetworkError -> StatusResult.Failed("No connection. The change was not saved.")
            is NetResult.ServiceUnavailable -> StatusResult.Failed(result.message ?: "The server is unavailable.")
            is NetResult.HttpError -> StatusResult.Failed(result.message ?: "The server answered HTTP ${result.code}.")
        }
    }

    /**
     * Asks the server to build a schedule. If the server wants to replace an
     * AI-made schedule it answers `confirmationRequired`; the caller then
     * asks the user and calls again with [confirmedReplaceAi] = true.
     */
    suspend fun generate(mode: RegenMode, confirmedReplaceAi: Boolean): GenerateOutcome {
        val body = buildJsonObject {
            when (mode) {
                RegenMode.FullDay -> put("force", true)
                RegenMode.FromNow -> put("mode", "from-now")
            }
            if (confirmedReplaceAi) put("confirmedReplaceAi", true)
        }.toString()

        // AI generation can take far longer than a normal request.
        val result = SessionManager.withReauthRetry {
            ApiClient.post("/scheduler/generate", body, readTimeoutSeconds = 70)
        }

        return when (result) {
            is NetResult.Success ->
                parseConfirmationPrompt(result.value)?.let { GenerateOutcome.NeedsConfirmation(it) }
                    ?: GenerateOutcome.Done(parseTaskCount(result.value))
            // The confirmation request might come back with a non-2xx status; check the body first.
            is NetResult.Conflict ->
                parseConfirmationPrompt(result.body)?.let { GenerateOutcome.NeedsConfirmation(it) }
                    ?: GenerateOutcome.Failed(result.message ?: "The schedule could not be generated.")
            is NetResult.HttpError ->
                parseConfirmationPrompt(result.body)?.let { GenerateOutcome.NeedsConfirmation(it) }
                    ?: GenerateOutcome.Failed(result.message ?: "The server answered HTTP ${result.code}.")
            is NetResult.ServiceUnavailable ->
                GenerateOutcome.Failed(result.message ?: "Schedule generation is unavailable right now.")
            NetResult.Unauthorized -> GenerateOutcome.Failed("Your session expired. Sign in again.")
            is NetResult.NetworkError -> GenerateOutcome.Failed("No connection, or the server took too long to answer.")
        }
    }
}
