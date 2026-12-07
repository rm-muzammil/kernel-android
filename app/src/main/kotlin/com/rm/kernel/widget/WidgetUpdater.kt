package com.rm.kernel.widget

import android.content.Context
import androidx.glance.appwidget.updateAll

/**
 * Calling `updateAll` re-runs each GlanceAppWidget's `provideGlance`, which
 * itself calls `WidgetRepository.refresh` — so this is what actually causes
 * a fresh network fetch to happen, whether triggered by a tap or by the
 * periodic WorkManager job.
 */
object WidgetUpdater {
    suspend fun updateAllWidgets(context: Context) {
        LifeScoreWidget().updateAll(context)
        ProvinceOverviewWidget().updateAll(context)
        FaithDetailWidget().updateAll(context)
        DailyVerseWidget().updateAll(context)
    }
}
