package com.rm.kernel.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rm.kernel.data.schedule.RegenMode
import com.rm.kernel.config.BaseUrlProvider
import com.rm.kernel.data.schedule.ScheduleResponse
import com.rm.kernel.data.schedule.ScheduledTask
import com.rm.kernel.data.dashboard.PrayerStreak
import com.rm.kernel.ui.findActivity
import com.rm.kernel.ui.theme.BrandGreen
import com.rm.kernel.ui.theme.Card
import com.rm.kernel.ui.theme.TextMuted
import com.rm.kernel.ui.theme.TextPrimary
import com.rm.kernel.ui.theme.TextSecondary
import com.rm.kernel.util.PktClock
import kotlinx.coroutines.delay
import java.time.format.DateTimeFormatter
import java.util.Locale

private val Red = Color(0xFFEF4444)

/** Minutes since midnight in PKT, refreshed every 30 seconds so the "now" highlighting stays current. */
@Composable
private fun rememberPktMinutes(): Int {
    var minutes by remember { mutableIntStateOf(PktClock.nowMinutes()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            minutes = PktClock.nowMinutes()
        }
    }
    return minutes
}

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun TodayScreen(viewModel: TodayViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val streakState by viewModel.streak.collectAsStateWithLifecycle()
    val nowMinutes = rememberPktMinutes()
    val snackbarHostState = remember { SnackbarHostState() }

    // "Open" sends the user to the website page for an item (backend base URL + its href).
    val activity = LocalContext.current.findActivity()
    val baseUrl by remember { BaseUrlProvider.flow() }.collectAsStateWithLifecycle(initialValue = BaseUrlProvider.default)
    val openTask: (ScheduledTask) -> Unit = { task ->
        val url = buildOpenUrl(baseUrl, task.href)
        if (url == null || activity == null || !openInCustomTab(activity, url)) {
            viewModel.showMessage("Could not open this link.")
        }
    }

    // Refresh every time the app comes back to the foreground: items finished on the website
    // (the adhkar) are marked done by the server while the app is in the background.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshOnResume()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.message) {
        val message = state.message
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.consumeMessage()
        }
    }

    val schedule = state.schedule
    val isToday = PktClock.parseDate(schedule?.date) == PktClock.today()

    // Use server-provided groups when available, otherwise fall back to deriving from tasks
    val (groups, _) = remember(schedule) {
        if (schedule == null) {
            emptyList<TaskGroup<ScheduledTask>>() to false
        } else {
            buildScheduleGroups(
                tasks = schedule.tasks,
                visible = schedule.visible,
                upcoming = schedule.upcoming,
                missed = schedule.missed,
                done = schedule.done,
                skipped = schedule.skipped,
                commitments = schedule.commitments,
                notes = schedule.notes,
                timeOf = { it.time },
                priorityOf = { it.priority },
                timeLabelOf = { it.timeLabel }
            )
        }
    }
    val commitmentIds = remember(schedule) {
        schedule?.commitments?.mapNotNull { it.id.takeIf(String::isNotBlank) }?.toSet().orEmpty()
    }

    // The server says where "now" falls ("Asr to Maghrib", "Before Fajr", ...). That text is
    // only meaningful for today's live schedule, not for an offline copy or another date.
    val window = if (isToday && !state.fromCache) schedule?.currentPrayerWindow else null
    val windowName = windowStartName(window)
    val nextPrayerToday = remember(schedule?.prayerTimes, nowMinutes, isToday) {
        if (isToday) nextPrayer(schedule?.prayerTimes.orEmpty(), nowMinutes) else null
    }

    // A prayer time passing makes the server's window text stale: let the ViewModel refetch.
    LaunchedEffect(nowMinutes) { viewModel.onMinuteTick(nowMinutes) }

    val pullState = rememberPullRefreshState(
        refreshing = state.refreshing && !state.initialLoading,
        onRefresh = viewModel::refresh
    )

    Box(modifier = Modifier.fillMaxSize().pullRefresh(pullState)) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "header") {
                Header(
                    schedule = schedule,
                    savedAtMillis = state.savedAtMillis,
                    nowMinutes = nowMinutes,
                    canRegenerate = !state.fromCache && !state.initialLoading,
                    generating = state.generating,
                    onRegenerate = viewModel::regenerate
                )
            }

            item(key = "streak") { PrayerStreakCard(streakState.streak) }

            if (state.fromCache) {
                item(key = "offline") {
                    Banner(
                        "Offline: showing the saved schedule" +
                            (state.savedAtMillis?.let { " from ${PktClock.formatTime(it)} PKT" } ?: "") +
                            ". Read-only until you reconnect. Pull down to retry.",
                        Red
                    )
                }
            }
            if (schedule != null && !isToday) {
                item(key = "not-today") {
                    Banner("This schedule is for ${schedule.date.ifBlank { "an unknown date" }}, not today.", TextSecondary)
                }
            }
            if (!schedule?.generationError.isNullOrBlank()) {
                item(key = "generation-error") {
                    Banner("Schedule generation problem: ${friendlyReason(schedule?.generationError)}", Red)
                }
            }
            if (window != null || nextPrayerToday != null) {
                item(key = "prayer") { PrayerBanner(window, nextPrayerToday) }
            }

            when {
                state.initialLoading -> item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = BrandGreen)
                    }
                }

                groups.isEmpty() -> item(key = "empty") {
                    EmptyState(loadError = state.loadError)
                }

                else -> groups.forEachIndexed { groupIndex, group ->
                    item(key = "group-$groupIndex") {
                        Text(
                            text = group.label,
                            style = TextStyle(color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
                        )
                    }
                    itemsIndexed(group.tasks, key = { index, task -> "task-$groupIndex-$index-${task.id}" }) { _, task ->
                        val isCurrentPrayer = windowName != null &&
                            (task.kind == "prayer" || task.type == "prayer") &&
                            isPrayerNamed(windowName, task.timeLabel, task.title)
                        val dimmed = isToday && (parseHm(task.visibleAfter) ?: 0) > nowMinutes
                        val isCommitment = group.isCommitment ||
                            task.kind == "commitment" ||
                            (task.id.isNotBlank() && task.id in commitmentIds)
                        TaskCard(
                            task = task,
                            actions = availableActions(
                                task.kind, task.type, task.locked, task.status,
                                readOnly = state.fromCache,
                                hasHref = !task.href.isNullOrBlank(),
                                isCommitment = isCommitment
                            ),
                            isCurrentPrayer = isCurrentPrayer,
                            dimmed = dimmed,
                            busy = state.pending.containsKey(task.id),
                            isCommitment = isCommitment,
                            onAction = { action ->
                                if (action == TaskAction.Open) openTask(task) else viewModel.onAction(task, action)
                            }
                        )
                    }
                }
            }
        }

        PullRefreshIndicator(
            refreshing = state.refreshing && !state.initialLoading,
            state = pullState,
            modifier = Modifier.align(Alignment.TopCenter),
            backgroundColor = Card,
            contentColor = BrandGreen
        )
        SnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
    }

    state.confirm?.let { confirm ->
        AlertDialog(
            onDismissRequest = viewModel::dismissConfirm,
            containerColor = Card,
            title = { Text("Replace the current schedule?", color = TextPrimary) },
            text = { Text(confirm.prompt, color = TextSecondary) },
            confirmButton = {
                TextButton(onClick = viewModel::confirmRegenerate) { Text("Replace", color = BrandGreen) }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissConfirm) { Text("Cancel", color = TextSecondary) }
            }
        )
    }
}

