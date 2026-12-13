package com.reader.app.features.library.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.reader.app.data.goal.GoalProgress
import com.reader.app.features.library.theme.LibraryTypography
import com.reader.app.features.library.theme.getLibraryColors
import kotlin.math.roundToInt

@Composable
fun ReadingGoalRing(
    goalProgress: GoalProgress,
    modifier: Modifier = Modifier,
    onGoalClick: (() -> Unit)? = null,
    onSettingsClick: (() -> Unit)? = null,
    size: Dp = 140.dp,
) {
    val colors = getLibraryColors()
    val strokeWidth = 10.dp
    val progress = goalProgress.progress.coerceIn(0f, 1f)
    val ringColor = if (goalProgress.goalReached) colors.goalReached else colors.primary

    Column(
        modifier = modifier
            .background(colors.surfaceElevated, RoundedCornerShape(12.dp))
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Daily Reading Goal",
                    style = LibraryTypography.titleMedium.copy(color = colors.onSurface),
                )
                Text(
                    text = goalProgress.bookTitle.ifBlank { "Keep reading" },
                    style = LibraryTypography.bodySmall.copy(color = colors.onSurfaceVariant),
                    maxLines = 1,
                )
            }
            if (onSettingsClick != null) {
                IconButton(onClick = onSettingsClick) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = "Goal settings",
                        tint = colors.onSurfaceVariant,
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .size(size)
                .then(
                    if (onGoalClick != null) Modifier.clickable { onGoalClick() } else Modifier
                ),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(size)) {
                val stroke = strokeWidth.toPx()
                val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
                val topLeft = androidx.compose.ui.geometry.Offset(stroke / 2f, stroke / 2f)
                drawArc(
                    color = colors.progressBackground,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "${goalProgress.progressPercent}%",
                    style = LibraryTypography.headlineSmall.copy(color = ringColor),
                )
                Text(
                    text = goalProgress.progressText,
                    style = LibraryTypography.labelSmall.copy(color = colors.onSurfaceVariant),
                )
                if (goalProgress.streakCount > 0) {
                    Text(
                        text = goalProgress.streakText,
                        style = LibraryTypography.labelSmall.copy(color = colors.accent),
                    )
                }
            }
        }

        Text(
            text = goalProgress.statusText,
            style = LibraryTypography.bodySmall.copy(color = colors.onSurfaceVariant),
        )
    }
}

@Composable
fun CompactReadingGoalRing(
    goalProgress: GoalProgress,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val colors = getLibraryColors()
    Row(
        modifier = modifier
            .background(colors.surfaceElevated, RoundedCornerShape(8.dp))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "${goalProgress.progressPercent}%",
            style = LibraryTypography.titleMedium.copy(color = colors.primary),
        )
        Column {
            Text(
                text = goalProgress.progressText,
                style = LibraryTypography.labelMedium.copy(color = colors.onSurface),
            )
            Text(
                text = goalProgress.statusText,
                style = LibraryTypography.labelSmall.copy(color = colors.onSurfaceVariant),
            )
        }
    }
}

@Composable
fun GoalSettingDialog(
    currentGoalMinutes: Int,
    currentReminderTimeMinutes: Int,
    onConfirm: (Int, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var goalMinutes by remember { mutableStateOf(currentGoalMinutes.coerceIn(5, 120)) }
    var reminderText by remember { mutableStateOf(currentReminderTimeMinutes.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Reading Goal",
                style = LibraryTypography.titleLarge.copy(color = getLibraryColors().onSurface),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Daily goal: $goalMinutes minutes",
                    style = LibraryTypography.bodyMedium,
                )
                Slider(
                    value = goalMinutes.toFloat(),
                    onValueChange = { goalMinutes = it.roundToInt().coerceIn(5, 120) },
                    valueRange = 5f..120f,
                    steps = 22,
                )
                OutlinedTextField(
                    value = reminderText,
                    onValueChange = { reminderText = it.filter { char -> char.isDigit() }.take(4) },
                    label = { Text("Reminder time (minutes from midnight)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val reminder = reminderText.toIntOrNull()?.coerceIn(0, 1439) ?: currentReminderTimeMinutes
                    onConfirm(goalMinutes, reminder)
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
