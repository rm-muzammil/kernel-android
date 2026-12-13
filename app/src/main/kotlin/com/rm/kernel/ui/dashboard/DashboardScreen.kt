package com.rm.kernel.ui.dashboard

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rm.kernel.data.dashboard.Guidance
import com.rm.kernel.data.dashboard.GuidanceState
import com.rm.kernel.data.dashboard.LifeScoreSummary
import com.rm.kernel.data.dashboard.ProvinceSummary
import com.rm.kernel.data.dashboard.ScoresState
import com.rm.kernel.ui.theme.BrandGreen
import com.rm.kernel.ui.theme.Card
import com.rm.kernel.ui.theme.TextMuted
import com.rm.kernel.ui.theme.TextPrimary
import com.rm.kernel.ui.theme.TextSecondary
import com.rm.kernel.ui.theme.TrackBackground
import com.rm.kernel.util.PktClock

private val Amber = Color(0xFFF59E0B)
private val Red = Color(0xFFEF4444)

private fun bandColor(score: Double?): Color = when (scoreBand(score)) {
    ScoreBand.Good -> BrandGreen
    ScoreBand.Medium -> Amber
    ScoreBand.Low -> Red
    ScoreBand.Unknown -> TextMuted
}

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun DashboardScreen(viewModel: DashboardViewModel = viewModel()) {
    val scores by viewModel.scores.collectAsStateWithLifecycle()
    val guidance by viewModel.guidance.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.onResume()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val provinces = remember(scores.provinces) { activeFirst(scores.provinces) { it.active } }
    val pullState = rememberPullRefreshState(
        refreshing = scores.refreshing && scores.hasData,
        onRefresh = viewModel::refresh
    )

    Box(modifier = Modifier.fillMaxSize().pullRefresh(pullState)) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "header") { Header(scores) }

            if (scores.error != null && scores.hasData) {
                item(key = "refresh-error") {
                    val since = scores.fetchedAtMillis?.let { " Showing data from ${PktClock.formatTime(it)} PKT." }.orEmpty()
                    Notice("Could not refresh: ${scores.error}.$since Pull down to retry.", Red)
                }
            }

            if (!scores.hasData) {
                item(key = "no-data") {
                    if (!scores.loadedOnce) {
                        Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = BrandGreen)
                        }
                    } else {
                        Notice(
                            "Could not load your scores" + (scores.error?.let { ": $it" } ?: "") + ". Pull down to try again.",
                            Red
                        )
                    }
                }
            } else {
                item(key = "life-score") { LifeScoreCard(scores.lifeScore) }

                if (provinces.isNotEmpty()) {
                    item(key = "provinces-title") { SectionTitle("Provinces") }
                    provinces.chunked(2).forEachIndexed { index, pair ->
                        item(key = "provinces-row-$index") {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                                pair.forEach { ProvinceCard(it, Modifier.weight(1f)) }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            item(key = "guidance") { GuidanceCard(guidance) }
        }

        PullRefreshIndicator(
            refreshing = scores.refreshing && scores.hasData,
            state = pullState,
            modifier = Modifier.align(Alignment.TopCenter),
            backgroundColor = Card,
            contentColor = BrandGreen
        )
    }
}

@Composable
private fun Header(scores: ScoresState) {
    Column {
        Text(
            text = "Dashboard",
            style = TextStyle(color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        )
        scores.fetchedAtMillis?.let {
            Text(
                text = "Updated ${PktClock.formatTime(it)} PKT",
                style = TextStyle(color = TextMuted, fontSize = 12.sp)
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text = text, style = TextStyle(color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold))
}

@Composable
private fun Notice(text: String, color: Color) {
    Text(
        text = text,
        style = TextStyle(color = color, fontSize = 12.sp),
        modifier = Modifier
            .fillMaxWidth()
            .background(Card, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    )
}

// ---- life score ----

@Composable
private fun ScoreRing(score: Double?, diameter: Dp = 150.dp, strokeWidth: Dp = 12.dp) {
    val fraction by animateFloatAsState(
        targetValue = ringFraction(score),
        animationSpec = tween(durationMillis = 700),
        label = "life-score-ring"
    )
    Box(modifier = Modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(diameter)) {
            val stroke = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)
            val inset = strokeWidth.toPx() / 2
            val arcSize = Size(size.width - strokeWidth.toPx(), size.height - strokeWidth.toPx())
            drawArc(
                color = TrackBackground,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = stroke
            )
            drawArc(
                color = bandColor(score),
                startAngle = -90f,
                sweepAngle = 360f * fraction,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = stroke
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = scoreText(score),
                style = TextStyle(color = TextPrimary, fontSize = 40.sp, fontWeight = FontWeight.Bold)
            )
            Text(text = "Life score", style = TextStyle(color = TextSecondary, fontSize = 12.sp))
        }
    }
}

@Composable
private fun LifeScoreCard(life: LifeScoreSummary?) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Card, RoundedCornerShape(16.dp))
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ScoreRing(life?.lifeScore)

        if (life != null) {
            val provinceCount = life.dimensions.size
            val summary = buildList {
                if (provinceCount > 0) add("Across $provinceCount active ${if (provinceCount == 1) "province" else "provinces"}")
                life.isoWeek?.let { add(it) }
            }.joinToString(" \u00B7 ")
            if (summary.isNotEmpty()) {
                Text(
                    text = summary,
                    style = TextStyle(color = TextMuted, fontSize = 12.sp),
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            life.characterScore?.let { ExtraScore("Character", it, Modifier.padding(top = 8.dp)) }
            life.missionScore?.let { ExtraScore("Mission", it, Modifier.padding(top = 2.dp)) }

            life.dimensions.forEach { dimension ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = dimension.name,
                        style = TextStyle(color = TextSecondary, fontSize = 13.sp),
                        modifier = Modifier.weight(1f)
                    )
                    val weight = percentText(dimension.weight)?.let { " \u00B7 $it" }.orEmpty()
                    Text(
                        text = scoreText(dimension.score) + weight,
                        style = TextStyle(color = bandColor(dimension.score), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    )
                }
            }
        }
    }
}

@Composable
private fun ExtraScore(label: String, value: Double, modifier: Modifier = Modifier) {
    Text(
        text = "$label: ${scoreText(value)}",
        style = TextStyle(color = TextSecondary, fontSize = 12.sp),
        modifier = modifier
    )
}

// ---- provinces ----

@Composable
private fun ProvinceCard(province: ProvinceSummary, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .alpha(if (province.active) 1f else 0.45f)
            .background(Card, RoundedCornerShape(14.dp))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = province.name,
                style = TextStyle(color = TextSecondary, fontSize = 13.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(if (province.todayDone) BrandGreen else TextMuted, CircleShape)
            )
        }
        Text(
            text = scoreText(province.score),
            style = TextStyle(color = bandColor(province.score), fontSize = 28.sp, fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(top = 4.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "\uD83D\uDD25 ${province.streak}d",
                style = TextStyle(color = TextSecondary, fontSize = 12.sp)
            )
            when {
                !province.active -> Text("Inactive", style = TextStyle(color = TextMuted, fontSize = 11.sp))
                province.stale -> Text("Stale", style = TextStyle(color = Amber, fontSize = 11.sp))
            }
        }
    }
}

