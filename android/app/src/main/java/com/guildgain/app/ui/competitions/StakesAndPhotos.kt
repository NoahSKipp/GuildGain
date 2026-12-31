package com.guildgain.app.ui.competitions

import com.guildgain.app.ui.components.selectedChipColors
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.guildgain.app.ui.components.HairlineSectionCard

val PHOTO_POLICIES = listOf("NONE", "EVERY_LOG", "WEEKLY", "MONTHLY")
val STAKE_TYPES = listOf("XP_ONLY", "CUSTOM", "MONEY")

fun photoPolicyLabel(policy: String): String = when (policy) {
    "EVERY_LOG" -> "Every log"
    "WEEKLY" -> "Weekly"
    "MONTHLY" -> "Monthly"
    else -> "Not required"
}

fun stakeTypeLabel(type: String): String = when (type) {
    "CUSTOM" -> "Custom prize / penalty"
    "MONEY" -> "Money"
    else -> "XP only"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StakesAndPhotosSection(
    photoPolicy: String,
    onPhotoPolicyChange: (String) -> Unit,
    stakeType: String,
    onStakeTypeChange: (String) -> Unit,
    prizeText: String,
    onPrizeTextChange: (String) -> Unit,
    penaltyText: String,
    onPenaltyTextChange: (String) -> Unit,
    stakeAmountText: String,
    onStakeAmountTextChange: (String) -> Unit,
    stakeCurrency: String,
    onStakeCurrencyChange: (String) -> Unit,
) {
    HairlineSectionCard {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Progress photos", style = MaterialTheme.typography.titleSmall)
            Text(
                text = "Require everyone to post a photo to keep their logs valid.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PHOTO_POLICIES.forEach { policy ->
                    FilterChip(
                        colors = selectedChipColors(),
                        selected = photoPolicy == policy,
                        onClick = { onPhotoPolicyChange(policy) },
                        label = { Text(photoPolicyLabel(policy)) },
                    )
                }
            }
        }
    }

    HairlineSectionCard {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Stakes", style = MaterialTheme.typography.titleSmall)
            Text(
                text = when (stakeType) {
                    "CUSTOM" -> "Set your own prize and penalty. Players can suggest more and you approve them."
                    "MONEY" -> "Players agree to pay the winner if they lose. Payment happens outside the app."
                    else -> "Winners earn XP only."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                STAKE_TYPES.forEach { type ->
                    FilterChip(
                        colors = selectedChipColors(),
                        selected = stakeType == type,
                        onClick = { onStakeTypeChange(type) },
                        label = { Text(stakeTypeLabel(type)) },
                    )
                }
            }

            if (stakeType == "CUSTOM") {
                OutlinedTextField(
                    value = prizeText,
                    onValueChange = { onPrizeTextChange(it.take(200)) },
                    label = { Text("Prize (e.g. loser buys dinner)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = penaltyText,
                    onValueChange = { onPenaltyTextChange(it.take(200)) },
                    label = { Text("Penalty (e.g. 50 burpees on camera)") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (stakeType == "MONEY") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = stakeAmountText,
                        onValueChange = { onStakeAmountTextChange(it.filter { c -> c.isDigit() || c == '.' }.take(9)) },
                        label = { Text("Amount each") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = stakeCurrency,
                        onValueChange = { onStakeCurrencyChange(it.uppercase().take(4)) },
                        label = { Text("Currency") },
                        singleLine = true,
                        modifier = Modifier.weight(0.6f),
                    )
                }
                Text(
                    text = "Everyone who joins confirms they'll pay the winner this amount if they lose. GuildGain never handles money.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
