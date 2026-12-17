package com.rm.kernel.widget

import android.content.Context
import android.content.Intent
import com.rm.kernel.MainActivity
import com.rm.kernel.config.BaseUrlProvider
import com.rm.kernel.data.schedule.ScheduledTask
import com.rm.kernel.reminders.ReminderNotifier
import com.rm.kernel.ui.today.buildOpenUrl

internal fun todayActivityIntent(context: Context): Intent =
    Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(ReminderNotifier.EXTRA_TAB, ReminderNotifier.TAB_TODAY)
    }

internal fun taskActivityIntent(context: Context, task: ScheduledTask): Intent =
    todayActivityIntent(context).apply {
        val href = task.href?.takeIf(String::isNotBlank) ?: return@apply
        val url = buildOpenUrl(BaseUrlProvider.current(), href) ?: return@apply
        putExtra(ReminderNotifier.EXTRA_OPEN_URL, url)
    }
