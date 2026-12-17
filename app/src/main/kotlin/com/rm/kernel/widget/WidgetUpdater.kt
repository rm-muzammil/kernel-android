package com.rm.kernel.widget

import android.content.Context
import androidx.glance.appwidget.updateAll

/**
 * Calling `updateAll` re-runs each GlanceAppWidget's `provideGlance`.
 * Network-backed widgets refresh their repository there; cache-backed
 * widgets render the latest locally saved data.
 */
object WidgetUpdater {
    suspend fun updateAllWidgets(context: Context) {
        LifeScoreWidget().updateAll(context)
        ProvinceOverviewWidget().updateAll(context)
        FaithDetailWidget().updateAll(context)
        DailyVerseWidget().updateAll(context)
        HeroTodayWidget().updateAll(context)
        DashboardAnalysisWidget().updateAll(context)
        MissedTasksWidget().updateAll(context)
        NextTasksWidget().updateAll(context)
        FaithGuidanceWidget().updateAll(context)
    }
}
