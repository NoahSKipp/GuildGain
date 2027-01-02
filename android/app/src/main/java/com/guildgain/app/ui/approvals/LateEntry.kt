package com.guildgain.app.ui.approvals

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.guildgain.app.core.network.dto.LogRequestDto
import com.guildgain.app.core.network.dto.ManualActivityRequestDto
import com.guildgain.app.core.network.dto.RecapChallengeDto
import com.guildgain.app.core.prefs.UnitSystem
import com.guildgain.app.ui.components.cardBorder
import com.guildgain.app.ui.components.formatMetricValue
import com.guildgain.app.ui.recap.CheckEntry
import com.guildgain.app.ui.recap.DueItem
import com.guildgain.app.ui.recap.Fields
import com.guildgain.app.ui.recap.logRequest
import com.guildgain.app.ui.recap.yesterdayWindow

private const val NOTE_MAX = 140

/** On Home until every vote asked of me is cast. */
@Composable
fun VoteCard(waiting: List<LogRequestDto>, onOpen: () -> Unit) {
    val count = waiting.size
    Surface(
        onClick = onOpen,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                if (count == 1) "1 entry needs your vote" else "$count entries need your vote",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            )
            Text(
                voteCardLine(waiting),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** "Add to yesterday": the amount, an optional note, and off it goes to the guild. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddYesterdaySheet(
    challenge: RecapChallengeDto,
    unitSystem: UnitSystem,
    /** The photo taken for this challenge, if it asks for one. */
    photoId: String?,
    needsPhoto: Boolean,
    sending: Boolean,
    error: String?,
    onSend: (ManualActivityRequestDto) -> Unit,
    onDismiss: () -> Unit,
) {
    var entry by remember { mutableStateOf(CheckEntry()) }
    var note by remember { mutableStateOf("") }
    val item = DueItem(challenge, done = 0.0)
    val request = logRequest(item, entry, yesterdayWindow(), unitSystem)
    val photoMissing = needsPhoto && photoId == null

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Add to yesterday", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
            Text(challenge.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Fields(item, entry, unitSystem) { entry = it }
            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(NOTE_MAX) },
                label = { Text("Note to your guild (optional)") },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                if (photoMissing) {
                    "This challenge needs a photo. Add a progress photo on this page first."
                } else {
                    "Counts once everyone else in your guild approves."
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (photoMissing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(
                shape = MaterialTheme.shapes.small,
                enabled = request != null && !photoMissing && !sending,
                onClick = {
                    request?.let { onSend(it.copy(note = note.trim().ifEmpty { null }, progressPhotoId = photoId)) }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (sending) "Sending…" else "Send for approval", fontWeight = FontWeight.Bold) }
        }
    }
}

/** My late entry on its challenge's page: still waiting, or approved and ready to post. */
@Composable
fun LateEntryCard(
    request: LogRequestDto,
    unitSystem: UnitSystem,
    busy: Boolean,
    onWithdraw: () -> Unit,
    onPost: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = if (request.pending) BorderStroke(1.dp, MaterialTheme.colorScheme.secondary) else cardBorder(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Added late · ${dayName(request.localDate)}",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "+" + formatMetricValue(request.value, request.metricType, request.unitLabel, unitSystem),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                )
            }
            if (request.pending) {
                val voters = request.approvals.size + request.denials.size + request.waiting.size
                val voted = listOf("Approved" to request.approvals, "Denied" to request.denials)
                    .filter { (_, people) -> people.isNotEmpty() }
                    .joinToString(" · ") { (label, people) -> "$label: " + people.joinToString { it.username } }
                Text(
                    "Waiting, ${request.approvals.size} of $voters",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
                if (voted.isNotEmpty()) {
                    Text(voted, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(shape = MaterialTheme.shapes.small, enabled = !busy, onClick = onWithdraw) { Text("Withdraw") }
            } else {
                Text("Approved", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                TextButton(shape = MaterialTheme.shapes.small, onClick = onPost) { Text("Post that day") }
            }
        }
    }
}
