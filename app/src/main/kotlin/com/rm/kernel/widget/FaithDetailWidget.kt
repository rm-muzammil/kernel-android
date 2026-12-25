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
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.rm.kernel.data.WidgetData
import com.rm.kernel.data.WidgetRepository
import com.rm.kernel.ui.theme.Background
import com.rm.kernel.ui.theme.BrandGreen
import com.rm.kernel.ui.theme.TextMuted
import com.rm.kernel.ui.theme.TextPrimary
import com.rm.kernel.ui.theme.TextSecondary
import com.rm.kernel.ui.theme.TrackBackground

class FaithDetailWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = WidgetRepository.refresh(context)
        provideContent {
            FaithDetailContent(data)
        }
    }
}

@Composable
private fun FaithDetailContent(data: WidgetData) {
    val faith = data.faith
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(Background)
            .padding(10.dp)
            .clickable(actionRunCallback<RefreshActionCallback>())
    ) {
        Text(
            text = "Faith",
            style = TextStyle(color = ColorProvider(TextPrimary), fontSize = 13.sp, fontWeight = FontWeight.Bold)
        )
        Spacer(modifier = GlanceModifier.height(4.dp))

        Row(modifier = GlanceModifier.fillMaxWidth()) {
            val dotCount = faith.salahTotal.coerceIn(0, 5)
            repeat(dotCount) { index ->
                SalahDot(filled = index < faith.salahDone)
                if (index != dotCount - 1) {
                    Spacer(modifier = GlanceModifier.width(3.dp))
                }
            }
        }
        Text(
            text = "Salah ${faith.salahDone}/${faith.salahTotal}",
            style = TextStyle(color = ColorProvider(TextSecondary), fontSize = 10.sp)
        )

        Spacer(modifier = GlanceModifier.height(6.dp))
        StatusLine(label = "Raku", done = faith.rakuDoneToday)
        StatusLine(label = "Verse", done = faith.verseDoneToday)

        Spacer(modifier = GlanceModifier.defaultWeight())

        Text(
            text = "Faith score: ${faith.faithScore?.toInt() ?: "--"}",
            style = TextStyle(color = ColorProvider(BrandGreen), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        )
    }
}

@Composable
private fun SalahDot(filled: Boolean) {
    Box(
        modifier = GlanceModifier
            .size(8.dp)
            .background(if (filled) BrandGreen else TrackBackground)
    ) {}
}

@Composable
private fun StatusLine(label: String, done: Boolean) {
    Row(modifier = GlanceModifier.fillMaxWidth()) {
        Text(
            text = label,
            style = TextStyle(color = ColorProvider(TextSecondary), fontSize = 11.sp),
            modifier = GlanceModifier.defaultWeight()
        )
        Text(
            text = if (done) "\u2713" else "\u2717",
            style = TextStyle(
                color = ColorProvider(if (done) BrandGreen else TextMuted),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        )
    }
}