@Composable
private fun PrayerStreakCard(streak: PrayerStreak?) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Card, RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        if (streak == null) {
            Text("Prayer streak", style = TextStyle(color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold))
            Text("Loading…", style = TextStyle(color = TextMuted, fontSize = 12.sp), modifier = Modifier.padding(top = 4.dp))
            return@Column
        }

        val activeColor = if (streak.todayQualified) BrandGreen else TextMuted
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(if (streak.todayQualified) Color(0xFF14532D) else Color(0xFF27272A), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("🔥", fontSize = 17.sp)
            }
            Column(modifier = Modifier.weight(1f).padding(start = 9.dp)) {
                Text(
                    "Prayer streak",
                    style = TextStyle(color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                )
                Text(
                    if (streak.todayQualified) {
                        "${streak.current} ${if (streak.current == 1) "day" else "days"} · Today qualified"
                    } else {
                        "${streak.todayPrayersDone}/5 prayers · Complete all five to qualify today"
                    },
                    style = TextStyle(color = activeColor, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                )
            }
            if (streak.isMock) {
                Text(
                    "Preview",
                    style = TextStyle(color = TextMuted, fontSize = 10.sp),
                    modifier = Modifier
                        .background(Color(0xFF27272A), RoundedCornerShape(8.dp))
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            streak.week.forEach { day ->
                val color = when (day.status) {
                    "qualified" -> BrandGreen
                    "frozen" -> Color(0xFF60A5FA)
                    "missed" -> Color(0xFFEF4444)
                    "today" -> Color(0xFFF59E0B)
                    else -> Color(0xFF3F3F46)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(9.dp).background(color, CircleShape))
                    Text(
                        day.weekday.take(1),
                        style = TextStyle(color = TextMuted, fontSize = 9.sp),
                        modifier = Modifier.padding(top = 3.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "🛡 ${streak.freeze.balance}/${streak.freeze.max} freezes",
                style = TextStyle(color = TextSecondary, fontSize = 11.sp)
            )
            if (streak.freeze.usedToday) {
                Text(
                    "Freeze protected yesterday",
                    style = TextStyle(color = Color(0xFF60A5FA), fontSize = 10.sp)
                )
            }
        }
    }
}

@Composable
private fun Header(
    schedule: ScheduleResponse?,
    savedAtMillis: Long?,
    nowMinutes: Int,
    canRegenerate: Boolean,
    generating: Boolean,
    onRegenerate: (RegenMode) -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = dateTitle(schedule?.date),
                style = TextStyle(color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            )
            val updated = savedAtMillis?.let { "Updated ${PktClock.formatTime(it)} PKT \u00B7 " }.orEmpty()
            Text(
                text = updated + "Now ${formatHm(nowMinutes)} PKT",
                style = TextStyle(color = TextMuted, fontSize = 12.sp)
            )
        }
        Box {
            OutlinedButton(onClick = { menuOpen = true }, enabled = canRegenerate && !generating) {
                if (generating) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = BrandGreen, strokeWidth = 2.dp)
                } else {
                    Text("Regenerate", color = TextPrimary)
                }
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text("Regenerate the whole day") },
                    onClick = {
                        menuOpen = false
                        onRegenerate(RegenMode.FullDay)
                    }
                )
                DropdownMenuItem(
                    text = { Text("Replan from now") },
                    onClick = {
                        menuOpen = false
                        onRegenerate(RegenMode.FromNow)
                    }
                )
            }
        }
    }
}

