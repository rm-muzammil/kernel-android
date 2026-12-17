package com.rm.kernel.data.dashboard

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.rm.kernel.AppContext
import com.rm.kernel.widget.WidgetUpdater
import kotlinx.coroutines.flow.first

// A DataStore file name may only be used by ONE delegate in the whole app
// (two would crash at runtime), so this must not reuse "kernel_cache", which
// the schedule cache owns.
private val Context.dashboardDataStore by preferencesDataStore(name = "kernel_dashboard_cache")

/**
 * The last responses the Dashboard received, kept as the raw JSON the server
 * sent so they go through the same parsers on the way back in. Used to show
 * something while offline. Cleared on sign-out.
 */
object DashboardCache {

    private val KEY_LIFE_SCORE = stringPreferencesKey("life_score_json")
    private val KEY_PROVINCES = stringPreferencesKey("provinces_json")
    private val KEY_SCORES_AT = longPreferencesKey("scores_saved_at")
    private val KEY_GUIDANCE = stringPreferencesKey("guidance_json")
    private val KEY_GUIDANCE_AT = longPreferencesKey("guidance_saved_at")
    private val KEY_GUIDANCE_DAY = stringPreferencesKey("guidance_day")
    private val KEY_GUIDANCE_ATTEMPT_DAY = stringPreferencesKey("guidance_attempt_day")
    private val KEY_STREAK = stringPreferencesKey("streak_json")
    private val KEY_STREAK_AT = longPreferencesKey("streak_saved_at")

    data class Scores(
        val lifeScore: LifeScoreSummary?,
        val provinces: List<ProvinceSummary>,
        val savedAtMillis: Long
    )

    data class SavedGuidance(val guidance: Guidance, val savedAtMillis: Long, val day: String?)

    data class SavedStreak(val streak: PrayerStreak, val savedAtMillis: Long)

    private suspend fun prefs(): Preferences? = try {
        AppContext.instance.dashboardDataStore.data.first()
    } catch (e: Exception) {
        null
    }

    suspend fun readScores(): Scores? {
        val p = prefs() ?: return null
        val life = p[KEY_LIFE_SCORE]?.let { parseLifeScore(it) }
        val provinces = p[KEY_PROVINCES]?.let { parseProvinces(it) }.orEmpty()
        if (life == null && provinces.isEmpty()) return null
        return Scores(life, provinces, p[KEY_SCORES_AT] ?: 0L)
    }

    /** Pass null for a part that was not refreshed, to keep its previous copy. */
    suspend fun saveScores(lifeScoreRaw: String?, provincesRaw: String?, savedAtMillis: Long) {
        val context = AppContext.instance
        context.dashboardDataStore.edit {
            if (lifeScoreRaw != null) it[KEY_LIFE_SCORE] = lifeScoreRaw
            if (provincesRaw != null) it[KEY_PROVINCES] = provincesRaw
            it[KEY_SCORES_AT] = savedAtMillis
        }
        WidgetUpdater.updateAllWidgets(context)
    }

    suspend fun readGuidance(): SavedGuidance? {
        val p = prefs() ?: return null
        val guidance = p[KEY_GUIDANCE]?.let { parseGuidance(it) } ?: return null
        return SavedGuidance(guidance, p[KEY_GUIDANCE_AT] ?: 0L, p[KEY_GUIDANCE_DAY])
    }

    suspend fun saveGuidance(raw: String, savedAtMillis: Long, day: String) {
        val context = AppContext.instance
        context.dashboardDataStore.edit {
            it[KEY_GUIDANCE] = raw
            it[KEY_GUIDANCE_AT] = savedAtMillis
            it[KEY_GUIDANCE_DAY] = day
        }
        WidgetUpdater.updateAllWidgets(context)
    }

    suspend fun guidanceAttemptedOn(day: String): Boolean =
        prefs()?.get(KEY_GUIDANCE_ATTEMPT_DAY) == day

    suspend fun markGuidanceAttempted(day: String) {
        AppContext.instance.dashboardDataStore.edit {
            it[KEY_GUIDANCE_ATTEMPT_DAY] = day
        }
    }

    suspend fun readStreak(): SavedStreak? {
        val p = prefs() ?: return null
        val streak = p[KEY_STREAK]?.let { parseStreak(it) } ?: return null
        return SavedStreak(streak, p[KEY_STREAK_AT] ?: 0L)
    }

    suspend fun saveStreak(raw: String, savedAtMillis: Long) {
        val context = AppContext.instance
        context.dashboardDataStore.edit {
            it[KEY_STREAK] = raw
            it[KEY_STREAK_AT] = savedAtMillis
        }
        WidgetUpdater.updateAllWidgets(context)
    }

    suspend fun clear() {
        try {
            AppContext.instance.dashboardDataStore.edit { it.clear() }
        } catch (e: Exception) {
            // Best effort.
        }
    }
}
