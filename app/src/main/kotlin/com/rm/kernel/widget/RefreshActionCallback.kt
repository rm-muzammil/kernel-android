package com.rm.kernel.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback

/**
 * Bound to every widget's root Column via `.clickable(actionRunCallback<RefreshActionCallback>())`
 * so a tap anywhere on any widget fetches fresh data immediately.
 */
class RefreshActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetUpdater.updateAllWidgets(context)
    }
}