private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d MMM", Locale.ENGLISH)

private fun dateTitle(date: String?): String {
    val parsed = PktClock.parseDate(date) ?: return "Today"
    return parsed.format(dateFormatter)
}

@Composable
private fun PrayerBanner(window: String?, next: NextPrayer?) {
    val parts = listOfNotNull(
        window?.let { "Now: $it" },
        next?.let { "Next: ${it.name} at ${formatHm(it.minutes)}" }
    )
    if (parts.isEmpty()) return
    Text(
        text = parts.joinToString(" \u00B7 "),
        style = TextStyle(color = BrandGreen, fontSize = 13.sp, fontWeight = FontWeight.Medium),
        modifier = Modifier
            .fillMaxWidth()
            .background(Card, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    )
}

@Composable
private fun Banner(text: String, color: Color) {
    Text(
        text = text,
        style = TextStyle(color = color, fontSize = 12.sp),
        modifier = Modifier
            .fillMaxWidth()
            .background(Card, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    )
}

@Composable
private fun EmptyState(loadError: String?) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (loadError != null) {
            Text(
                text = "Could not load today's schedule.",
                style = TextStyle(color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            )
            Text(
                text = "$loadError. Pull down to try again.",
                style = TextStyle(color = TextMuted, fontSize = 12.sp),
                modifier = Modifier.padding(top = 4.dp)
            )
        } else {
            Text(
                text = "No schedule for today yet.",
                style = TextStyle(color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            )
            Text(
                text = "Use Regenerate to build one.",
                style = TextStyle(color = TextMuted, fontSize = 12.sp),
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}
