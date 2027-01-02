package com.guildgain.app.ui.competitions

import com.guildgain.app.ui.components.playerClockText
import com.guildgain.app.ui.home.formatTimeRemaining
import com.guildgain.app.core.network.dto.RecapChallengeDto
import com.guildgain.app.core.prefs.UnitSystem
import com.guildgain.app.ui.approvals.AddYesterdaySheet
import com.guildgain.app.ui.approvals.ApprovalsViewModel
import com.guildgain.app.ui.approvals.LateEntryCard
import com.guildgain.app.ui.approvals.canAddYesterday
import com.guildgain.app.ui.approvals.stillPostable
import com.guildgain.app.ui.recap.recapWindow
import com.guildgain.app.ui.recap.yesterdayWindow
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.guildgain.app.ui.components.ChallengeDayNote
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.guildgain.app.ui.components.AppCard
import com.guildgain.app.ui.components.AppTopBar
import com.guildgain.app.ui.components.SoftDivider
import com.guildgain.app.ui.components.TitledSection
import com.guildgain.app.ui.feed.FinishButton
import com.guildgain.app.ui.feed.FinishDayDialog
import com.guildgain.app.ui.feed.FinishDayViewModel
import com.guildgain.app.ui.feed.targetReached
import com.guildgain.app.ui.feed.finishState
import androidx.hilt.navigation.compose.hiltViewModel
import com.guildgain.app.core.theme.AmberGold
import com.guildgain.app.core.theme.GuildGainNumericStyles
import com.guildgain.app.ui.components.AvatarProgressRing
import com.guildgain.app.ui.components.CompetitionDetailSkeleton
import com.guildgain.app.ui.components.CompetitionLiveFeedCard
import com.guildgain.app.ui.components.CompetitionTrajectoryChart
import com.guildgain.app.ui.components.HeadToHeadMatchupCard
import com.guildgain.app.ui.components.HorizontalComparisonBar
import com.guildgain.app.ui.components.ManualStrengthLogSheet
import com.guildgain.app.ui.components.MirroredBreakdownCard
import com.guildgain.app.ui.components.ProportionalRaceTrack
import com.guildgain.app.ui.components.SportCategoryChip
import com.guildgain.app.ui.components.XpPill
import com.guildgain.app.ui.components.formatMetricValue
import com.guildgain.app.ui.components.formatWinCondition

