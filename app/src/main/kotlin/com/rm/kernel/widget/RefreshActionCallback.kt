package com.rm.kernel.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback

/**
 * Refreshes widgets whose Glance action uses this callback. Cache-backed
 * widgets are rendered from their latest saved data by the same update.
 */
class RefreshActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetUpdater.updateAllWidgets(context)
    }
}
