package com.guildgain.app.ui.components

import androidx.compose.foundation.border
import com.guildgain.app.core.theme.StatusErrorLight
import com.guildgain.app.core.theme.StatusErrorDark
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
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
import com.guildgain.app.core.network.dto.CompetitionTemplateDto
import com.guildgain.app.core.theme.CapsuleCobaltDark
import com.guildgain.app.core.theme.CapsuleCobaltInkDark
import com.guildgain.app.core.theme.CapsuleCobaltInkLight
import com.guildgain.app.core.theme.CapsuleCobaltLight
import com.guildgain.app.core.theme.CapsuleCoralDark
import com.guildgain.app.core.theme.CapsuleCoralInkDark
import com.guildgain.app.core.theme.CapsuleCoralInkLight
import com.guildgain.app.core.theme.CapsuleCoralLight
import com.guildgain.app.core.theme.CapsuleEmeraldDark
import com.guildgain.app.core.theme.CapsuleEmeraldInkDark
import com.guildgain.app.core.theme.CapsuleEmeraldInkLight
import com.guildgain.app.core.theme.CapsuleEmeraldLight
import com.guildgain.app.core.theme.CapsuleVioletDark
import com.guildgain.app.core.theme.CapsuleVioletInkDark
import com.guildgain.app.core.theme.CapsuleVioletInkLight
import com.guildgain.app.core.theme.CapsuleVioletLight
import com.guildgain.app.core.theme.GuildGainNumericStyles
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun isAppDarkTheme(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

enum class CapsuleTone { EMERALD, VIOLET, COBALT, CORAL }

data class CapsulePalette(val container: Color, val ink: Color, val medallion: Color)

@Composable
fun capsulePalette(tone: CapsuleTone): CapsulePalette {
    val dark = isAppDarkTheme()
    return when (tone) {
        CapsuleTone.EMERALD -> if (dark) {
            CapsulePalette(CapsuleEmeraldDark, CapsuleEmeraldInkDark, CapsuleEmeraldInkDark.copy(alpha = 0.16f))
        } else {
            CapsulePalette(CapsuleEmeraldLight, CapsuleEmeraldInkLight, CapsuleEmeraldInkLight.copy(alpha = 0.14f))
        }
        CapsuleTone.VIOLET -> if (dark) {
            CapsulePalette(CapsuleVioletDark, CapsuleVioletInkDark, CapsuleVioletInkDark.copy(alpha = 0.16f))
        } else {
            CapsulePalette(CapsuleVioletLight, CapsuleVioletInkLight, CapsuleVioletInkLight.copy(alpha = 0.14f))
        }
        CapsuleTone.COBALT -> if (dark) {
            CapsulePalette(CapsuleCobaltDark, CapsuleCobaltInkDark, CapsuleCobaltInkDark.copy(alpha = 0.16f))
        } else {
            CapsulePalette(CapsuleCobaltLight, CapsuleCobaltInkLight, CapsuleCobaltInkLight.copy(alpha = 0.14f))
        }
        CapsuleTone.CORAL -> if (dark) {
            CapsulePalette(CapsuleCoralDark, CapsuleCoralInkDark, CapsuleCoralInkDark.copy(alpha = 0.16f))
        } else {
            CapsulePalette(CapsuleCoralLight, CapsuleCoralInkLight, CapsuleCoralInkLight.copy(alpha = 0.14f))
        }
    }
}

fun sportTone(sportCategory: String): CapsuleTone = when (sportCategory.uppercase()) {
    "RUNNING" -> CapsuleTone.CORAL
    "WALKING" -> CapsuleTone.EMERALD
    "STRENGTH" -> CapsuleTone.VIOLET
    "CYCLING" -> CapsuleTone.COBALT
    "SWIMMING" -> CapsuleTone.COBALT
    else -> CapsuleTone.EMERALD
}

/**
 * Chunky sculptural goal dial inspired by tactile wearable hardware.
 * Features an open rounded arc with an orbital bead marker at the active tip.
 */
@Composable
fun SculpturalGoalDial(
    progress: Float,
    valueText: String,
    labelText: String,
    sublabelText: String? = null,
    modifier: Modifier = Modifier,
    size: Dp = 160.dp,
    strokeWidth: Dp = 20.dp,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.11f),
) {
    val clamped = progress.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = clamped,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "goal_dial",
    )

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f + 3.dp.toPx()
            val arcSize = Size(this.size.width - inset * 2f, this.size.height - inset * 2f)
            val topLeft = Offset(inset, inset)
            val startAngle = 135f
            val fullSweep = 270f

            drawArc(
                color = trackColor,
                startAngle = startAngle,
                sweepAngle = fullSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )

            val sweep = fullSweep * animated
            if (sweep > 0.5f) {
                drawArc(
                    color = accentColor,
                    startAngle = startAngle,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }

            // Bold solid orbital disc marker at the active tip (Fitbit-inspired)
            val radius = arcSize.width / 2f
            val tipAngleRad = ((startAngle + sweep) * PI / 180.0)
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val tip = Offset(
                x = center.x + (radius * cos(tipAngleRad)).toFloat(),
                y = center.y + (radius * sin(tipAngleRad)).toFloat(),
            )
            drawCircle(
                color = accentColor,
                radius = strokePx * 0.56f,
                center = tip,
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(horizontal = 24.dp),
        ) {
            Text(
                text = labelText,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                text = valueText,
                style = GuildGainNumericStyles.MetricLarge.copy(
                    fontSize = 30.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-1).sp,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            if (!sublabelText.isNullOrBlank()) {
                Text(
                    text = sublabelText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Borderless color-drenched metric capsule used in the pine-teal Today cockpit.
 */
@Composable
fun TonalMetricCapsule(
    icon: ImageVector,
    label: String,
    value: String,
    tone: CapsuleTone,
    modifier: Modifier = Modifier,
    subtext: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val palette = capsulePalette(tone)
    val dark = isAppDarkTheme()
    val recessedBg = if (dark) Color.Black.copy(alpha = 0.24f) else palette.ink.copy(alpha = 0.14f)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = MaterialTheme.shapes.medium,
        color = palette.container,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(42.dp)
                    .height(48.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(recessedBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = palette.ink,
                    modifier = Modifier.size(24.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = palette.ink.copy(alpha = 0.9f),
                    maxLines = 1,
                )
                Text(
                    text = value,
                    style = GuildGainNumericStyles.MetricSmall.copy(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtext.isNullOrBlank()) {
                    Text(
                        text = subtext,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Fitbit-style rounded-top obsidian sheet transition with crisp horizontal wavy strokes flanking the centered label.
 */
@Composable
fun OrganicWaveDivider(
    topColor: Color,
    bottomColor: Color,
    modifier: Modifier = Modifier,
    label: String? = null,
) {
    val waveColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(topColor),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
            color = bottomColor,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                WavyRuleSegment(
                    color = waveColor,
                    modifier = Modifier
                        .weight(1f)
                        .height(10.dp),
                )
                if (!label.isNullOrBlank()) {
                    Text(
                        text = label.uppercase(),
                        style = GuildGainNumericStyles.Eyebrow.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    WavyRuleSegment(
                        color = waveColor,
                        modifier = Modifier
                            .weight(1f)
                            .height(10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun WavyRuleSegment(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val midY = h / 2f
        val amp = h * 0.28f
        val wavelength = 22.dp.toPx()
        val path = Path().apply {
            moveTo(0f, midY)
            val steps = 48
            for (i in 1..steps) {
                val x = (i.toFloat() / steps) * w
                val y = midY + sin((x / wavelength) * 2f * PI.toFloat()) * amp
                lineTo(x, y)
            }
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
        )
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
    progress: Float? = null,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    delta: Int? = null,
) {
    val ink = capsulePalette(tone).ink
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
    val dark = isAppDarkTheme()
    val color = when {
        percent > 0 -> if (dark) Color(0xFF4ADE80) else Color(0xFF15803D)
        percent < 0 -> if (dark) StatusErrorDark else StatusErrorLight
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

@Composable
fun ArenaSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title.uppercase(),
            style = GuildGainNumericStyles.Eyebrow.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        trailing?.invoke()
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
