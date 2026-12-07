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
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight as GlanceFontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.rm.kernel.data.WidgetData
import com.rm.kernel.data.WidgetRepository
import com.rm.kernel.ui.theme.BrandGreen
import com.rm.kernel.ui.theme.Background
import com.rm.kernel.ui.theme.TextMuted
import com.rm.kernel.ui.theme.TextPrimary
import com.rm.kernel.ui.theme.TextSecondary

class LifeScoreWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = WidgetRepository.refresh(context)
        provideContent {
            LifeScoreContent(data)
        }
    }
}

@Composable
private fun LifeScoreContent(data: WidgetData) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(Background)
            .padding(12.dp)
            .clickable(actionRunCallback<RefreshActionCallback>()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Kernel",
            style = TextStyle(color = ColorProvider(TextSecondary), fontSize = 11.sp)
        )
        Spacer(modifier = GlanceModifier.height(4.dp))
        Text(
            text = data.lifeScore?.let { "${it.toInt()}" } ?: "--",
            style = TextStyle(
                color = ColorProvider(BrandGreen),
                fontSize = 34.sp,
                fontWeight = GlanceFontWeight.Bold
            )
        )
        Text(
            text = "Life Score",
            style = TextStyle(color = ColorProvider(TextSecondary), fontSize = 11.sp)
        )
        Spacer(modifier = GlanceModifier.height(6.dp))
        Text(
            text = "\uD83D\uDD25 ${data.faith.streak} days",
            style = TextStyle(color = ColorProvider(TextPrimary), fontSize = 13.sp)
        )
        Spacer(modifier = GlanceModifier.height(4.dp))
        Text(
            text = "Updated ${formatUpdatedTime(data.lastUpdatedMillis)}" +
                if (data.isOffline) " \u00B7 offline" else "",
            style = TextStyle(color = ColorProvider(TextMuted), fontSize = 9.sp)
        )
    }
}
