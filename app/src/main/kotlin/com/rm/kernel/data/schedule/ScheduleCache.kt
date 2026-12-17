package com.rm.kernel.data.schedule

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.rm.kernel.AppContext
import com.rm.kernel.data.ApiJson
import com.rm.kernel.widget.WidgetUpdater
import kotlinx.coroutines.flow.first

private val Context.cacheDataStore by preferencesDataStore(name = "kernel_cache")

/**
 * The last schedule the app received, kept so the Today screen can show
 * something (read-only) when there is no connection. It holds the same data
 * the server already sent; it is not a secret, and it is cleared on sign-out.
 */
object ScheduleCache {

    private val KEY_JSON = stringPreferencesKey("schedule_json")
    private val KEY_SAVED_AT = longPreferencesKey("schedule_saved_at")

    data class Cached(val schedule: ScheduleResponse, val savedAtMillis: Long)

    suspend fun read(): Cached? {
        val prefs = try {
            AppContext.instance.cacheDataStore.data.first()
        } catch (e: Exception) {
            return null
        }
        val json = prefs[KEY_JSON] ?: return null
        val schedule = parseSchedule(json) ?: return null
        return Cached(schedule, prefs[KEY_SAVED_AT] ?: 0L)
    }

    /** [savedAtMillis] is when the data was last fetched from the server, not when it was written here. */
    suspend fun write(schedule: ScheduleResponse, savedAtMillis: Long) {
        val json = ApiJson.encodeToString(ScheduleResponse.serializer(), schedule)
        val context = AppContext.instance
        context.cacheDataStore.edit {
            it[KEY_JSON] = json
            it[KEY_SAVED_AT] = savedAtMillis
        }
        com.rm.kernel.reminders.ReminderAlarmScheduler.rebuild(context, schedule)
        WidgetUpdater.updateAllWidgets(context)
    }

    suspend fun clear() {
        try {
            AppContext.instance.cacheDataStore.edit {
                it.remove(KEY_JSON)
                it.remove(KEY_SAVED_AT)
            }
        } catch (e: Exception) {
            // Best effort.
        }
    }
}
