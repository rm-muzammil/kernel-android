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
import androidx.glance.appwidget.lazy.items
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
import com.rm.kernel.data.schedule.ScheduleCache
import com.rm.kernel.data.schedule.ScheduledTask
import com.rm.kernel.ui.theme.Background
import com.rm.kernel.ui.theme.BrandGreen
import com.rm.kernel.ui.theme.Card
import com.rm.kernel.ui.theme.TextMuted
import com.rm.kernel.ui.theme.TextPrimary
import com.rm.kernel.ui.theme.TextSecondary
import com.rm.kernel.util.PktClock

class NextTasksWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(DpSize(250.dp, 110.dp)))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        BaseUrlProvider.ensureLoaded()
        val schedule = ScheduleCache.read()?.schedule?.takeIf {
            PktClock.parseDate(it.date) == PktClock.today()
        }
        val tasks = selectNextTasks(schedule)
        provideContent {
            NextTasksContent(context, tasks)
        }
    }
}

@Composable
private fun NextTasksContent(context: Context, tasks: List<ScheduledTask>) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(Background)
            .padding(10.dp)
            .clickable(actionStartActivity(todayActivityIntent(context)))
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Next up",
                style = TextStyle(color = ColorProvider(TextPrimary), fontSize = 14.sp, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier.defaultWeight()
            )
            CountBadge(tasks.size)
        }
        Spacer(modifier = GlanceModifier.height(6.dp))
        if (tasks.isEmpty()) {
            Text(
                text = "No upcoming tasks today",
                style = TextStyle(color = ColorProvider(TextSecondary), fontSize = 12.sp)
            )
        } else {
            LazyColumn(modifier = GlanceModifier.defaultWeight().fillMaxWidth()) {
                items(tasks) { task ->
                    NextTaskRow(context, task)
                    Spacer(modifier = GlanceModifier.height(5.dp))
                }
            }
        }
    }
}

@Composable
private fun NextTaskRow(context: Context, task: ScheduledTask) {
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .background(Card)
            .clickable(actionStartActivity(taskActivityIntent(context, task)))
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = task.title.ifBlank { "Untitled task" },
                maxLines = 1,
                style = TextStyle(color = ColorProvider(TextPrimary), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            )
            Text(
                text = formatTaskTimeSlot(task),
                maxLines = 1,
                style = TextStyle(color = ColorProvider(TextMuted), fontSize = 10.sp)
            )
        }
        Text(
            text = when {
                task.kind == "commitment" -> "Commitment"
                task.kind == "prayer" || task.type == "prayer" -> "Prayer"
                else -> "Task"
            },
            maxLines = 1,
            style = TextStyle(color = ColorProvider(TextSecondary), fontSize = 9.sp),
            modifier = GlanceModifier
                .background(Background)
                .padding(horizontal = 6.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun CountBadge(count: Int) {
    Text(
        text = count.toString(),
        style = TextStyle(color = ColorProvider(Background), fontSize = 11.sp, fontWeight = FontWeight.Bold),
        modifier = GlanceModifier
            .background(BrandGreen)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}
