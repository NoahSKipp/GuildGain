package com.guildgain.app.ui.competitions

import com.guildgain.app.ui.components.selectedChipColors
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.guildgain.app.core.network.dto.CompetitionDetailDto
import com.guildgain.app.ui.components.TitledSection
import com.guildgain.app.ui.components.resolveAvatarUrl
import java.util.Locale

private fun formatStakeAmount(amount: Double?, currency: String?): String {
    if (amount == null) return ""
    val value = if (amount % 1.0 == 0.0) amount.toLong().toString() else String.format(Locale.US, "%.2f", amount)
    return "$value ${currency ?: "EUR"}"
}

/** Confirmation shown before joining a challenge that has a prize/penalty or money stake. */
@Composable
fun JoinStakeDialog(
    comp: CompetitionDetailDto,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (comp.stakeType == "MONEY") "Agree to the stake?" else "Agree to the stakes?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (comp.stakeType == "MONEY") {
                    Text(
                        "If you lose, you agree to pay the winner ${formatStakeAmount(comp.stakeAmount, comp.stakeCurrency)}. " +
                            "Payment happens outside GuildGain, directly between players. The app never handles money.",
                    )
                } else {
                    comp.prizeText?.let { Text("Prize: $it") }
                    comp.penaltyText?.let { Text("Penalty: $it") }
                    Text("By joining you agree to these.")
                }
            }
        },
        confirmButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = onConfirm) { Text("I agree, join") } },
        dismissButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompetitionStakesPanel(
    comp: CompetitionDetailDto,
    viewModel: CompetitionsViewModel,
    viewerId: String,
) {
    val photos by viewModel.progressPhotos.collectAsState()
    val suggestions by viewModel.suggestions.collectAsState()
    val uploading by viewModel.isUploadingPhoto.collectAsState()
    val pendingPhotoId by viewModel.pendingPhotoId.collectAsState()
    var showSuggestDialog by remember { mutableStateOf(false) }
    var pendingUri by remember { mutableStateOf<Uri?>(null) }
    var caption by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) pendingUri = uri
    }

    val hasStakes = comp.stakeType != "XP_ONLY"
    val hasPhotos = comp.photoPolicy != "NONE"
    val isCreator = comp.creatorId == viewerId
    val open = comp.status != "COMPLETED" && comp.status != "CANCELLED"

    pendingUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingUri = null },
            title = { Text("Add progress photo") },
            text = {
                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it.take(300) },
                    label = { Text("Caption (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    shape = MaterialTheme.shapes.small,
                    onClick = {
                        viewModel.uploadProgressPhoto(comp.id, uri, caption.trim().ifBlank { null })
                        pendingUri = null
                        caption = ""
                    },
                ) { Text("Upload") }
            },
            dismissButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = { pendingUri = null }) { Text("Cancel") } },
        )
    }

    if (showSuggestDialog) {
        SuggestStakeDialog(
            onSubmit = { kind, text ->
                viewModel.suggestStake(comp.id, kind, text)
                showSuggestDialog = false
            },
            onDismiss = { showSuggestDialog = false },
        )
    }

    if (!hasStakes && !hasPhotos && photos.isEmpty()) return

    val showPhotos = hasPhotos || photos.isNotEmpty()
    val title = when {
        hasStakes && showPhotos -> "Stakes and photos"
        hasStakes -> "Stakes"
        else -> "Progress photos"
    }
    TitledSection(title) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (hasStakes) {
                if (comp.stakeType == "MONEY") {
                    Text(
                        "Loser pays the winner ${formatStakeAmount(comp.stakeAmount, comp.stakeCurrency)}. Settled outside the app.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    comp.prizeText?.let { Text("Prize: $it", style = MaterialTheme.typography.bodyMedium) }
                    comp.penaltyText?.let { Text("Penalty: $it", style = MaterialTheme.typography.bodyMedium) }
                }

                if (comp.status == "COMPLETED" && comp.settlement.isNotEmpty()) {
                    val names = comp.participants.associateBy { it.userId }
                    comp.settlement.forEach { line ->
                        val from = names[line.fromUserId]?.username ?: "Player"
                        val to = names[line.toUserId]?.username ?: "Winner"
                        Text(
                            "$from owes $to ${formatStakeAmount(line.amount, line.currency)}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                if (comp.stakeType == "CUSTOM" && open && comp.joined && !isCreator) {
                    OutlinedButton(onClick = { showSuggestDialog = true }, shape = MaterialTheme.shapes.small) {
                        Text("Suggest a prize or penalty")
                    }
                }

                if (comp.stakeType == "CUSTOM") {
                    val pending = suggestions.filter { it.status == "PENDING" }
                    if (isCreator && pending.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text("Ideas from players", style = MaterialTheme.typography.titleSmall)
                        pending.forEach { s ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    "${s.user?.username ?: "Player"} suggests a ${s.kind.lowercase()}: ${s.text}",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { viewModel.resolveSuggestion(comp.id, s.id, true) },
                                        shape = MaterialTheme.shapes.small,
                                    ) { Text("Accept") }
                                    OutlinedButton(
                                        onClick = { viewModel.resolveSuggestion(comp.id, s.id, false) },
                                        shape = MaterialTheme.shapes.small,
                                    ) { Text("Decline") }
                                }
                            }
                        }
                    } else if (!isCreator) {
                        suggestions.take(3).forEach { s ->
                            Text(
                                "Your ${s.kind.lowercase()} idea \"${s.text}\": ${s.status.lowercase()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (hasStakes && hasPhotos) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            if (hasPhotos) {
                if (hasStakes) {
                    Text(
                        "Progress photos",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                }
                Text(
                    text = when (comp.photoPolicy) {
                        "EVERY_LOG" -> "A photo is required with every log."
                        "WEEKLY" -> "A photo is required once per week."
                        else -> "A photo is required once per month."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                comp.photoStatus?.let { status ->
                    if (comp.photoPolicy != "EVERY_LOG" && status.message.isNotBlank()) {
                        Text(
                            status.message,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (status.satisfied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        )
                    }
                }
                if (comp.photoPolicy == "EVERY_LOG" && pendingPhotoId != null) {
                    Text(
                        "Photo ready — your next log will use it.",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            if (comp.joined && open && (hasPhotos || photos.isNotEmpty())) {
                Button(
                    onClick = { picker.launch("image/*") },
                    enabled = !uploading,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(if (uploading) "Uploading…" else "Add progress photo")
                }
            }

            if (photos.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    photos.forEach { photo ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            AsyncImage(
                                model = resolveAvatarUrl(photo.imageUrl),
                                contentDescription = "Progress photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(96.dp)
                                    .clip(MaterialTheme.shapes.medium),
                            )
                            Text(
                                photo.user?.username ?: "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SuggestStakeDialog(
    onSubmit: (kind: String, text: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var kind by remember { mutableStateOf("PENALTY") }
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Suggest an idea") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(colors = selectedChipColors(), selected = kind == "PENALTY", onClick = { kind = "PENALTY" }, label = { Text("Penalty") })
                    FilterChip(colors = selectedChipColors(), selected = kind == "PRIZE", onClick = { kind = "PRIZE" }, label = { Text("Prize") })
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(200) },
                    label = { Text("Your idea") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(shape = MaterialTheme.shapes.small, onClick = { onSubmit(kind, text.trim()) }, enabled = text.trim().length >= 2) {
                Text("Send to creator")
            }
        },
        dismissButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) { Text("Cancel") } },
    )
}
