package com.rm.kernel.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class Province(
    val id: String = "",
    val name: String = "",
    val slug: String = "",
    val weight: Double = 0.0,
    val cachedScore: Double? = null,
    val streak: Int = 0,
    val todayDone: Boolean = false,
    val stale: Boolean = false,
    // Kept as a raw JsonElement (rather than Map<String, Any?>) because
    // kotlinx.serialization can't decode a truly dynamic Any? map. See
    // FaithDetails.kt for how the faith-specific fields are pulled out of this.
    val cachedDetails: JsonElement? = null
)

/**
 * Fallback shape in case GET /api/provinces returns an object wrapper
 * (e.g. { "provinces": [...] }) instead of a bare JSON array. KernelApi tries
 * the bare-array shape first and falls back to this.
 */
@Serializable
data class ProvincesResponse(
    val provinces: List<Province> = emptyList()
)

@Serializable
data class Dimension(
    val slug: String = "",
    val name: String = "",
    val weight: Double = 0.0,
    val score: Double? = null
)

@Serializable
data class LifeScoreResult(
    // Nullable so a missing field shows as "--" in the widgets instead of a
    // misleading 0 (or a decode failure that throws the whole response away).
    val lifeScore: Double? = null,
    val dimensions: List<Dimension> = emptyList()
) {
    fun faithScore(): Int? = dimensions
        .firstOrNull { it.slug.equals("faith", ignoreCase = true) }
        ?.score
        ?.takeIf { it.isFinite() }
        ?.toInt()
        ?.coerceIn(0, 100)
}

/** Response shape of POST /api/mobile-auth: { token, userId, expiresIn: "30d" }. */
@Serializable
data class MobileAuthResponse(
    // Defaults so an unexpected response decodes instead of throwing; callers
    // must treat a blank token as a failed sign-in.
    val token: String = "",
    val userId: String = "",
    val expiresIn: String = ""
)
