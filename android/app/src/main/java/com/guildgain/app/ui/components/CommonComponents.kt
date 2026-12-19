package com.guildgain.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.guildgain.app.core.auth.RuntimeServerConfig
import com.guildgain.app.core.health.StrengthVolumeCalculator
import com.guildgain.app.core.theme.AmberXp
import com.guildgain.app.core.theme.CoralBurn
import com.guildgain.app.core.theme.EmeraldPrimary
import com.guildgain.app.core.theme.PurpleStrength
import com.guildgain.app.core.theme.TealSecondary
import java.util.Locale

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

fun sportAccent(sportCategory: String): Color = when (sportCategory) {
    "RUNNING" -> EmeraldPrimary
    "WALKING" -> TealSecondary
    "STRENGTH" -> PurpleStrength
    "CYCLING" -> CoralBurn
    "SWIMMING" -> TealSecondary
    else -> AmberXp
}

fun formatMetricValue(value: Double, metricType: String): String {
    return when (metricType) {
        "DISTANCE_KM" -> String.format(Locale.US, "%.1f km", value)
        "STEPS" -> String.format(Locale.US, "%,.0f steps", value)
        "VOLUME_KG" -> String.format(Locale.US, "%,.0f kg", value)
        "ACTIVE_MINUTES" -> String.format(Locale.US, "%.0f min", value)
        "CALORIES_KCAL" -> String.format(Locale.US, "%,.0f kcal", value)
        "WORKOUT_COUNT" -> String.format(Locale.US, "%.0f workouts", value)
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
    else -> ""
}

fun formatWinCondition(condition: String): String = when (condition) {
    "FIRST_TO_GOAL" -> "First to Goal"
    "MOST_IN_TIMEFRAME" -> "Most in Timeframe"
    "GOAL_COMPLETION" -> "Goal Completion"
    else -> condition
}

@Composable
fun GuildAvatar(
    name: String,
    avatarUrl: String?,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    accent: Color = MaterialTheme.colorScheme.primary,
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
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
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
                .background(accent.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = initials,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
        }
    }
}

@Composable
fun XpPill(
    xp: Int,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = AmberXp.copy(alpha = 0.16f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Star,
                contentDescription = null,
                tint = AmberXp,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = "$xp XP",
                style = MaterialTheme.typography.labelMedium,
                color = AmberXp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
fun SportCategoryChip(
    sportCategory: String,
    modifier: Modifier = Modifier,
) {
    val accent = sportAccent(sportCategory)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = accent.copy(alpha = 0.15f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = sportIcon(sportCategory),
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = sportCategory.lowercase().replace("_", " ").replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                fontWeight = FontWeight.SemiBold,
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
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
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
                Spacer(modifier = Modifier.height(6.dp))
                Button(onClick = onAction) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualStrengthLogSheet(
    onDismiss: () -> Unit,
    onSubmit: (exerciseName: String, sets: Int, reps: Int, weightKg: Double) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var exercise by remember { mutableStateOf("Barbell Squat") }
    var setsText by remember { mutableStateOf("4") }
    var repsText by remember { mutableStateOf("8") }
    var weightText by remember { mutableStateOf("80") }

    val sets = setsText.toIntOrNull() ?: 0
    val reps = repsText.toIntOrNull() ?: 0
    val weight = weightText.toDoubleOrNull() ?: 0.0
    val totalVolume = if (sets >= 1 && reps >= 1 && weight >= 0.0) {
        StrengthVolumeCalculator.totalVolumeKg(sets, reps, weight)
    } else {
        0.0
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Log Gym Volume",
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = "Quick fallback for strength sets since Health Connect does not always store per-set weights.",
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
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = repsText,
                    onValueChange = { repsText = it.filter(Char::isDigit) },
                    label = { Text("Reps") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = weightText,
                    onValueChange = { weightText = it },
                    label = { Text("kg") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = PurpleStrength.copy(alpha = 0.14f),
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
                        text = "Calculated Volume",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = formatMetricValue(totalVolume, "VOLUME_KG"),
                        style = MaterialTheme.typography.titleMedium,
                        color = PurpleStrength,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Button(
                onClick = {
                    if (exercise.isNotBlank() && totalVolume > 0.0) {
                        onSubmit(exercise.trim(), sets, reps, weight)
                        onDismiss()
                    }
                },
                enabled = exercise.isNotBlank() && totalVolume > 0.0,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text("Save Lift Volume")
            }
        }
    }
}
