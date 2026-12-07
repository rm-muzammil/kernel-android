package com.rm.kernel.data

import android.content.Context

data class WidgetData(
    val lifeScore: Double?,
    val dimensions: List<Dimension>,
    val provinces: List<Province>,
    val faith: FaithDetails,
    val lastUpdatedMillis: Long,
    val isOffline: Boolean
)

/**
 * Single source of truth for all four widgets. [refresh] is what each
 * widget's `provideGlance` calls: try the network, save on success, and
 * fall back to whatever's cached on failure — so every widget always has
 * something to show.
 */
object WidgetRepository {

    suspend fun refresh(context: Context): WidgetData {
        val result = KernelApi.fetchAll()

        if (result.isFullySuccessful) {
            WidgetCache.saveSuccess(context, result.rawLifeScoreJson, result.rawProvincesJson)
        } else {
            WidgetCache.markFailure(context)
        }

        val lifeScoreResult = result.lifeScore ?: WidgetCache.getCachedLifeScore(context)
        val provinces = result.provinces ?: WidgetCache.getCachedProvinces(context) ?: emptyList()
        val faithProvince = provinces.firstOrNull { it.slug.equals("faith", ignoreCase = true) }

        return WidgetData(
            lifeScore = lifeScoreResult?.lifeScore,
            dimensions = lifeScoreResult?.dimensions ?: emptyList(),
            provinces = provinces,
            faith = extractFaithDetails(faithProvince),
            lastUpdatedMillis = if (result.isFullySuccessful) {
                System.currentTimeMillis()
            } else {
                WidgetCache.getLastUpdatedMillis(context)
            },
            isOffline = !result.isFullySuccessful
        )
    }

    /** Cache-only read, used only if you need to render without triggering a network call. */
    fun getCached(context: Context): WidgetData {
        val lifeScoreResult = WidgetCache.getCachedLifeScore(context)
        val provinces = WidgetCache.getCachedProvinces(context) ?: emptyList()
        val faithProvince = provinces.firstOrNull { it.slug.equals("faith", ignoreCase = true) }

        return WidgetData(
            lifeScore = lifeScoreResult?.lifeScore,
            dimensions = lifeScoreResult?.dimensions ?: emptyList(),
            provinces = provinces,
            faith = extractFaithDetails(faithProvince),
            lastUpdatedMillis = WidgetCache.getLastUpdatedMillis(context),
            isOffline = !WidgetCache.wasLastFetchSuccessful(context)
        )
    }
}