// ---- Faith guidance ----

@Composable
private fun GuidanceCard(state: GuidanceState) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Card, RoundedCornerShape(16.dp))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Faith guidance",
                style = TextStyle(color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            )
            if (state.fromCache) {
                Text("Saved copy", style = TextStyle(color = TextMuted, fontSize = 11.sp))
            }
        }

        val guidance = state.guidance
        when {
            guidance == null && state.loading -> Box(
                Modifier.fillMaxWidth().padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), color = BrandGreen, strokeWidth = 2.dp)
            }

            guidance == null -> Text(
                text = state.error?.let { "Guidance unavailable: $it." } ?: "No guidance yet.",
                style = TextStyle(color = TextMuted, fontSize = 12.sp),
                modifier = Modifier.padding(top = 8.dp)
            )

            else -> GuidanceBody(guidance, state)
        }
    }
}

@Composable
private fun GuidanceBody(guidance: Guidance, state: GuidanceState) {
    guidance.greeting?.let {
        Text(
            text = it,
            style = TextStyle(color = TextPrimary, fontSize = 14.sp),
            modifier = Modifier.padding(top = 8.dp)
        )
    }

    guidance.specialDay?.let {
        Text(
            text = it,
            style = TextStyle(color = BrandGreen, fontSize = 13.sp, fontWeight = FontWeight.Medium),
            modifier = Modifier.padding(top = 8.dp)
        )
    }

    guidance.focusToday?.let { Labeled("Focus today", it, TextPrimary) }

    guidance.weaknessAlert?.let {
        Text(
            text = it,
            style = TextStyle(color = Amber, fontSize = 13.sp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
                .background(Amber.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                .padding(10.dp)
        )
    }

    guidance.verse?.let { verse ->
        if (verse.arabic.isNotBlank()) {
            Text(
                text = verse.arabic,
                style = TextStyle(
                    color = TextPrimary,
                    fontSize = 22.sp,
                    lineHeight = 34.sp,
                    textDirection = TextDirection.Rtl,
                    textAlign = TextAlign.Start
                ),
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp)
            )
        }
        if (verse.translation.isNotBlank()) {
            Text(
                text = verse.translation,
                style = TextStyle(color = TextSecondary, fontSize = 13.sp),
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        if (verse.reference.isNotBlank()) {
            Text(
                text = verse.reference,
                style = TextStyle(color = TextMuted, fontSize = 11.sp),
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }

    guidance.hadith?.let { hadith ->
        val rtl = containsArabic(hadith.text)
        Text(
            text = hadith.text,
            style = TextStyle(
                color = TextPrimary,
                fontSize = if (rtl) 18.sp else 13.sp,
                textDirection = if (rtl) TextDirection.Rtl else TextDirection.Ltr,
                textAlign = TextAlign.Start
            ),
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp)
        )
        if (hadith.source.isNotBlank()) {
            Text(
                text = hadith.source,
                style = TextStyle(color = TextMuted, fontSize = 11.sp),
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }

    if (guidance.actionItems.isNotEmpty()) {
        Text(
            text = "Action items",
            style = TextStyle(color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(top = 14.dp)
        )
        guidance.actionItems.forEach {
            Text(
                text = "\u2022 $it",
                style = TextStyle(color = TextPrimary, fontSize = 13.sp),
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }

    val footer = buildList {
        PktClock.formatIso(guidance.generatedAt)?.let { add("Generated $it PKT") }
        state.error?.let { add("Could not refresh: $it") }
    }.joinToString(" \u00B7 ")
    if (footer.isNotEmpty()) {
        Text(
            text = footer,
            style = TextStyle(color = TextMuted, fontSize = 11.sp),
            modifier = Modifier.padding(top = 12.dp)
        )
    }
}

@Composable
private fun Labeled(label: String, text: String, color: Color) {
    Text(
        text = label,
        style = TextStyle(color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold),
        modifier = Modifier.padding(top = 10.dp)
    )
    Text(text = text, style = TextStyle(color = color, fontSize = 13.sp), modifier = Modifier.padding(top = 2.dp))
}
