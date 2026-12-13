package com.rm.kernel.ui.today

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rm.kernel.data.schedule.ScheduledTask
import com.rm.kernel.ui.theme.BrandGreen
import com.rm.kernel.ui.theme.Card
import com.rm.kernel.ui.theme.TextMuted
import com.rm.kernel.ui.theme.TextPrimary
import com.rm.kernel.ui.theme.TextSecondary

private val Amber = Color(0xFFF59E0B)
private val Red = Color(0xFFEF4444)

@Composable
fun TaskCard(
    task: ScheduledTask,
    actions: List<TaskAction>,
    isCurrentPrayer: Boolean,
    dimmed: Boolean,
    busy: Boolean,
    isCommitment: Boolean = false,
    onAction: (TaskAction) -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    val finished = task.status == "done" || task.status == "skipped"
    val enforcedActions = enforceTaskCardActions(task, actions, isCommitment)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (dimmed) 0.55f else 1f)
            .background(Card, shape)
            .then(if (isCurrentPrayer) Modifier.border(BorderStroke(2.dp, BrandGreen), shape) else Modifier)
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = timeText(task),
                style = TextStyle(color = TextSecondary, fontSize = 12.sp)
            )
            ProvinceChip(task.province)
        }

        Text(
            text = task.title.ifBlank { "Untitled" },
            style = TextStyle(
                color = if (finished) TextMuted else TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                textDecoration = if (finished) TextDecoration.LineThrough else null
            ),
            modifier = Modifier.padding(top = 6.dp)
        )

        val description = friendlyReason(task.description).orEmpty()
        if (description.isNotBlank()) {
            Text(
                text = description,
                style = TextStyle(color = TextMuted, fontSize = 12.sp),
                modifier = Modifier.padding(top = 2.dp)
            )
        }

        if (task.status == "rescheduled" && !task.originalTime.isNullOrBlank()) {
            Text(
                text = "Moved from ${task.originalTime}",
                style = TextStyle(color = Amber, fontSize = 11.sp),
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (isCurrentPrayer && task.status != "done" && !task.onTimeUntil.isNullOrBlank()) {
            Text(
                text = "On time until ${task.onTimeUntil}",
                style = TextStyle(color = BrandGreen, fontSize = 11.sp),
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusLabel(task, isCommitment = isCommitment)
            enforcedActions.forEach { action ->
                ActionButton(action = action, enabled = !busy, onClick = { onAction(action) })
            }
        }
    }
}

private fun enforceTaskCardActions(
    task: ScheduledTask,
    actions: List<TaskAction>,
    isCommitment: Boolean
): List<TaskAction> {
    if (task.locked || task.kind == "commitment" || isCommitment) return emptyList()
    val hasHref = !task.href.isNullOrBlank()
    return if (hasHref) {
        actions.map { if (it == TaskAction.Done) TaskAction.Open else it }.distinct()
    } else {
        actions.filterNot { it == TaskAction.Open }
    }
}

private fun timeText(task: ScheduledTask): String {
    val start = task.startTime?.takeIf { it.isNotBlank() } ?: task.time
    val range = if (!task.endTime.isNullOrBlank()) "$start\u2013${task.endTime}" else start
    val minutes = task.plannedMinutes?.let { " \u00B7 $it min" }.orEmpty()
    return range + minutes
}

@Composable
private fun StatusLabel(task: ScheduledTask, isCommitment: Boolean = false) {
    val locked = task.locked || task.kind == "commitment" || isCommitment
    when {
        task.status == "done" -> Text("\u2713 Done", style = TextStyle(color = BrandGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold))
        task.status == "skipped" -> Text("Skipped", style = TextStyle(color = TextMuted, fontSize = 12.sp))
        task.status == "missed" -> Text(
            "MISSED",
            style = TextStyle(color = Red, fontSize = 11.sp, fontWeight = FontWeight.Bold),
            modifier = Modifier
                .background(Red.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        )
        task.status == "rescheduled" -> Text("Rescheduled", style = TextStyle(color = Amber, fontSize = 12.sp))
        locked -> Text("Fixed", style = TextStyle(color = TextMuted, fontSize = 12.sp))
    }
}

@Composable
private fun ActionButton(action: TaskAction, enabled: Boolean, onClick: () -> Unit) {
    val padding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
    when (action) {
        TaskAction.Done -> Button(
            onClick = onClick,
            enabled = enabled,
            contentPadding = padding,
            colors = ButtonDefaults.buttonColors(containerColor = BrandGreen)
        ) {
            Text("Done", color = Color(0xFF09090B), fontSize = 13.sp)
        }
        TaskAction.Open -> Button(
            onClick = onClick,
            enabled = enabled,
            contentPadding = padding,
            colors = ButtonDefaults.buttonColors(containerColor = BrandGreen)
        ) {
            Text("Open", color = Color(0xFF09090B), fontSize = 13.sp)
        }
        TaskAction.Skip -> OutlinedButton(onClick = onClick, enabled = enabled, contentPadding = padding) {
            Text("Skip", color = TextPrimary, fontSize = 13.sp)
        }
        TaskAction.Undo -> OutlinedButton(onClick = onClick, enabled = enabled, contentPadding = padding) {
            Text("Undo", color = TextPrimary, fontSize = 13.sp)
        }
    }
}

/** Province colours. An unknown province gets a neutral grey rather than a guess. */
private fun provinceColor(slug: String): Color = when (slug.lowercase()) {
    "faith" -> Color(0xFF7C3AED)
    "personal" -> Color(0xFF2563EB)
    "wealth" -> Color(0xFF059669)
    "roadmap" -> Color(0xFFD97706)
    "relationships" -> Color(0xFFDC2626)
    "work" -> Color(0xFF0891B2)
    "sk" -> Color(0xFF22C55E)
    else -> Color(0xFF71717A)
}

private fun provinceLabel(slug: String): String = when (slug.lowercase()) {
    "" -> ""
    "sk" -> "Learning"
    else -> slug.replaceFirstChar { it.uppercase() }
}

@Composable
private fun ProvinceChip(slug: String) {
    val label = provinceLabel(slug)
    if (label.isEmpty()) return
    Text(
        text = label,
        style = TextStyle(color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Medium),
        modifier = Modifier
            .background(provinceColor(slug), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}
