package com.rm.kernel.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Persists the last successfully fetched raw JSON so widgets can render
 * something meaningful even when the device is offline.
 */
object WidgetCache {
    private const val PREFS_NAME = "kernel_widget_cache"
    private const val KEY_LIFE_SCORE_JSON = "life_score_json"
    private const val KEY_PROVINCES_JSON = "provinces_json"
    private const val KEY_LAST_UPDATED = "last_updated_millis"
    private const val KEY_LAST_SUCCESS = "last_success"

    private val json = Json { ignoreUnknownKeys = true }

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveSuccess(context: Context, lifeScoreJson: String?, provincesJson: String?) {
        prefs(context).edit {
            lifeScoreJson?.let { putString(KEY_LIFE_SCORE_JSON, it) }
            provincesJson?.let { putString(KEY_PROVINCES_JSON, it) }
            putLong(KEY_LAST_UPDATED, System.currentTimeMillis())
            putBoolean(KEY_LAST_SUCCESS, true)
        }
    }

    fun markFailure(context: Context) {
        prefs(context).edit { putBoolean(KEY_LAST_SUCCESS, false) }
    }

    fun getCachedLifeScore(context: Context): LifeScoreResult? {
        val raw = prefs(context).getString(KEY_LIFE_SCORE_JSON, null) ?: return null
        return runCatching { json.decodeFromString(LifeScoreResult.serializer(), raw) }.getOrNull()
    }

    fun getCachedProvinces(context: Context): List<Province>? {
        val raw = prefs(context).getString(KEY_PROVINCES_JSON, null) ?: return null
        return runCatching {
            json.decodeFromString(ListSerializer(Province.serializer()), raw)
        }.getOrElse {
            runCatching {
                json.decodeFromString(ProvincesResponse.serializer(), raw).provinces
            }.getOrNull()
        }
    }

    fun getLastUpdatedMillis(context: Context): Long =
        prefs(context).getLong(KEY_LAST_UPDATED, 0L)

    fun wasLastFetchSuccessful(context: Context): Boolean =
        prefs(context).getBoolean(KEY_LAST_SUCCESS, true)
}
