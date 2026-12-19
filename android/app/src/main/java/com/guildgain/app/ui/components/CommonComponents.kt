package com.guildgain.app.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Pool
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.guildgain.app.core.auth.RuntimeServerConfig
import com.guildgain.app.core.health.StrengthVolumeCalculator
import com.guildgain.app.core.prefs.UnitSystem
import com.guildgain.app.core.theme.AmberGold
import com.guildgain.app.core.theme.GuildGainNumericStyles
import java.util.Locale

private const val KM_TO_MI = 0.621371
private const val KG_TO_LB = 2.20462

fun formatDistanceValue(km: Double, unitSystem: UnitSystem = UnitSystem.METRIC): String =
    if (unitSystem == UnitSystem.IMPERIAL) {
        String.format(Locale.US, "%.1f mi", km * KM_TO_MI)
    } else {
        String.format(Locale.US, "%.1f km", km)
    }

fun formatWeightValue(kg: Double, unitSystem: UnitSystem = UnitSystem.METRIC): String =
    if (unitSystem == UnitSystem.IMPERIAL) {
        String.format(Locale.US, "%,.0f lb", kg * KG_TO_LB)
    } else {
        String.format(Locale.US, "%,.0f kg", kg)
    }

fun resolveAvatarUrl(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    return if (raw.startsWith("http://") || raw.startsWith("https://")) {
        raw
    } else {
        "${RuntimeServerConfig.apiBaseUrl.trimEnd('/')}/${raw.trimStart('/')}"
    }
}

fun sportIcon(sportCategory: String): ImageVector = when (sportCategory) {
    "RUNNING" -> Icons.AutoMirrored.Rounded.DirectionsRun
    "WALKING" -> Icons.AutoMirrored.Rounded.DirectionsWalk
    "STRENGTH" -> Icons.Rounded.FitnessCenter
    "CYCLING" -> Icons.AutoMirrored.Rounded.DirectionsBike
    "SWIMMING" -> Icons.Rounded.Pool
    else -> Icons.Rounded.Star
}

@Composable
fun sportAccent(@Suppress("UNUSED_PARAMETER") sportCategory: String): Color =
    MaterialTheme.colorScheme.primary

fun formatMetricValue(
    value: Double,
    metricType: String,
    unitLabel: String? = null,
    unitSystem: UnitSystem = UnitSystem.METRIC,
): String {
    val custom = unitLabel?.trim()
    if (!custom.isNullOrEmpty()) {
        val numberStr = if (value % 1.0 == 0.0 || kotlin.math.abs(value) >= 100.0) {
            String.format(Locale.US, "%,.0f", value)
        } else {
            String.format(Locale.US, "%.1f", value)
        }
        return "$numberStr $custom"
    }
    return when (metricType) {
        "DISTANCE_KM" -> formatDistanceValue(value, unitSystem)
        "STEPS" -> String.format(Locale.US, "%,.0f steps", value)
        "VOLUME_KG" -> formatWeightValue(value, unitSystem)
        "ACTIVE_MINUTES" -> String.format(Locale.US, "%.0f min", value)
        "CALORIES_KCAL" -> String.format(Locale.US, "%,.0f kcal", value)
        "WORKOUT_COUNT" -> String.format(Locale.US, "%.0f workouts", value)
        "REPS" -> String.format(Locale.US, "%,.0f reps", value)
        "DURATION_SECONDS" -> String.format(Locale.US, "%,.0f s", value)
        "CUSTOM_POINTS" -> String.format(Locale.US, if (value % 1.0 == 0.0) "%,.0f pts" else "%,.1f pts", value)
        else -> String.format(Locale.US, "%.1f", value)
    }
}

fun formatMetricShort(metricType: String): String = when (metricType) {
    "DISTANCE_KM" -> "km"
    "STEPS" -> "steps"
    "VOLUME_KG" -> "kg"
    "ACTIVE_MINUTES" -> "min"
    "CALORIES_KCAL" -> "kcal"
    "WORKOUT_COUNT" -> "sessions"
    "REPS" -> "reps"
    "DURATION_SECONDS" -> "s"
    "CUSTOM_POINTS" -> "pts"
    else -> ""
}

fun formatWinCondition(condition: String): String = when (condition) {
    "FIRST_TO_GOAL" -> "First to Goal"
    "MOST_IN_TIMEFRAME" -> "Most in Timeframe"
    "GOAL_COMPLETION" -> "Goal Completion"
    "DAILY_QUOTA_STREAK" -> "Daily Quota Streak"
    "LAST_STANDING" -> "Last Standing"
    "MULTI_METRIC_POINTS" -> "Multi-Metric Points"
    else -> condition
}

@Composable
fun HairlineSectionCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Column(content = content)
    }
}

@Composable
fun SkeletonBox(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 6.dp,
) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.5f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 800),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeleton_alpha",
    )
    Box(
        modifier = modifier
            .alpha(alpha)
            .clip(RoundedCornerShape(cornerRadius))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    )
}

