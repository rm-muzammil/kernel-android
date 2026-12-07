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
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.rm.kernel.data.WidgetData
import com.rm.kernel.data.WidgetRepository
import com.rm.kernel.ui.theme.Background
import com.rm.kernel.ui.theme.BrandGreen
import com.rm.kernel.ui.theme.TextPrimary
import com.rm.kernel.ui.theme.TextSecondary

class DailyVerseWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = WidgetRepository.refresh(context)
        provideContent {
            DailyVerseContent(data)
        }
    }
}

@Composable
private fun DailyVerseContent(data: WidgetData) {
    val faith = data.faith
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(Background)
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clickable(actionRunCallback<RefreshActionCallback>())
    ) {
        Text(
            text = faith.verseArabic,
            maxLines = 1,
            style = TextStyle(color = ColorProvider(TextPrimary), fontSize = 15.sp, textAlign = TextAlign.End)
        )
        Text(
            text = faith.verseTranslation,
            maxLines = 1,
            style = TextStyle(color = ColorProvider(TextSecondary), fontSize = 11.sp)
        )
        Text(
            text = faith.verseReference,
            style = TextStyle(color = ColorProvider(BrandGreen), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        )
    }
}
