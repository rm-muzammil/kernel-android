package com.rm.kernel.data

import kotlinx.serialization.builtins.ListSerializer

/**
 * Read-only fetches used by the home screen widgets. All networking, auth
 * headers, the configurable base URL and 401 handling live in [ApiClient];
 * this object only knows which two endpoints the widgets need and how to
 * decode them. Its public surface (`fetchAll`, `ApiResult`) is unchanged, so
 * WidgetRepository did not need to change.
 */
object KernelApi {

    data class ApiResult(
        val lifeScore: LifeScoreResult?,
        val provinces: List<Province>?,
        val rawLifeScoreJson: String?,
        val rawProvincesJson: String?
    ) {
        val isFullySuccessful: Boolean get() = lifeScore != null && provinces != null
    }

    suspend fun fetchAll(): ApiResult {
        val lifeScoreJson = (ApiClient.get("/life-score") as? NetResult.Success)?.value
        val provincesJson = (ApiClient.get("/provinces") as? NetResult.Success)?.value

        val lifeScore = lifeScoreJson?.let {
            runCatching { ApiJson.decodeFromString(LifeScoreResult.serializer(), it) }.getOrNull()
        }
        val provinces = provincesJson?.let { parseProvinces(it) }

        return ApiResult(
            lifeScore = lifeScore,
            provinces = provinces,
            rawLifeScoreJson = lifeScoreJson,
            rawProvincesJson = provincesJson
        )
    }

    /** Handles either a bare JSON array or an object like { "provinces": [...] }. */
    internal fun parseProvinces(raw: String): List<Province>? {
        return runCatching {
            ApiJson.decodeFromString(ListSerializer(Province.serializer()), raw)
        }.getOrElse {
            runCatching {
                ApiJson.decodeFromString(ProvincesResponse.serializer(), raw).provinces
            }.getOrNull()
        }
    }
}
