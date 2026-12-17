package com.rm.kernel.widget

import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionSendBroadcast
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.rm.kernel.MainActivity
import com.rm.kernel.R
import com.rm.kernel.config.BaseUrlProvider
import com.rm.kernel.data.schedule.ScheduleCache
import com.rm.kernel.data.schedule.ScheduleResponse
import com.rm.kernel.data.schedule.ScheduledTask
import com.rm.kernel.reminders.NotificationActionReceiver
import com.rm.kernel.reminders.ReminderNotifier
import com.rm.kernel.ui.theme.Background
import com.rm.kernel.ui.theme.BrandGreen
import com.rm.kernel.ui.theme.Card
import com.rm.kernel.ui.theme.TextMuted
import com.rm.kernel.ui.theme.TextPrimary
import com.rm.kernel.ui.theme.TextSecondary
import com.rm.kernel.ui.today.buildOpenUrl
import com.rm.kernel.util.PktClock

class HeroTodayWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(
        setOf(DpSize(250.dp, 80.dp), DpSize(250.dp, 110.dp))
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        BaseUrlProvider.ensureLoaded()
        val saved = ScheduleCache.read()?.schedule?.takeIf {
            PktClock.parseDate(it.date) == PktClock.today()
        }
        val task = selectHeroTask(saved)
        val isCommitment = task != null && saved?.isCommitmentTask(task.id) == true
        provideContent {
            HeroTodayContent(context, saved, task, isCommitment)
        }
    }
}

@Composable
private fun HeroTodayContent(
    context: Context,
    schedule: ScheduleResponse?,
    task: ScheduledTask?,
    isCommitment: Boolean
) {
    val compact = LocalSize.current.height < 100.dp
    val todayIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(ReminderNotifier.EXTRA_TAB, ReminderNotifier.TAB_TODAY)
    }
    val root = GlanceModifier
        .fillMaxSize()
        .background(Background)
        .padding(horizontal = 12.dp, vertical = if (compact) 6.dp else 10.dp)
        .clickable(actionStartActivity(todayIntent))

    if (compact) {
        Row(modifier = root, verticalAlignment = Alignment.CenterVertically) {
            ClockPanel(
                context,
                schedule?.currentPrayerWindow,
                compact = true,
                modifier = GlanceModifier.defaultWeight()
            )
            Spacer(modifier = GlanceModifier.width(8.dp))
            TaskPanel(
                context,
                task,
                isCommitment,
                emptyMessage = if (schedule == null) "No schedule available" else "All done for today",
                compact = true,
                modifier = GlanceModifier.defaultWeight()
            )
        }
    } else {
        Column(modifier = root) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ClockPanel(context, schedule?.currentPrayerWindow, compact = false)
            }
            Spacer(modifier = GlanceModifier.height(6.dp))
            TaskPanel(
                context,
                task,
                isCommitment,
                emptyMessage = if (schedule == null) "No schedule available" else "All done for today",
                compact = false,
                modifier = GlanceModifier.defaultWeight()
            )
        }
    }
}

@Composable
private fun ClockPanel(
    context: Context,
    prayerWindow: String?,
    compact: Boolean,
    modifier: GlanceModifier = GlanceModifier
) {
    val remoteViews = RemoteViews(context.packageName, R.layout.widget_hero_clock)
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AndroidRemoteViews(
            remoteViews = remoteViews,
            modifier = GlanceModifier.defaultWeight()
        )
        if (!prayerWindow.isNullOrBlank()) {
            Text(
                text = prayerWindow,
                maxLines = 1,
                style = TextStyle(
                    color = ColorProvider(BrandGreen),
                    fontSize = if (compact) 9.sp else 10.sp,
                    fontWeight = FontWeight.Medium
                ),
                modifier = GlanceModifier
                    .background(Card)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun TaskPanel(
    context: Context,
    task: ScheduledTask?,
    isCommitment: Boolean,
    emptyMessage: String,
    compact: Boolean,
    modifier: GlanceModifier
) {
    Column(modifier = modifier) {
        if (task == null) {
            Text(
                text = emptyMessage,
                maxLines = 1,
                style = TextStyle(
                    color = ColorProvider(TextPrimary),
                    fontSize = if (compact) 13.sp else 16.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            Text(
                text = if (emptyMessage == "All done for today") "No pending tasks" else "Open Today to refresh",
                maxLines = 1,
                style = TextStyle(color = ColorProvider(TextMuted), fontSize = 10.sp)
            )
            return@Column
        }

        Text(
            text = task.title.ifBlank { "Untitled task" },
            maxLines = 1,
            style = TextStyle(
                color = ColorProvider(TextPrimary),
                fontSize = if (compact) 13.sp else 15.sp,
                fontWeight = FontWeight.Bold
            )
        )
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = taskTimeSlot(task),
                maxLines = 1,
                style = TextStyle(color = ColorProvider(TextSecondary), fontSize = 10.sp),
                modifier = GlanceModifier.defaultWeight()
            )
            val href = task.href?.takeIf(String::isNotBlank)
            when {
                href != null -> {
                    val url = buildOpenUrl(BaseUrlProvider.current(), href)
                    if (url != null) {
                        val openIntent = Intent(context, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            putExtra(ReminderNotifier.EXTRA_OPEN_URL, url)
                            putExtra(ReminderNotifier.EXTRA_TAB, ReminderNotifier.TAB_TODAY)
                        }
                        QuickAction("Open", actionStartActivity(openIntent))
                    }
                }
                !task.locked && task.kind != "commitment" && !isCommitment && task.status == "pending" -> {
                    val doneIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                        action = NotificationActionReceiver.ACTION_DONE
                        putExtra(NotificationActionReceiver.EXTRA_TASK_ID, task.id)
                    }
                    QuickAction("Done", actionSendBroadcast(doneIntent))
                }
            }
        }
    }
}

@Composable
private fun QuickAction(label: String, action: androidx.glance.action.Action) {
    Text(
        text = label,
        style = TextStyle(color = ColorProvider(Background), fontSize = 11.sp, fontWeight = FontWeight.Bold),
        modifier = GlanceModifier
            .background(BrandGreen)
            .clickable(action)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    )
}

private fun taskTimeSlot(task: ScheduledTask): String {
    val start = task.startTime?.takeIf(String::isNotBlank)
    val end = task.endTime?.takeIf(String::isNotBlank)
    return if (start != null && end != null) "$start\u2013$end"
    else task.timeLabel.ifBlank { task.time.ifBlank { "Time not set" } }
}