private val PLAYER_DATE = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompetitionDetailScreen(
    competitionId: String,
    viewModel: CompetitionsViewModel,
    approvalsViewModel: ApprovalsViewModel,
    unitSystem: UnitSystem,
    onBack: () -> Unit,
    onDeleted: () -> Unit = onBack,
    finishViewModel: FinishDayViewModel = hiltViewModel(),
) {
    val loadedDetail by viewModel.detail.collectAsState()
    // Until this one arrives the model still holds the challenge opened before it.
    val detail = loadedDetail?.takeIf { it.id == competitionId }
    val dayStatus by finishViewModel.status.collectAsState()
    val finishUi by finishViewModel.ui.collectAsState()
    val finishMessage by finishViewModel.message.collectAsState()
    val sessions by viewModel.sessions.collectAsState()
    val photos by viewModel.progressPhotos.collectAsState()
    val message by viewModel.message.collectAsState()
    val logged by viewModel.logged.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showLogSheet by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showStakeJoinDialog by remember { mutableStateOf(false) }
    var showYesterdaySheet by remember { mutableStateOf(false) }
    val approvals by approvalsViewModel.state.collectAsState()
    val pendingPhotoId by viewModel.pendingPhotoId.collectAsState()
    // Mine that are still waiting, or approved recently enough that their day can be posted.
    val lateEntries = approvals.requests.filter {
        it.mine && it.competitionId == competitionId && (it.pending || it.stillPostable())
    }
    com.guildgain.app.ui.components.TransientSnackbarEffect(
        message = approvals.message,
        snackbarHostState = snackbarHostState,
        onConsumed = approvalsViewModel::clearMessage,
    )

    LaunchedEffect(competitionId) {
        viewModel.open(competitionId)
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
    com.guildgain.app.ui.components.UndoLogSnackbarEffect(
        entry = logged,
        snackbarHostState = snackbarHostState,
        onUndo = viewModel::undoLog,
        onConsumed = viewModel::clearLogged,
        held = finishUi != null,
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
            onDismiss = finishViewModel::dismiss,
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
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            comp.tiebreaker?.let { tiebreaker ->
                item { TiebreakerPanel(comp, tiebreaker, viewerId.orEmpty(), viewModel) }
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
                                        shape = MaterialTheme.shapes.small,
                                        onClick = { viewModel.leaveCompetition(comp.id) },
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    ) {
                                        Text("Leave")
                                    }
                                } else {
                                    Button(
                                        shape = MaterialTheme.shapes.small,
                                        onClick = {
                                            if (comp.stakeType == "XP_ONLY") viewModel.joinCompetition(comp.id) else showStakeJoinDialog = true
                                        },
                                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                    ) {
                                        Text("Join")
                                    }
                                }
                            }
                            if (comp.joined && comp.status == "ACTIVE") {
                                Button(
                                    shape = MaterialTheme.shapes.small,
                                    onClick = { showLogSheet = true },
                                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                ) {
                                    Text(if (comp.metricType == "VOLUME_KG") "Log lift" else "Log progress")
                                }
                            }
                        },
                    )
                }

            } else {
                item {
                    AppCard(padding = 18.dp) {
                        Column(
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
                                        text = comp.status.lowercase().replaceFirstChar { it.uppercase() },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .background(MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.shapes.extraSmall)
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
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
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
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

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = formatWinCondition(comp.winCondition),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                if (comp.payoutBreakdown.rule == "TOP_HEAVY_75_25") {
                                    PrizePill("1st", comp.payoutBreakdown.firstPlaceXp, AmberGold)
                                    PrizePill("2nd", comp.payoutBreakdown.secondPlaceXp, MaterialTheme.colorScheme.onSurface)
                                } else {
                                    PrizePill("Winner", comp.payoutBreakdown.firstPlaceXp, AmberGold)
                                }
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
                                            shape = MaterialTheme.shapes.small,
                                            onClick = { viewModel.leaveCompetition(comp.id) },
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        ) {
                                            Text("Leave")
                                        }
                                    } else {
                                        Button(
                                            shape = MaterialTheme.shapes.small,
                                            onClick = {
                                            if (comp.stakeType == "XP_ONLY") viewModel.joinCompetition(comp.id) else showStakeJoinDialog = true
                                        },
                                            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                        ) {
                                            Text("Join competition")
                                        }
                                    }
                                }
                                if (comp.joined && comp.status == "ACTIVE") {
                                    Button(
                                        shape = MaterialTheme.shapes.small,
                                        onClick = { showLogSheet = true },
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

            val waitingForYesterday = lateEntries.any { it.pending && it.localDate == yesterdayWindow().localDate }
            if (comp.canAddYesterday() && !waitingForYesterday) {
                item {
                    OutlinedButton(
                        shape = MaterialTheme.shapes.small,
                        onClick = { showYesterdaySheet = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Forgot yesterday?") }
                }
            }

            items(lateEntries, key = { it.id }) { entry ->
                LateEntryCard(
                    request = entry,
                    unitSystem = unitSystem,
                    busy = entry.id in approvals.busy,
                    onWithdraw = { approvalsViewModel.withdraw(entry.id) },
                    onPost = {
                        finishViewModel.open(
                            competitionId,
                            optional = true,
                            window = recapWindow(entry.localDate),
                            onNothingToPost = { finishViewModel.say("That day is already posted.") },
                        )
                    },
                )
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

            item {
                val canChange = (comp.canDelete || (viewerId != null && comp.creatorId == viewerId)) &&
                    (comp.status == "ACTIVE" || comp.status == "UPCOMING")
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ChallengeDayNote(timezone = comp.rulesConfig?.timezone, personal = comp.personalDays)
                    if (comp.status == "ACTIVE" || comp.status == "UPCOMING") {
                        TiebreakerSwitch(
                            enabled = comp.tiebreakerEnabled,
                            onChange = if (canChange) { { viewModel.setTiebreakerEnabled(comp.id, it) } } else null,
                        )
                    }
                }
            }

            item {
                val goal = comp.targetValue?.let { "goal ${formatMetricValue(it, comp.metricType, comp.unitLabel)}" } ?: "open goal"
                val players = if (comp.participants.size == 1) "1 player" else "${comp.participants.size} players"
                TitledSection("Standings", trailing = "$players · $goal") {
                    if (comp.participants.isEmpty()) {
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
                        comp.participants.forEachIndexed { index, p ->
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
                                else -> "Lvl ${p.level}"
                            }
                            if (index > 0) SoftDivider()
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
                                    name = p.username,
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
                                                text = if (isMe) "${p.username} (You)" else p.username,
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
                                    val offset = p.utcOffsetMinutes
                                    if (comp.personalDays && comp.status == "ACTIVE" && offset != null) {
                                        Text(
                                            listOfNotNull(
                                                p.localDate?.let { LocalDate.parse(it).format(PLAYER_DATE) },
                                                playerClockText(offset).takeUnless { isMe },
                                                p.dayEndsAt?.let { formatTimeRemaining(it) },
                                            ).joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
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

            if (h2h != null && leftParticipant != null && rightParticipant != null && h2h.breakdownRows.isNotEmpty()) {
                item {
                    MirroredBreakdownCard(
                        leftParticipant = leftParticipant,
                        rightParticipant = rightParticipant,
                        rows = h2h.breakdownRows,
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

            if (comp.stakeType != "XP_ONLY" || comp.photoPolicy != "NONE" || photos.isNotEmpty()) {
                item {
                    CompetitionStakesPanel(comp = comp, viewModel = viewModel, viewerId = viewerId.orEmpty())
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
        // Taken before the log, so only the one that reaches the target offers a post.
        val viewerId = comp.analytics?.viewerUserId?.takeIf { it.isNotBlank() }
        val reached = targetReached(comp, viewerId)
        val offerPost = { finishViewModel.offerAfterLog(competitionId, reached, viewerId) }
        if (comp.metricType == "VOLUME_KG") {
            ManualStrengthLogSheet(
                onDismiss = { showLogSheet = false },
                onSubmit = { exercise, sets, reps, weightKg ->
                    viewModel.logVolumeForCompetition(competitionId, exercise, sets, reps, weightKg, offerPost)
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
                        unitLabel = comp.unitLabel,
                        onLogged = offerPost,
                    )
                },
            )
        }
    }

    if (showYesterdaySheet && comp != null) {
        AddYesterdaySheet(
            challenge = RecapChallengeDto(
                id = comp.id,
                name = comp.name,
                unitLabel = comp.unitLabel,
                sportCategory = comp.sportCategory,
                metricType = comp.metricType,
            ),
            unitSystem = unitSystem,
            photoId = pendingPhotoId,
            // Weekly and monthly photos are checked by the server, which knows what was already added.
            needsPhoto = comp.photoPolicy == "EVERY_LOG",
            sending = approvals.sending,
            error = approvals.sendError,
            onSend = { request ->
                approvalsViewModel.send(request) {
                    showYesterdaySheet = false
                    viewModel.lateEntrySent(competitionId)
                }
            },
            onDismiss = {
                showYesterdaySheet = false
                approvalsViewModel.clearSendError()
            },
        )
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
                    shape = MaterialTheme.shapes.small,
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
                TextButton(shape = MaterialTheme.shapes.small, onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun PrizePill(place: String, xp: Int, color: Color) {
    Row(
        modifier = Modifier
            .background(MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.shapes.extraSmall)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = place,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text = "$xp XP", style = GuildGainNumericStyles.MetricSmall, color = color)
    }
}