@Composable
fun HomeSkeleton(
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SkeletonBox(Modifier.width(120.dp).height(12.dp))
            SkeletonBox(Modifier.width(96.dp).height(26.dp))
            SkeletonBox(Modifier.width(190.dp).height(12.dp))
        }
        HairlineSectionCard {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SkeletonBox(Modifier.width(140.dp).height(14.dp))
                SkeletonBox(Modifier.width(64.dp).height(28.dp), cornerRadius = 8.dp)
            }
        }
        HairlineSectionCard {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    SkeletonBox(Modifier.width(160.dp).height(20.dp))
                    SkeletonBox(Modifier.width(68.dp).height(20.dp))
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SkeletonBox(Modifier.size(104.dp), cornerRadius = 52.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SkeletonBox(Modifier.width(128.dp).height(22.dp))
                        SkeletonBox(Modifier.width(104.dp).height(12.dp))
                        SkeletonBox(Modifier.width(96.dp).height(34.dp), cornerRadius = 10.dp)
                    }
                }
            }
        }
        HairlineSectionCard {
            repeat(3) { idx ->
                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SkeletonBox(Modifier.width(132.dp).height(14.dp))
                        SkeletonBox(Modifier.width(88.dp).height(10.dp))
                    }
                    SkeletonBox(Modifier.width(52.dp).height(12.dp))
                }
            }
        }
    }
}

@Composable
fun CompetitionDetailSkeleton(
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        HairlineSectionCard {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SkeletonBox(Modifier.width(80.dp).height(20.dp))
                SkeletonBox(Modifier.width(200.dp).height(22.dp))
                SkeletonBox(Modifier.fillMaxWidth().height(12.dp))
                SkeletonBox(Modifier.width(140.dp).height(36.dp), cornerRadius = 10.dp)
            }
        }
        HairlineSectionCard {
            repeat(4) { idx ->
                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SkeletonBox(Modifier.size(36.dp), cornerRadius = 18.dp)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SkeletonBox(Modifier.width(120.dp).height(12.dp))
                        SkeletonBox(Modifier.fillMaxWidth().height(6.dp), cornerRadius = 3.dp)
                    }
                }
            }
        }
    }
}

@Composable
fun GuildAvatar(
    name: String,
    avatarUrl: String?,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    @Suppress("UNUSED_PARAMETER") accent: Color = MaterialTheme.colorScheme.primary,
) {
    val resolved = resolveAvatarUrl(avatarUrl)
    if (resolved != null) {
        AsyncImage(
            model = resolved,
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
        )
    } else {
        val initials = name.trim()
            .split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "G" }
        Box(
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = initials,
                style = GuildGainNumericStyles.MetricSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun XpPill(
    xp: Int,
    modifier: Modifier = Modifier,
) {
    // Amber reserved strictly for 1st-place rank and XP awards
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "$xp XP",
                style = GuildGainNumericStyles.MetricSmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
fun SportCategoryChip(
    sportCategory: String,
    modifier: Modifier = Modifier,
) {
    // Quiet monochrome hairline chip (reserves teal for active progress, amber for 1st/XP)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = sportCategory.lowercase().replace("_", " ").replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
fun EmptyStateCard(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    HairlineSectionCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(999.dp),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualStrengthLogSheet(
    unitSystem: UnitSystem = UnitSystem.METRIC,
    onDismiss: () -> Unit,
    onSubmit: (exerciseName: String, sets: Int, reps: Int, weightKg: Double) -> Unit,
) {
    val isImperial = unitSystem == UnitSystem.IMPERIAL
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var exercise by remember { mutableStateOf("Barbell Squat") }
    var setsText by remember { mutableStateOf("4") }
    var repsText by remember { mutableStateOf("8") }
    var weightText by remember { mutableStateOf(if (isImperial) "175" else "80") }

    val sets = setsText.toIntOrNull() ?: 0
    val reps = repsText.toIntOrNull() ?: 0
    val enteredWeight = weightText.toDoubleOrNull() ?: 0.0
    val weightKg = if (isImperial) enteredWeight / KG_TO_LB else enteredWeight
    val totalVolume = if (sets >= 1 && reps >= 1 && weightKg >= 0.0) {
        StrengthVolumeCalculator.totalVolumeKg(sets, reps, weightKg)
    } else {
        0.0
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Log strength volume",
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = "Manual entry for sets, reps, and weight when Health Connect does not provide per-set strength data.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = exercise,
                onValueChange = { exercise = it },
                label = { Text("Exercise") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = setsText,
                    onValueChange = { setsText = it.filter(Char::isDigit) },
                    label = { Text("Sets") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = repsText,
                    onValueChange = { repsText = it.filter(Char::isDigit) },
                    label = { Text("Reps") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = weightText,
                    onValueChange = { weightText = it },
                    label = { Text(if (isImperial) "lb" else "kg") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.weight(1f),
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Calculated volume",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = formatMetricValue(totalVolume, "VOLUME_KG", null, unitSystem),
                        style = GuildGainNumericStyles.MetricMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Button(
                onClick = {
                    if (exercise.isNotBlank() && totalVolume > 0.0) {
                        val roundedKg = kotlin.math.round(weightKg * 100.0) / 100.0
                        onSubmit(exercise.trim(), sets, reps, roundedKg)
                        onDismiss()
                    }
                },
                enabled = exercise.isNotBlank() && totalVolume > 0.0,
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Save workout")
            }
        }
    }
}

@Suppress("unused")
private val unusedAmberCheck = AmberGold
