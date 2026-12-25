package com.rm.kernel.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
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
import com.rm.kernel.data.Province
import com.rm.kernel.data.WidgetData
import com.rm.kernel.data.WidgetRepository
import com.rm.kernel.ui.theme.Background
import com.rm.kernel.ui.theme.BrandGreen
import com.rm.kernel.ui.theme.TextMuted
import com.rm.kernel.ui.theme.TextPrimary
import com.rm.kernel.ui.theme.TextSecondary
import com.rm.kernel.ui.theme.TrackBackground

class ProvinceOverviewWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = WidgetRepository.refresh(context)
        provideContent {
            ProvinceOverviewContent(data)
        }
    }
}

// Preferred display order; falls back to whatever the API returns if these
// slugs aren't found. Adjust to match the real province slugs if different.
private val PROVINCE_ORDER = listOf("faith", "personal", "wealth", "roadmap", "relationships", "work")

@Composable
private fun ProvinceOverviewContent(data: WidgetData) {
    val ordered = PROVINCE_ORDER
        .mapNotNull { slug -> data.provinces.firstOrNull { it.slug.equals(slug, ignoreCase = true) } }
        .ifEmpty { data.provinces }
        .take(6)

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(Background)
            .padding(10.dp)
            .clickable(actionRunCallback<RefreshActionCallback>())
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Kernel",
                style = TextStyle(color = ColorProvider(TextPrimary), fontSize = 13.sp, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier.defaultWeight()
            )
            Text(
                text = "${data.lifeScore?.toInt() ?: "--"}/100",
                style = TextStyle(color = ColorProvider(BrandGreen), fontSize = 13.sp, fontWeight = FontWeight.Bold)
            )
        }

        Spacer(modifier = GlanceModifier.height(4.dp))
        LifeScoreBar(progress = ((data.lifeScore ?: 0.0) / 100.0).coerceIn(0.0, 1.0))
        Spacer(modifier = GlanceModifier.height(8.dp))

        Column {
            ordered.chunked(3).forEach { rowItems ->
                Row(modifier = GlanceModifier.fillMaxWidth()) {
                    rowItems.forEach { province ->
                        ProvinceCell(province, modifier = GlanceModifier.defaultWeight())
                    }
                }
                Spacer(modifier = GlanceModifier.height(4.dp))
            }
        }

        Spacer(modifier = GlanceModifier.defaultWeight())

        Row(modifier = GlanceModifier.fillMaxWidth()) {
            Text(
                text = "Salah: ${data.faith.salahDone}/${data.faith.salahTotal}",
                style = TextStyle(color = ColorProvider(TextSecondary), fontSize = 11.sp),
                modifier = GlanceModifier.defaultWeight()
            )
            Text(
                text = "\uD83D\uDD25 Streak: ${data.faith.streak} days",
                style = TextStyle(color = ColorProvider(TextSecondary), fontSize = 11.sp)
            )
        }
        Text(
            text = "Updated ${formatUpdatedTime(data.lastUpdatedMillis)}" +
                if (data.isOffline) " \u00B7 offline" else "",
            style = TextStyle(color = ColorProvider(TextMuted), fontSize = 9.sp)
        )
    }
}

@Composable
private fun ProvinceCell(province: Province, modifier: GlanceModifier = GlanceModifier) {
    Column(modifier = modifier.padding(2.dp)) {
        Text(
            text = province.name,
            maxLines = 1,
            style = TextStyle(color = ColorProvider(TextSecondary), fontSize = 10.sp)
        )
        Text(
            text = "${province.cachedScore?.toInt() ?: "--"}",
            style = TextStyle(color = ColorProvider(TextPrimary), fontSize = 14.sp, fontWeight = FontWeight.Bold)
        )
    }
}

@Composable
private fun LifeScoreBar(progress: Double) {
    val segmentCount = 40
    Row(modifier = GlanceModifier.fillMaxWidth().height(6.dp)) {
        repeat(segmentCount / 10) { group ->
            Row(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) {
                repeat(10) { segment ->
                    val index = group * 10 + segment
                    Box(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .fillMaxHeight()
                            .background(
                                if (index < progress * segmentCount) BrandGreen else TrackBackground
                            )
                    ) {}
                }
            }
        }
    }
}
