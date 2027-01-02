package com.guildgain.app.ui.approvals

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.guildgain.app.core.network.dto.LogRequestDto
import com.guildgain.app.core.network.dto.VoterDto
import com.guildgain.app.core.prefs.UnitSystem
import com.guildgain.app.ui.components.AppTopBar
import com.guildgain.app.ui.components.GuildAvatar
import com.guildgain.app.ui.components.SectionHeader
import com.guildgain.app.ui.components.SoftDivider
import com.guildgain.app.ui.components.TransientSnackbarEffect
import com.guildgain.app.ui.components.cardBorder
import com.guildgain.app.ui.components.formatMetricValue
import com.guildgain.app.ui.components.resolveAvatarUrl
import com.guildgain.app.ui.feed.challengeKind

/** Where members approve or deny late entries, one poll each. [guildId] narrows it to one guild. */
@Composable
fun ApprovalsScreen(
    viewModel: ApprovalsViewModel,
    guildId: String?,
    unitSystem: UnitSystem,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showingVotes by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(guildId) { viewModel.refresh() }
    TransientSnackbarEffect(
        message = state.message,
        snackbarHostState = snackbarHostState,
        onConsumed = viewModel::clearMessage,
    )

    val shown = state.requests.filter { guildId == null || it.guildId == guildId }
    val (open, decided) = shown.partition { it.pending }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = { AppTopBar(title = "Approvals", onBack = onBack) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val empty = when {
                shown.isNotEmpty() -> null
                state.error != null -> state.error
                state.loaded -> "Nothing to approve."
                else -> "Loading…"
            }
            empty?.let { item { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
            items(open, key = { it.id }) { request ->
                PollCard(
                    request = request,
                    unitSystem = unitSystem,
                    busy = request.id in state.busy,
                    onVote = { viewModel.vote(request.id, it) },
                    onViewVotes = { showingVotes = request.id },
                )
            }
            if (decided.isNotEmpty()) {
                item { SectionHeader("Decided") }
                items(decided, key = { it.id }) { request ->
                    PollCard(request, unitSystem, busy = false, onVote = {}, onViewVotes = { showingVotes = request.id })
                }
            }
        }
    }

    shown.find { it.id == showingVotes }?.let { VotesDialog(it) { showingVotes = null } }
}

@Composable
private fun PollCard(
    request: LogRequestDto,
    unitSystem: UnitSystem,
    busy: Boolean,
    onVote: (Boolean) -> Unit,
    onViewVotes: () -> Unit,
) {
    val kind = challengeKind(request.competitionName, request.unitLabel, request.metricType, request.sportCategory)
    val amount = formatMetricValue(request.value, request.metricType, request.unitLabel, unitSystem)
    val voters = request.approvals.size + request.denials.size + request.waiting.size
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = cardBorder(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box {
                    GuildAvatar(request.requester.displayName, request.requester.avatarUrl, size = 44.dp)
                    Box(
                        Modifier.align(Alignment.BottomEnd).size(20.dp).clip(CircleShape).background(kind.color),
                        Alignment.Center,
                    ) {
                        Icon(kind.icon, null, tint = MaterialTheme.colorScheme.background, modifier = Modifier.size(14.dp))
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        if (request.mine) "You" else request.requester.username,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(kind.icon, null, tint = kind.color, modifier = Modifier.size(16.dp))
                        Text(request.competitionName, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (!request.pending) {
                    val approved = request.status == "APPROVED"
                    Text(
                        if (approved) "Approved" else "Denied",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (approved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    )
                }
            }
            Text(
                "Add $amount to ${dayName(request.localDate)}?",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
            request.note?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            resolveAvatarUrl(request.imageUrl)?.let {
                AsyncImage(
                    model = it,
                    contentDescription = "Progress photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(MaterialTheme.shapes.medium),
                )
            }
            if (request.canVote) {
                Text("Select one", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val tap = request.canVote && !busy
            Option("Approve", request.myVote == true, request.approvals, voters, MaterialTheme.colorScheme.primary, tap) {
                onVote(true)
            }
            Option("Deny", request.myVote == false, request.denials, voters, MaterialTheme.colorScheme.error, tap) {
                onVote(false)
            }
            Text(
                whenText(request.createdAt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.End),
            )
            SoftDivider()
            TextButton(
                shape = MaterialTheme.shapes.small,
                onClick = onViewVotes,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) { Text("View votes", fontWeight = FontWeight.Bold) }
        }
    }
}

/** One answer of a poll: circle, label, who picked it and how many. */
@Composable
private fun Option(
    label: String,
    picked: Boolean,
    people: List<VoterDto>,
    voters: Int,
    color: Color,
    enabled: Boolean,
    onPick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onPick).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            if (picked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = if (picked) "Your vote" else null,
            tint = if (picked) color else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                    people.take(3).forEach { GuildAvatar(it.displayName, it.avatarUrl, size = 22.dp) }
                }
                Text("${people.size}", style = MaterialTheme.typography.bodyMedium)
            }
            LinearProgressIndicator(
                progress = { if (voters == 0) 0f else people.size.toFloat() / voters },
                color = color,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                drawStopIndicator = {},
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun VotesDialog(request: LogRequestDto, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Votes") },
        text = {
            Column(
                Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                listOf("Approve" to request.approvals, "Deny" to request.denials, "Not voted" to request.waiting)
                    .filter { (_, people) -> people.isNotEmpty() }
                    .forEach { (heading, people) ->
                        Text(heading, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                        people.forEach { person ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                GuildAvatar(person.displayName, person.avatarUrl, size = 28.dp)
                                Text(person.displayName, Modifier.weight(1f))
                                person.votedAt?.let {
                                    Text(
                                        whenText(it),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
            }
        },
        confirmButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = onClose) { Text("Close") } },
    )
}
