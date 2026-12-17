package com.rm.kernel.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

class DashboardAnalysisWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DashboardAnalysisWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetLifecycle.onAnyWidgetEnabled(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetLifecycle.onAnyWidgetDisabled(context)
    }
}
