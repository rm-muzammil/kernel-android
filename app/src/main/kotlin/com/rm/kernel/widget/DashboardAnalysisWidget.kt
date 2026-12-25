package com.rm.kernel.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.rm.kernel.MainActivity
import com.rm.kernel.data.dashboard.DashboardCache
import com.rm.kernel.data.schedule.ScheduleCache
import com.rm.kernel.reminders.ReminderNotifier
import com.rm.kernel.ui.theme.Background
import com.rm.kernel.ui.theme.BrandGreen
import com.rm.kernel.ui.theme.TextMuted
import com.rm.kernel.ui.theme.TextPrimary
import com.rm.kernel.ui.theme.TextSecondary
import com.rm.kernel.ui.theme.TrackBackground
import com.rm.kernel.util.PktClock

class DashboardAnalysisWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val schedule = ScheduleCache.read()?.schedule?.takeIf {
            PktClock.parseDate(it.date) == PktClock.today()
        }
        val scores = DashboardCache.readScores()
        val streak = DashboardCache.readStreak()?.streak
        val metrics = deriveDashboardWidgetMetrics(
            schedule = schedule,
            faithScore = scores?.lifeScore?.faithScore(),
            prayerStreak = streak
        )
        provideContent {
            DashboardAnalysisContent(context, metrics)
        }
    }
}

@Composable
private fun DashboardAnalysisContent(context: Context, metrics: DashboardWidgetMetrics) {
    val openIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(Background)
            .padding(10.dp)
            .clickable(actionStartActivity(openIntent))
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Today",
                style = TextStyle(color = ColorProvider(TextPrimary), fontSize = 14.sp, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier.defaultWeight()
            )
            Text(
                text = "${metrics.completionPercent}%",
                style = TextStyle(color = ColorProvider(BrandGreen), fontSize = 16.sp, fontWeight = FontWeight.Bold)
            )
        }
        Spacer(modifier = GlanceModifier.height(4.dp))
        ProgressBar(metrics.completionPercent)
        Spacer(modifier = GlanceModifier.height(3.dp))
        Text(
            text = "${metrics.doneCount} / ${metrics.totalCount} Done",
            style = TextStyle(color = ColorProvider(TextSecondary), fontSize = 10.sp)
        )
        Spacer(modifier = GlanceModifier.height(5.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            MetricColumn("Prayers", "${metrics.prayersDone}/5", GlanceModifier.defaultWeight())
            MetricColumn("Faith", metrics.faithScore?.toString() ?: "--", GlanceModifier.defaultWeight())
            StreakBadge(metrics, GlanceModifier.defaultWeight())
        }
    }
}

@Composable
private fun MetricColumn(label: String, value: String, modifier: GlanceModifier) {
    Column(modifier = modifier) {
        Text(text = label, style = TextStyle(color = ColorProvider(TextMuted), fontSize = 9.sp))
        Text(
            text = value,
            style = TextStyle(color = ColorProvider(TextPrimary), fontSize = 14.sp, fontWeight = FontWeight.Bold)
        )
    }
}

@Composable
private fun StreakBadge(metrics: DashboardWidgetMetrics, modifier: GlanceModifier) {
    val streak = metrics.prayerStreak
    Column(modifier = modifier, horizontalAlignment = Alignment.End) {
        Text(
            text = "\uD83D\uDD25 ${streak?.current ?: 0}",
            style = TextStyle(
                color = ColorProvider(if (streak?.todayQualified == true) BrandGreen else TextSecondary),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        )
        Text(
            text = buildList {
                if (streak == null) {
                    add("Streak unavailable")
                } else {
                    if (streak.todayQualified) add("Lit")
                    else add("At risk: ${streak.todayPrayersDone.coerceIn(0, 5)}/5 today")
                    if (streak.freeze.balance > 0) add("Freeze ${streak.freeze.balance}")
                    if (streak.freeze.usedToday) add("Freeze protected yesterday")
                    if (streak.isMock) add("Preview")
                }
            }.joinToString(" \u00B7 "),
            maxLines = 2,
            style = TextStyle(color = ColorProvider(TextMuted), fontSize = 8.sp)
        )
    }
}

@Composable
private fun ProgressBar(percent: Int) {
    Row(
        modifier = GlanceModifier.fillMaxWidth().height(7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(2) { group ->
            Row(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) {
                repeat(10) { segment ->
                    val index = group * 10 + segment
                    Box(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .fillMaxHeight()
                            .background(if (index * 5 < percent) BrandGreen else TrackBackground)
                    ) {}
                }
            }
        }
    }
}
