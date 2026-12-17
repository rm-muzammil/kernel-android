package com.rm.kernel.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import com.rm.kernel.worker.RefreshWorker

/**
 * Because there are separate widget providers, `onDisabled` on any single
 * one only fires when the *last instance of that provider* is removed — not
 * when every Kernel widget is gone. This checks across all providers before
 * cancelling the shared periodic refresh job.
 */
internal object WidgetLifecycle {

    private val allProviders = listOf(
        LifeScoreWidgetReceiver::class.java,
        ProvinceOverviewWidgetReceiver::class.java,
        FaithDetailWidgetReceiver::class.java,
        DailyVerseWidgetReceiver::class.java,
        HeroTodayWidgetReceiver::class.java,
        DashboardAnalysisWidgetReceiver::class.java,
        MissedTasksWidgetReceiver::class.java,
        NextTasksWidgetReceiver::class.java,
        FaithGuidanceWidgetReceiver::class.java
    )

    fun onAnyWidgetEnabled(context: Context) {
        RefreshWorker.schedulePeriodic(context)
    }

    fun onAnyWidgetDisabled(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val totalRemaining = allProviders.sumOf { provider ->
            manager.getAppWidgetIds(ComponentName(context, provider)).size
        }
        if (totalRemaining == 0) {
            RefreshWorker.cancelPeriodic(context)
        }
    }
}
