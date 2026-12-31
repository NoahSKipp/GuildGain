package com.guildgain.app.ui.competitions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.guildgain.app.ui.components.AppTopBar
import com.guildgain.app.ui.feed.FinishButton
import com.guildgain.app.ui.feed.FinishDayDialog
import com.guildgain.app.ui.feed.FinishDayViewModel
import com.guildgain.app.ui.feed.finishState
import androidx.hilt.navigation.compose.hiltViewModel
import com.guildgain.app.core.theme.AmberGold
import com.guildgain.app.core.theme.GuildGainNumericStyles
import com.guildgain.app.ui.components.AvatarProgressRing
import com.guildgain.app.ui.components.CompetitionDetailSkeleton
import com.guildgain.app.ui.components.CompetitionLiveFeedCard
import com.guildgain.app.ui.components.CompetitionTrajectoryChart
import com.guildgain.app.ui.components.HeadToHeadMatchupCard
import com.guildgain.app.ui.components.HairlineSectionCard
import com.guildgain.app.ui.components.HorizontalComparisonBar
import com.guildgain.app.ui.components.ManualStrengthLogSheet
import com.guildgain.app.ui.components.MirroredBreakdownCard
import com.guildgain.app.ui.components.ProportionalRaceTrack
import com.guildgain.app.ui.components.SportCategoryChip
import com.guildgain.app.ui.components.XpPill
import com.guildgain.app.ui.components.formatMetricValue
import com.guildgain.app.ui.components.formatWinCondition

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompetitionDetailScreen(
    competitionId: String,
    viewModel: CompetitionsViewModel,
    onBack: () -> Unit,
    onDeleted: () -> Unit = onBack,
    finishViewModel: FinishDayViewModel = hiltViewModel(),
) {
    val detail by viewModel.detail.collectAsState()
    val dayStatus by finishViewModel.status.collectAsState()
    val finishUi by finishViewModel.ui.collectAsState()
    val finishMessage by finishViewModel.message.collectAsState()
    val sessions by viewModel.sessions.collectAsState()
    val message by viewModel.message.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showLogSheet by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showStakeJoinDialog by remember { mutableStateOf(false) }

    LaunchedEffect(competitionId) {
        viewModel.loadDetail(competitionId)
        viewModel.loadSocial(competitionId)
    }

    com.guildgain.app.ui.components.TransientSnackbarEffect(
        message = message,
        snackbarHostState = snackbarHostState,
        onConsumed = viewModel::clearMessage,
    )
    com.guildgain.app.ui.components.TransientSnackbarEffect(
        message = finishMessage,
        snackbarHostState = snackbarHostState,
        onConsumed = finishViewModel::clearMessage,
    )

    // Reload whenever a session is added or removed.
    LaunchedEffect(competitionId, sessions) {
        finishViewModel.load(competitionId)
    }
    finishUi?.takeIf { it.competitionId == competitionId }?.let { ui ->
        FinishDayDialog(
            challengeName = detail?.name.orEmpty(),
            unitLabel = detail?.unitLabel,
            ui = ui,
            onPost = finishViewModel::post,
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            AppTopBar(
                title = detail?.name ?: "Competition",
                onBack = onBack,
                actions = {
                        val comp = detail
                        val viewerId = comp?.analytics?.viewerUserId?.takeIf { it.isNotBlank() }
                        if (comp != null && comp.id == competitionId && (comp.canDelete || (viewerId != null && comp.creatorId == viewerId))) {
                            IconButton(onClick = { showDeleteDialog = true }) {
                                Icon(
                                    imageVector = androidx.compose.material.icons.Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete challenge",
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                        if (comp != null && comp.id == competitionId && comp.joined) {
                            FinishButton(
                                state = finishState(hasGuild = comp.guildId != null, status = dayStatus),
                                onClick = { finishViewModel.open(competitionId) },
                            )
                        }
                    },
            )
        },
    ) { innerPadding ->
        val comp = detail
        if (comp == null || comp.id != competitionId) {
            CompetitionDetailSkeleton(modifier = Modifier.padding(innerPadding))
            return@Scaffold
        }

        val analytics = comp.analytics
        val viewerId = analytics?.viewerUserId?.takeIf { it.isNotBlank() }
        val h2h = if (analytics?.mode == "HEAD_TO_HEAD") analytics.headToHead else null
        val statsByUserId = analytics?.participants?.associateBy { it.userId }.orEmpty()
        val leftParticipant = h2h?.let { h ->
            comp.participants.find { it.userId == h.leftUserId } ?: comp.participants.firstOrNull()
        }
        val rightParticipant = h2h?.let { h ->
            comp.participants.find { it.userId == h.rightUserId } ?: comp.participants.getOrNull(1)
        }

        val isPeriodRule = comp.currentPeriod != null && comp.currentPeriod.totalPeriods > 0
        val leaderMax = maxOf(
            comp.targetValue ?: 0.0,
            comp.participants.maxOfOrNull { it.currentValue } ?: 0.0,
            1.0,
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                CompetitionStakesPanel(comp = comp, viewModel = viewModel, viewerId = viewerId.orEmpty())
            }
            if (analytics != null && h2h != null && leftParticipant != null && rightParticipant != null) {
                item {
                    HeadToHeadMatchupCard(
                        competition = comp,
                        analytics = analytics,
                        h2h = h2h,
                        currentUserId = viewerId,
                        actions = {
                            if (comp.status != "COMPLETED" && comp.status != "CANCELLED") {
                                if (comp.joined) {
                                    OutlinedButton(
                                        onClick = { viewModel.leaveCompetition(comp.id) },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    ) {
                                        Text("Leave")
                                    }
                                } else {
                                    Button(
                                        onClick = {
                                            if (comp.stakeType == "XP_ONLY") viewModel.joinCompetition(comp.id) else showStakeJoinDialog = true
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                    ) {
                                        Text("Join")
                                    }
                                }
                            }
                            if (comp.joined && comp.status == "ACTIVE") {
                                Button(
                                    onClick = { showLogSheet = true },
                                    shape = RoundedCornerShape(10.dp),
                                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                ) {
                                    Text(if (comp.metricType == "VOLUME_KG") "Log lift" else "Log progress")
                                }
                            }
                        },
                    )
                }

                item {
                    MirroredBreakdownCard(
                        leftParticipant = leftParticipant,
                        rightParticipant = rightParticipant,
                        rows = h2h.breakdownRows,
                    )
                }
            } else {
                item {
                    HairlineSectionCard {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    SportCategoryChip(comp.sportCategory)
                                    Text(
                                        text = comp.status,
                                        style = GuildGainNumericStyles.Eyebrow,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                XpPill(comp.calculatedXpPool)
                            }

                            comp.description?.let {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            comp.currentPeriod?.let { cp ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column {
                                            Text(
                                                text = "${cp.label.uppercase()} OF ${cp.totalPeriods}",
                                                style = GuildGainNumericStyles.Eyebrow,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Text(
                                                text = "Quota ${formatMetricValue(cp.effectiveTarget, comp.metricType, comp.unitLabel)}",
                                                style = GuildGainNumericStyles.MetricSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                        Text(
                                            text = "Today ${formatMetricValue(cp.myValue, comp.metricType, comp.unitLabel)}",
                                            style = GuildGainNumericStyles.MetricSmall,
                                            color = if (cp.myValue >= cp.effectiveTarget) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.secondary
                                            },
                                        )
                                    }
                                }
                            }

                            if (comp.participants.isNotEmpty()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                ProportionalRaceTrack(
                                    participants = comp.participants,
                                    metricType = comp.metricType,
                                    targetValue = comp.targetValue,
                                    unitLabel = comp.unitLabel,
                                    currentUserId = viewerId,
                                    elapsedPct = analytics?.timeProgress?.elapsedPct,
                                    dayLabel = analytics?.timeProgress?.dayLabel,
                                    maxMarkers = 6,
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = formatWinCondition(comp.winCondition),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = if (comp.payoutBreakdown.rule == "TOP_HEAVY_75_25") {
                                        "1st ${comp.payoutBreakdown.firstPlaceXp} XP · 2nd ${comp.payoutBreakdown.secondPlaceXp} XP"
                                    } else {
                                        "Winner ${comp.payoutBreakdown.firstPlaceXp} XP"
                                    },
                                    style = GuildGainNumericStyles.MetricSmall,
                                    color = AmberGold,
                                )
                            }

                            val dqThreshold = comp.rulesConfig?.maxMissedDays
                                ?: if (comp.rulesConfig?.eliminateOnMiss == true || comp.winCondition == "LAST_STANDING") {
                                    (comp.rulesConfig?.gracePeriods ?: 0) + 1
                                } else {
                                    null
                                }
                            if (dqThreshold != null) {
                                val modeText = if (comp.rulesConfig?.missCountMode == "CONSECUTIVE") "in a row" else "total"
                                val dqText = if (dqThreshold == 1) {
                                    "DQ on 1st missed day"
                                } else {
                                    "DQ after $dqThreshold missed days $modeText"
                                }
                                Text(
                                    text = dqText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (comp.status != "COMPLETED" && comp.status != "CANCELLED") {
                                    if (comp.joined) {
                                        OutlinedButton(
                                            onClick = { viewModel.leaveCompetition(comp.id) },
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        ) {
                                            Text("Leave")
                                        }
                                    } else {
                                        Button(
                                            onClick = {
                                            if (comp.stakeType == "XP_ONLY") viewModel.joinCompetition(comp.id) else showStakeJoinDialog = true
                                        },
                                            shape = RoundedCornerShape(10.dp),
                                            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                        ) {
                                            Text("Join competition")
                                        }
                                    }
                                }
                                if (comp.joined && comp.status == "ACTIVE") {
                                    Button(
                                        onClick = { showLogSheet = true },
                                        shape = RoundedCornerShape(10.dp),
                                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                    ) {
                                        Text(if (comp.metricType == "VOLUME_KG") "Log lift" else "Log progress")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (sessions.isNotEmpty()) {
                item {
                    CompetitionSessionsCard(
                        sessions = sessions,
                        metricType = comp.metricType,
                        unitLabel = comp.unitLabel,
                        onDelete = { viewModel.deleteSession(competitionId, it.id) },
                    )
                }
            }

            if (analytics != null && analytics.dailySeries.isNotEmpty()) {
                item {
                    CompetitionTrajectoryChart(
                        series = analytics.dailySeries,
                        participants = comp.participants,
                        metricType = comp.metricType,
                        unitLabel = comp.unitLabel,
                        currentUserId = viewerId,
                    )
                }
            }

            item {
                HairlineSectionCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "STANDINGS (${comp.participants.size})",
                            style = GuildGainNumericStyles.Eyebrow,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = comp.targetValue?.let { "Goal ${formatMetricValue(it, comp.metricType, comp.unitLabel)}" } ?: "Open",
                            style = GuildGainNumericStyles.MetricSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (comp.participants.isEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = "No participants yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    } else {
                        val dqThreshold = comp.rulesConfig?.maxMissedDays
                            ?: if (comp.rulesConfig?.eliminateOnMiss == true || comp.winCondition == "LAST_STANDING") {
                                (comp.rulesConfig?.gracePeriods ?: 0) + 1
                            } else {
                                null
                            }
                        comp.participants.forEach { p ->
                            val isFirst = p.rank == 1 && !p.isEliminated
                            val isMe = viewerId != null && p.userId == viewerId
                            val pStats = statsByUserId[p.userId]
                            val goalFrac = pStats?.let { (it.goalPct / 100.0).toFloat() }
                                ?: (p.currentValue / leaderMax).toFloat()
                            val subLabel = when {
                                p.isEliminated -> if (dqThreshold != null) {
                                    "Disqualified · ${p.missedPeriods}/$dqThreshold missed"
                                } else {
                                    "Disqualified"
                                }
                                isPeriodRule -> buildString {
                                    append("${p.completedPeriods} cleared")
                                    if (dqThreshold != null) {
                                        append(" · ${p.missedPeriods}/$dqThreshold missed")
                                    } else if (p.missedPeriods > 0) {
                                        append(" · ${p.missedPeriods} missed")
                                    }
                                }
                                dqThreshold != null -> buildString {
                                    append("${p.missedPeriods}/$dqThreshold missed")
                                    if (pStats != null && pStats.todayValue > 0.0) {
                                        append(" · Today +${formatMetricValue(pStats.todayValue, comp.metricType, comp.unitLabel)}")
                                    }
                                }
                                pStats != null && pStats.todayValue > 0.0 -> "Today +${formatMetricValue(pStats.todayValue, comp.metricType, comp.unitLabel)}"
                                else -> "Lvl ${p.level} · @${p.username}"
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = "${p.rank}",
                                    style = GuildGainNumericStyles.MetricMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isFirst) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(20.dp),
                                )
                                AvatarProgressRing(
                                    name = p.displayName,
                                    avatarUrl = p.avatarUrl,
                                    progress = goalFrac,
                                    color = when {
                                        isFirst -> AmberGold
                                        isMe -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.outline
                                    },
                                    size = 42.dp,
                                    strokeWidth = 3.dp,
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text(
                                                text = if (isMe) "${p.displayName} (You)" else p.displayName,
                                                style = MaterialTheme.typography.titleSmall,
                                            )
                                            if (p.isEliminated) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = MaterialTheme.colorScheme.errorContainer,
                                                ) {
                                                    Text(
                                                        text = "DQ",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    )
                                                }
                                            }
                                        }
                                        if (p.xpAwarded > 0) {
                                            XpPill(p.xpAwarded)
                                        }
                                    }
                                    HorizontalComparisonBar(
                                        label = subLabel,
                                        valueText = formatMetricValue(p.currentValue, comp.metricType, comp.unitLabel),
                                        fraction = (p.currentValue / leaderMax).toFloat(),
                                        color = if (isFirst) AmberGold else MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (analytics != null && analytics.recentFeed.isNotEmpty()) {
                item {
                    CompetitionLiveFeedCard(
                        items = analytics.recentFeed,
                        unitLabel = comp.unitLabel,
                    )
                }
            }
        }
    }

    val comp = detail
    if (showLogSheet && comp != null) {
        if (comp.metricType == "VOLUME_KG") {
            ManualStrengthLogSheet(
                onDismiss = { showLogSheet = false },
                onSubmit = { exercise, sets, reps, weightKg ->
                    viewModel.logVolumeForCompetition(competitionId, exercise, sets, reps, weightKg)
                },
            )
        } else {
            com.guildgain.app.ui.components.SharedQuickMetricLogSheet(
                metricType = comp.metricType,
                unitLabel = comp.unitLabel,
                defaultExercise = comp.rulesConfig?.exerciseFilter,
                defaultValue = comp.currentPeriod?.let { maxOf(1.0, it.effectiveTarget - it.myValue) },
                onDismiss = { showLogSheet = false },
                onSubmit = { exerciseName, value ->
                    viewModel.logManualMetricForCompetition(
                        competitionId = competitionId,
                        metricType = comp.metricType,
                        value = value,
                        exerciseName = exerciseName,
                    )
                },
            )
        }
    }

    if (showStakeJoinDialog && comp != null) {
        JoinStakeDialog(
            comp = comp,
            onConfirm = {
                showStakeJoinDialog = false
                viewModel.joinCompetition(comp.id, acceptStake = true)
            },
            onDismiss = { showStakeJoinDialog = false },
        )
    }

    if (showDeleteDialog && comp != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete challenge?") },
            text = {
                Text("Permanently delete \"${comp.name}\" and all participant progress?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDialog = false
                        viewModel.deleteCompetition(comp.id, onDeleted = onDeleted)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}
