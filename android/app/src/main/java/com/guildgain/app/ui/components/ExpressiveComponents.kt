package com.guildgain.app.ui.components

import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guildgain.app.core.theme.CapsuleCobaltInkDark
import com.guildgain.app.core.theme.CapsuleCobaltInkLight
import com.guildgain.app.core.theme.CapsuleCoralInkDark
import com.guildgain.app.core.theme.CapsuleCoralInkLight
import com.guildgain.app.core.theme.CapsuleEmeraldInkDark
import com.guildgain.app.core.theme.CapsuleEmeraldInkLight
import com.guildgain.app.core.theme.CapsuleVioletInkDark
import com.guildgain.app.core.theme.CapsuleVioletInkLight
import com.guildgain.app.core.theme.GuildGainNumericStyles

@Composable
fun isAppDarkTheme(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

enum class CapsuleTone { EMERALD, VIOLET, COBALT, CORAL }

@Composable
fun capsuleInk(tone: CapsuleTone): Color {
    val dark = isAppDarkTheme()
    return when (tone) {
        CapsuleTone.EMERALD -> if (dark) CapsuleEmeraldInkDark else CapsuleEmeraldInkLight
        CapsuleTone.VIOLET -> if (dark) CapsuleVioletInkDark else CapsuleVioletInkLight
        CapsuleTone.COBALT -> if (dark) CapsuleCobaltInkDark else CapsuleCobaltInkLight
        CapsuleTone.CORAL -> if (dark) CapsuleCoralInkDark else CapsuleCoralInkLight
    }
}

enum class PunchDotState { CLEARED, TODAY_ACTIVE, TODAY_PENDING, EMPTY, FUTURE }

data class PunchCardCell(
    val key: String,
    val state: PunchDotState,
)

/**
 * Tactile dot-matrix punch card inspired by the Hevy year-in-review habit matrix.
 */
@Composable
fun PunchCardDotGrid(
    cells: List<PunchCardCell>,
    columns: Int,
    modifier: Modifier = Modifier,
    columnHeaders: List<String>? = null,
    title: String? = null,
    summaryLabel: String? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    todayColor: Color = MaterialTheme.colorScheme.secondary,
    dotSize: Dp = 10.dp,
    spacing: Dp = 6.dp,
) {
    val emptyColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.11f)
    val futureColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
    val rows = remember(cells, columns) { cells.chunked(columns.coerceAtLeast(1)) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (!title.isNullOrBlank() || !summaryLabel.isNullOrBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!title.isNullOrBlank()) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (!summaryLabel.isNullOrBlank()) {
                    Text(
                        text = summaryLabel,
                        style = GuildGainNumericStyles.MetricSmall,
                        color = accentColor,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        if (columnHeaders != null && columnHeaders.size == columns) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                columnHeaders.forEach { label ->
                    Box(
                        modifier = Modifier.width(dotSize.coerceAtLeast(16.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = GuildGainNumericStyles.MetricSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
            rows.forEach { rowCells ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (colIdx in 0 until columns) {
                        val cell = rowCells.getOrNull(colIdx)
                        if (cell == null) {
                            Spacer(modifier = Modifier.size(dotSize))
                        } else {
                            Box(
                                modifier = Modifier.width(
                                    if (columnHeaders != null && columnHeaders.size == columns) {
                                        dotSize.coerceAtLeast(16.dp)
                                    } else {
                                        dotSize
                                    },
                                ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Canvas(modifier = Modifier.size(dotSize)) {
                                    val r = size.minDimension / 2f
                                    val center = Offset(size.width / 2f, size.height / 2f)
                                    when (cell.state) {
                                        PunchDotState.CLEARED -> {
                                            drawCircle(color = accentColor, radius = r, center = center)
                                        }
                                        PunchDotState.TODAY_ACTIVE -> {
                                            drawCircle(color = todayColor, radius = r * 0.65f, center = center)
                                            drawCircle(
                                                color = todayColor,
                                                radius = r - 1.dp.toPx(),
                                                center = center,
                                                style = Stroke(width = 1.6.dp.toPx()),
                                            )
                                        }
                                        PunchDotState.TODAY_PENDING -> {
                                            drawCircle(color = emptyColor, radius = r * 0.55f, center = center)
                                            drawCircle(
                                                color = todayColor,
                                                radius = r - 1.dp.toPx(),
                                                center = center,
                                                style = Stroke(width = 1.5.dp.toPx()),
                                            )
                                        }
                                        PunchDotState.EMPTY -> {
                                            drawCircle(color = emptyColor, radius = r * 0.8f, center = center)
                                        }
                                        PunchDotState.FUTURE -> {
                                            drawCircle(color = futureColor, radius = r * 0.65f, center = center)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * GuildGain's original 2x2 Daily Pulse tile: elevated surface, bold 44dp tinted squircle icon badge
 * with crisp 24dp vector icon, large tabular value, and optional bottom 4dp accent progress bar.
 */
@Composable
fun DailyVitalTile(
    icon: ImageVector,
    value: String,
    caption: String,
    tone: CapsuleTone,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    progress: Float? = null,
    delta: Int? = null,
) {
    val ink = capsuleInk(tone)
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            // The tile driving the week chart gets the stronger outline.
            .border(
                1.dp,
                if (selected) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.outlineVariant,
                MaterialTheme.shapes.medium,
            )
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(imageVector = icon, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
            Spacer(Modifier.weight(1f))
            // Holds the pill's height so tiles with and without one line up.
            Box(Modifier.height(22.dp), contentAlignment = Alignment.Center) {
                delta?.let { DeltaPill(it) }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            caption,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
        // Tiles without a goal keep the space, so all four stay the same height.
        Box(
            Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(CircleShape)
                .background(if (progress != null) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f) else Color.Transparent),
        ) {
            if (progress != null && progress > 0f) {
                Box(Modifier.fillMaxWidth(progress.coerceIn(0.05f, 1f)).height(3.dp).clip(CircleShape).background(ink))
            }
        }
    }
}

/** Today against the 7-day average: green above, red below. */
@Composable
private fun DeltaPill(percent: Int) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val color = when {
        percent > 0 -> if (dark) Color(0xFF4ADE80) else Color(0xFF15803D)
        percent < 0 -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .clip(MaterialTheme.shapes.extraSmall)
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (percent != 0) {
            Icon(
                if (percent > 0) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(12.dp),
            )
        }
        Text(
            if (percent > 0) "+$percent%" else "$percent%",
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
        )
    }
}

/**
 * Shared metric-aware quick-log sheet used by both Today and Competition Detail screens.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SharedQuickMetricLogSheet(
    metricType: String,
    unitLabel: String?,
    defaultExercise: String?,
    defaultValue: Double?,
    onDismiss: () -> Unit,
    onSubmit: (exerciseName: String?, value: Double) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val displayUnit = unitLabel?.takeIf { it.isNotBlank() } ?: metricType.replace("_", " ").lowercase()
    var exercise by remember(metricType, defaultExercise) {
        mutableStateOf(defaultExercise ?: if (metricType == "REPS") displayUnit.replaceFirstChar { it.uppercase() } else "")
    }
    var valueText by remember(metricType, defaultValue) {
        mutableStateOf(
            defaultValue?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }
                ?: if (metricType == "REPS") "10" else "1",
        )
    }
    val parsed = valueText.toDoubleOrNull() ?: 0.0

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Log $displayUnit",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            )
            if (metricType == "REPS" || metricType == "DURATION_SECONDS" || !defaultExercise.isNullOrBlank()) {
                OutlinedTextField(
                    value = exercise,
                    onValueChange = { exercise = it },
                    label = { Text("Exercise") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            OutlinedTextField(
                value = valueText,
                onValueChange = { valueText = it },
                label = { Text(displayUnit.replaceFirstChar { c -> c.uppercase() }) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    if (parsed > 0.0) {
                        onSubmit(exercise.trim().ifBlank { null }, parsed)
                        onDismiss()
                    }
                },
                enabled = parsed > 0.0,
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                Text("Save progress")
            }
        }
    }
}
