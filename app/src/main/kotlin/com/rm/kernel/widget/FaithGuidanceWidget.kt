package com.rm.kernel.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.lazy.LazyColumn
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
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.rm.kernel.config.BaseUrlProvider
import com.rm.kernel.data.dashboard.DashboardCache
import com.rm.kernel.data.schedule.ScheduleCache
import com.rm.kernel.data.schedule.ScheduledTask
import com.rm.kernel.ui.theme.Background
import com.rm.kernel.ui.theme.BrandGreen
import com.rm.kernel.ui.theme.Card
import com.rm.kernel.ui.theme.TextMuted
import com.rm.kernel.ui.theme.TextPrimary
import com.rm.kernel.ui.theme.TextSecondary
import com.rm.kernel.util.PktClock

class FaithGuidanceWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(DpSize(250.dp, 110.dp)))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        BaseUrlProvider.ensureLoaded()
        val today = PktClock.todayString()
        val guidance = DashboardCache.readGuidance()
            ?.takeIf { it.day == today }
            ?.guidance
        val schedule = ScheduleCache.read()?.schedule?.takeIf {
            PktClock.parseDate(it.date) == PktClock.today()
        }
        val display = formatFaithGuidance(guidance)
        val adhkarTask = selectPrimaryAdhkarTask(schedule)
        provideContent {
            FaithGuidanceContent(context, display, adhkarTask)
        }
    }
}

@Composable
private fun FaithGuidanceContent(
    context: Context,
    guidance: FaithGuidanceDisplay,
    adhkarTask: ScheduledTask?
) {
    val appIntent = todayActivityIntent(context)
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(Background)
            .padding(10.dp)
            .clickable(actionStartActivity(appIntent))
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Faith Guidance",
                style = TextStyle(color = ColorProvider(TextPrimary), fontSize = 14.sp, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier.defaultWeight()
            )
            guidance.specialDay?.let { SpecialDayBadge(it) }
        }
        if (!guidance.hasContent) {
            Text(
                text = "Open Kernel to load today's guidance",
                style = TextStyle(color = ColorProvider(TextSecondary), fontSize = 12.sp),
                modifier = GlanceModifier.padding(top = 8.dp)
            )
        } else {
            Spacer(modifier = GlanceModifier.height(3.dp))
            LazyColumn(modifier = GlanceModifier.defaultWeight().fillMaxWidth()) {
                guidance.greeting?.let { value ->
                    item {
                        Text(
                            text = value,
                            maxLines = 1,
                            style = TextStyle(color = ColorProvider(TextSecondary), fontSize = 10.sp)
                        )
                    }
                }
                guidance.focusToday?.let { value ->
                    item {
                        Text(
                            text = value,
                            maxLines = 2,
                            style = TextStyle(color = ColorProvider(TextPrimary), fontSize = 13.sp, fontWeight = FontWeight.Medium),
                            modifier = GlanceModifier.padding(vertical = 3.dp)
                        )
                    }
                }
                val hasVerse = guidance.verseTranslation != null || guidance.verseReference != null
                if (hasVerse) {
                    guidance.verseArabic?.takeIf { it.length <= 60 }?.let { value ->
                        item {
                            Text(
                                text = value,
                                maxLines = 1,
                                style = TextStyle(color = ColorProvider(TextPrimary), fontSize = 12.sp)
                            )
                        }
                    }
                    guidance.verseTranslation?.let { value ->
                        item {
                            Text(
                                text = value,
                                maxLines = 2,
                                style = TextStyle(color = ColorProvider(TextSecondary), fontSize = 10.sp)
                            )
                        }
                    }
                    guidance.verseReference?.let { value ->
                        item {
                            Text(
                                text = value,
                                maxLines = 1,
                                style = TextStyle(color = ColorProvider(BrandGreen), fontSize = 9.sp)
                            )
                        }
                    }
                } else {
                    guidance.hadithText?.let { value ->
                        item {
                            Text(
                                text = value,
                                maxLines = 2,
                                style = TextStyle(color = ColorProvider(TextSecondary), fontSize = 10.sp)
                            )
                        }
                    }
                    guidance.hadithSource?.let { value ->
                        item {
                            Text(
                                text = value,
                                maxLines = 1,
                                style = TextStyle(color = ColorProvider(BrandGreen), fontSize = 9.sp)
                            )
                        }
                    }
                }
                guidance.weaknessAlert?.let { value ->
                    item {
                        Text(
                            text = value,
                            maxLines = 2,
                            style = TextStyle(color = ColorProvider(TextMuted), fontSize = 9.sp),
                            modifier = GlanceModifier
                                .background(Card)
                                .padding(horizontal = 7.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        Row(
            modifier = GlanceModifier.fillMaxWidth().padding(top = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (adhkarTask != null) {
                val hrefIntent = taskActivityIntent(context, adhkarTask)
                if (hrefIntent.hasExtra(com.rm.kernel.reminders.ReminderNotifier.EXTRA_OPEN_URL)) {
                    ActionChip("Open Adhkar", hrefIntent)
                }
            }
            Spacer(modifier = GlanceModifier.defaultWeight())
            ActionChip("Open Kernel", appIntent)
        }
    }
}

@Composable
private fun SpecialDayBadge(text: String) {
    Text(
        text = text,
        maxLines = 1,
        style = TextStyle(color = ColorProvider(BrandGreen), fontSize = 9.sp, fontWeight = FontWeight.Medium),
        modifier = GlanceModifier
            .background(Card)
            .padding(horizontal = 7.dp, vertical = 4.dp)
    )
}

@Composable
private fun ActionChip(text: String, intent: android.content.Intent) {
    Text(
        text = text,
        style = TextStyle(color = ColorProvider(Background), fontSize = 10.sp, fontWeight = FontWeight.Bold),
        modifier = GlanceModifier
            .background(BrandGreen)
            .clickable(actionStartActivity(intent))
            .padding(horizontal = 9.dp, vertical = 5.dp)
    )
}
