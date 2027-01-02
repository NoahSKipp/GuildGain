package com.guildgain.app.ui.home

import com.guildgain.app.ui.components.LocalBottomBarInset
import com.guildgain.app.ui.components.cardBorder
import androidx.compose.runtime.saveable.rememberSaveable
import com.guildgain.app.ui.feed.FeedViewModel
import com.guildgain.app.ui.feed.feedItems
import androidx.hilt.navigation.compose.hiltViewModel
import com.guildgain.app.ui.feed.FinishDayDialog
import com.guildgain.app.ui.feed.CelebrationScreen
import com.guildgain.app.ui.feed.FinishDayViewModel
import com.guildgain.app.ui.feed.FinishState
import com.guildgain.app.ui.feed.finishState
import com.guildgain.app.ui.feed.targetReached
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import com.guildgain.app.core.database.CachedCompetitionEntity
import com.guildgain.app.core.health.HealthConnectAvailability
import com.guildgain.app.core.network.dto.CompetitionDetailDto
import com.guildgain.app.core.network.dto.GuildLeaderboardEntryDto
import com.guildgain.app.core.prefs.UnitSystem
import com.guildgain.app.data.repository.rankLabel
import com.guildgain.app.ui.components.SectionHeader
import com.guildgain.app.ui.components.CapsuleTone
import com.guildgain.app.ui.components.DailyVitalTile
import com.guildgain.app.ui.components.EmptyStateCard
import com.guildgain.app.ui.components.GuildAvatar
import com.guildgain.app.ui.components.AppCard
import com.guildgain.app.ui.components.PageHeader
import com.guildgain.app.ui.components.UnderlineTabs
import com.guildgain.app.ui.components.HomeSkeleton
import com.guildgain.app.ui.components.ManualStrengthLogSheet
import com.guildgain.app.ui.components.SharedQuickMetricLogSheet
import com.guildgain.app.ui.components.formatDistanceValue
import com.guildgain.app.ui.components.formatMetricValue
import com.guildgain.app.ui.components.formatWeightValue
import com.guildgain.app.core.network.dto.LogRequestDto
import com.guildgain.app.ui.approvals.VoteCard
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onCreateCompetition: () -> Unit,
    onOpenCompetition: (String) -> Unit,
    onOpenGuild: (String) -> Unit,
    onOpenPost: (String) -> Unit,
    waitingForMyVote: List<LogRequestDto>,
    onOpenApprovals: () -> Unit,
    deletedPostId: String? = null,
    finishViewModel: FinishDayViewModel = hiltViewModel(),
    feedViewModel: FeedViewModel = hiltViewModel(),
) {
    val feed by feedViewModel.state.collectAsState()
    var showFeed by rememberSaveable { mutableStateOf(false) }
    // Runs when Feed is picked and again on the way back from another screen.
    LaunchedEffect(showFeed) { if (showFeed) feedViewModel.update() }
    LaunchedEffect(deletedPostId) { deletedPostId?.let(feedViewModel::remove) }
    DisposableEffect(Unit) { onDispose { viewModel.screenClosed() } }
    val dayStatus by finishViewModel.status.collectAsState()
    val finishUi by finishViewModel.ui.collectAsState()
    val finishMessage by finishViewModel.message.collectAsState()
    val celebration by finishViewModel.celebration.collectAsState()
    val logged by viewModel.logged.collectAsState()
    val user by viewModel.user.collectAsState()
    val appSettings by viewModel.appSettings.collectAsState()
    val activeCompetitions by viewModel.activeCompetitions.collectAsState()
    val selectedCompId by viewModel.selectedCompetitionId.collectAsState()
    val featuredDetail by viewModel.featuredDetail.collectAsState()
    val dailyHealth by viewModel.dailyHealthSummary.collectAsState()
    val primaryGuild by viewModel.primaryGuild.collectAsState()
    val guildScope by viewModel.guildLeaderboardScope.collectAsState()
    val guildLeaderboard by viewModel.guildLeaderboard.collectAsState()
    val isInitialLoading by viewModel.isInitialLoading.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val syncMessage by viewModel.syncMessage.collectAsState()
    val hasPermissions by viewModel.hasHealthPermissions.collectAsState()
    val lastSyncLabel by viewModel.lastSyncLabel.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    var showStrengthSheet by remember { mutableStateOf(false) }
    var quickLogTarget by remember { mutableStateOf<Pair<CachedCompetitionEntity, CompetitionDetailDto?>?>(null) }
    var selectedMetric by remember { mutableStateOf(HealthCadenceMetric.STEPS) }
    val todayLabel = remember {
        LocalDate.now()
            .format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.US))
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract(),
    ) {
        viewModel.checkPermissions()
        viewModel.refresh(syncHealth = true)
    }

    com.guildgain.app.ui.components.TransientSnackbarEffect(
        message = syncMessage,
        snackbarHostState = snackbarHostState,
        onConsumed = viewModel::clearSyncMessage,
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

    // Zero insets: the header pads itself below the status bar.
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState, Modifier.padding(bottom = LocalBottomBarInset.current)) },
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = if (showFeed) feed.refreshing else isRefreshing,
            onRefresh = { if (showFeed) feedViewModel.refresh() else viewModel.refresh(syncHealth = true) },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (isInitialLoading && user == null) {
                HomeSkeleton(modifier = Modifier.statusBarsPadding())
            } else {
                val featured = activeCompetitions.find { it.id == selectedCompId }
                    ?: activeCompetitions.firstOrNull()
                val matchingDetail = featuredDetail?.takeIf { featured != null && it.id == featured.id }

                // Reload on a challenge switch, after a log, and after a session is removed elsewhere.
                LaunchedEffect(featured?.id, featured?.myCurrentValue, matchingDetail) {
                    featured?.let { finishViewModel.load(it.id) }
                }

                LaunchedEffect(featured?.id, featured?.myCurrentValue) {
                    featured?.let { viewModel.refreshDetail(it.id) }
                }

                val openSmartLog: (CachedCompetitionEntity?, CompetitionDetailDto?) -> Unit = { comp, detail ->
                    if (comp == null || comp.metricType == "VOLUME_KG") {
                        showStrengthSheet = true
                    } else {
                        quickLogTarget = comp to detail
                    }
                }

                val listState = rememberLazyListState()
                val statusBar = WindowInsets.statusBars
                val barColor = MaterialTheme.colorScheme.background

                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().drawWithContent {
                        drawContent()
                        // Keeps scrolled content from showing through behind the clock.
                        drawRect(barColor, size = Size(size.width, statusBar.getTop(this).toFloat()))
                    },
                    contentPadding = PaddingValues(bottom = 16.dp + LocalBottomBarInset.current),
                ) {
                    item {
                        Column {
                            PageHeader(
                                title = user?.username?.substringBefore(' ')?.let { "Hey, $it" } ?: "Today",
                                subtitle = todayLabel,
                            ) {
                                user?.let {
                                    StreakPill(it.currentStreak)
                                    LevelPill(it.level, it.totalXp)
                                }
                            }
                            UnderlineTabs(listOf("Today", "Feed"), if (showFeed) 1 else 0, { showFeed = it == 1 })
                            if (!showFeed) Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                activeCompetitions.forEach { comp ->
                                    ChallengeChip(comp.name, featured?.id == comp.id) { viewModel.selectCompetition(comp.id) }
                                }
                                ChallengeChip("+ New", false, onClick = onCreateCompetition)
                            }
                        }
                    }

                    if (showFeed) {
                        feedItems(
                            state = feed,
                            onOpenPost = onOpenPost,
                            onRetry = feedViewModel::retry,
                            onLoadMore = feedViewModel::loadMore,
                            onToggleLike = feedViewModel::toggleLike,
                            unitSystem = appSettings.unitSystem,
                        )
                        return@LazyColumn
                    }

                    if (waitingForMyVote.isNotEmpty()) {
                        item { VoteCard(waitingForMyVote, onOpenApprovals) }
                    }

                    item {
                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            if (featured != null) {
                                ChallengeCard(
                                    competition = featured,
                                    detail = matchingDetail,
                                    currentUserId = user?.id,
                                    unitSystem = appSettings.unitSystem,
                                    onOpen = { onOpenCompetition(featured.id) },
                                    onLogMetric = { openSmartLog(featured, matchingDetail) },
                                    finishState = if (featured.joined) {
                                        finishState(hasGuild = featured.guildId != null, status = dayStatus)
                                    } else {
                                        FinishState.HIDDEN
                                    },
                                    onFinish = { finishViewModel.open(featured.id) },
                                )
                            } else {
                                EmptyStateCard(
                                    title = "No active competitions",
                                    subtitle = "Start a running, steps, strength, or custom ladder quest with your guild.",
                                    actionLabel = "Create challenge",
                                    onAction = onCreateCompetition,
                                )
                            }
                        }
                    }

                    item {
                        // Asks the system, so once per refresh rather than on every recomposition.
                        val healthAvailable = remember(isRefreshing) {
                            viewModel.healthConnectAvailability == HealthConnectAvailability.AVAILABLE
                        }
                        val needsConnect = healthAvailable && !hasPermissions
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            SectionHeader(
                                title = "Activity",
                                action = when {
                                    !healthAvailable -> "Manual logs"
                                    needsConnect -> "Connect Health"
                                    else -> lastSyncLabel
                                },
                                highlight = needsConnect,
                                onAction = {
                                    if (needsConnect) {
                                        permissionLauncher.launch(viewModel.requiredHealthPermissions)
                                    } else {
                                        viewModel.refresh(syncHealth = true)
                                    }
                                },
                            )

                            val stepsGoal = appSettings.dailyStepsGoal
                            val activeGoal = appSettings.dailyActiveMinutesGoal
                            val unitSystem = appSettings.unitSystem

                            Column {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    DailyVitalTile(
                                        icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
                                        value = String.format(Locale.US, "%,d", dailyHealth.stepsToday),
                                        caption = String.format(Locale.US, "of %,d steps", stepsGoal),
                                        tone = CapsuleTone.EMERALD,
                                        selected = selectedMetric == HealthCadenceMetric.STEPS,
                                        onClick = { selectedMetric = HealthCadenceMetric.STEPS },
                                        progress = dailyHealth.stepsToday / stepsGoal.toFloat().coerceAtLeast(1f),
                                        delta = deltaVsWeek(dailyHealth.daysLast7.map { it.valueFor(HealthCadenceMetric.STEPS) }),
                                        modifier = Modifier.weight(1f),
                                    )
                                    DailyVitalTile(
                                        icon = Icons.AutoMirrored.Rounded.DirectionsRun,
                                        value = formatDistanceValue(dailyHealth.distanceKmToday, unitSystem),
                                        caption = "distance",
                                        tone = CapsuleTone.CORAL,
                                        selected = selectedMetric == HealthCadenceMetric.DISTANCE_KM,
                                        onClick = { selectedMetric = HealthCadenceMetric.DISTANCE_KM },
                                        delta = deltaVsWeek(dailyHealth.daysLast7.map { it.valueFor(HealthCadenceMetric.DISTANCE_KM) }),
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    DailyVitalTile(
                                        icon = Icons.Rounded.Timer,
                                        value = "${dailyHealth.activeMinutesToday} min",
                                        caption = "of $activeGoal active",
                                        tone = CapsuleTone.COBALT,
                                        selected = selectedMetric == HealthCadenceMetric.ACTIVE_MINUTES,
                                        onClick = { selectedMetric = HealthCadenceMetric.ACTIVE_MINUTES },
                                        progress = dailyHealth.activeMinutesToday / activeGoal.toFloat().coerceAtLeast(1f),
                                        delta = deltaVsWeek(dailyHealth.daysLast7.map { it.valueFor(HealthCadenceMetric.ACTIVE_MINUTES) }),
                                        modifier = Modifier.weight(1f),
                                    )
                                    DailyVitalTile(
                                        icon = Icons.Rounded.FitnessCenter,
                                        value = formatWeightValue(dailyHealth.volumeKgToday.toDouble(), unitSystem),
                                        caption = "lifted",
                                        tone = CapsuleTone.VIOLET,
                                        selected = selectedMetric == HealthCadenceMetric.VOLUME_KG,
                                        onClick = { selectedMetric = HealthCadenceMetric.VOLUME_KG },
                                        delta = deltaVsWeek(dailyHealth.daysLast7.map { it.valueFor(HealthCadenceMetric.VOLUME_KG) }),
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Column(
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            SectionHeader("This week")
                            WeekCard(dailyHealth, selectedMetric, appSettings.unitSystem)
                        }
                    }

                    primaryGuild?.let { guild ->
                        item {
                            Column(
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                SectionHeader(guild.name, action = "Full table", onAction = { onOpenGuild(guild.id) })
                                GuildStandingCard(
                                    scope = guildScope,
                                    entries = guildLeaderboard,
                                    currentUserId = user?.id,
                                    onSelectScope = { viewModel.setGuildLeaderboardScope(it) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    finishUi?.let { ui ->
        val comp = activeCompetitions.find { it.id == ui.competitionId }
        FinishDayDialog(
            challengeName = comp?.name ?: "Challenge",
            unitLabel = comp?.unitLabel,
            ui = ui,
            onPost = finishViewModel::post,
            onDismiss = finishViewModel::dismiss,
            unitSystem = appSettings.unitSystem,
        )
    }

    celebration?.let { done ->
        val comp = activeCompetitions.find { it.id == done.competitionId }
        CelebrationScreen(
            celebration = done,
            challengeName = comp?.name.orEmpty(),
            unitLabel = comp?.unitLabel,
            unitSystem = appSettings.unitSystem,
            onDone = finishViewModel::closeCelebration,
            onSeePost = {
                finishViewModel.closeCelebration()
                onOpenPost(done.postId)
            },
        )
    }

    if (showStrengthSheet) {
        val activeStrengthId = activeCompetitions
            .find { it.id == selectedCompId && it.metricType == "VOLUME_KG" }?.id
        ManualStrengthLogSheet(
            unitSystem = appSettings.unitSystem,
            onDismiss = { showStrengthSheet = false },
            onSubmit = { exercise, sets, reps, weightKg ->
                val reached = targetReached(featuredDetail?.takeIf { it.id == activeStrengthId }, user?.id)
                viewModel.logStrengthVolume(exercise, sets, reps, weightKg, competitionId = activeStrengthId) {
                    activeStrengthId?.let { finishViewModel.offerAfterLog(it, reached, user?.id) }
                }
            },
        )
    }

    quickLogTarget?.let { (comp, detail) ->
        val unitLabel = detail?.unitLabel ?: detail?.rulesConfig?.unitLabel ?: comp.unitLabel
        val defaultVal = detail?.currentPeriod?.let { maxOf(1.0, it.effectiveTarget - it.myValue) }
        SharedQuickMetricLogSheet(
            metricType = comp.metricType,
            unitLabel = unitLabel,
            defaultExercise = detail?.rulesConfig?.exerciseFilter,
            defaultValue = defaultVal,
            onDismiss = { quickLogTarget = null },
            onSubmit = { exerciseName, value ->
                val reached = targetReached(detail, user?.id)
                viewModel.logCompetitionMetric(
                    competitionId = comp.id,
                    metricType = comp.metricType,
                    value = value,
                    exerciseName = exerciseName,
                    unitLabel = unitLabel,
                    onLogged = { finishViewModel.offerAfterLog(comp.id, reached, user?.id) },
                )
            },
        )
    }
}

@Composable
private fun StreakPill(days: Int) {
    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainer, border = cardBorder()) {
        Row(
            modifier = Modifier.heightIn(min = 36.dp).padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.LocalFireDepartment,
                contentDescription = "Day streak",
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(18.dp),
            )
            Text(if (days == 1) "1 day" else "$days days", style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun LevelPill(level: Int, totalXp: Int) {
    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainer, border = cardBorder()) {
        Row(
            modifier = Modifier.heightIn(min = 36.dp).padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("L$level", style = MaterialTheme.typography.labelLarge)
            Text("·", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                String.format(Locale.US, "%,d XP", totalXp),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.tertiary,
            )
        }
    }
}

@Composable
private fun ChallengeChip(
    label: String,
    selected: Boolean,
    idleColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        color = if (selected) MaterialTheme.colorScheme.onSurface else idleColor,
        border = if (selected) null else cardBorder(),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
        )
    }
}

@Composable
private fun WeekCard(summary: DailyHealthSummary, metric: HealthCadenceMetric, unitSystem: UnitSystem) {
    val week = if (summary.weekDays.size == 7) summary.weekDays else summary.daysLast7
    val name = when (metric) {
        HealthCadenceMetric.STEPS -> "Steps"
        HealthCadenceMetric.DISTANCE_KM -> "Distance"
        HealthCadenceMetric.ACTIVE_MINUTES -> "Active minutes"
        HealthCadenceMetric.VOLUME_KG -> "Strength"
    }
    val max = week.maxOfOrNull { it.valueFor(metric) }?.coerceAtLeast(1.0) ?: 1.0

    AppCard(padding = 14.dp) {
        Text(
            formatMetricValue(week.sumOf { it.valueFor(metric) }, metric.metricType, null, unitSystem),
            style = MaterialTheme.typography.headlineMedium,
        )
        Text(
            "$name · ${activeDaysLabel(summary.activeDaysThisWeek)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth().height(if (week.any { it.valueFor(metric) > 0.0 }) 72.dp else 30.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            week.forEach { day ->
                val value = day.valueFor(metric)
                val fraction = if (!day.isFuture && value > 0.0) (value / max).toFloat().coerceIn(0.14f, 1f) else 0.08f
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                        Box(
                            Modifier
                                .fillMaxWidth(0.72f)
                                .fillMaxHeight(fraction)
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (day.isToday) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = if (value > 0.0) 0.28f else 0.08f)
                                    },
                                ),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        day.dayLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (day.isToday) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun GuildStandingCard(
    scope: String,
    entries: List<GuildLeaderboardEntryDto>,
    currentUserId: String?,
    onSelectScope: (String) -> Unit,
) {
    val standing = remember(entries, currentUserId, scope) {
        computeGuildStandingSummary(entries, currentUserId, scope)
    }
    val gap = if (standing.gapLabel.startsWith("Leading by +")) {
        standing.gapLabel.removePrefix("Leading by +") + " ahead"
    } else {
        standing.gapLabel
    }

    AppCard(padding = 18.dp) {
        val rank = standing.myRank
        if (rank != null || gap.isEmpty()) {
            Text(rank?.let { "${ordinal(it)} of ${standing.totalMembers}" } ?: "Not ranked yet", style = MaterialTheme.typography.headlineMedium)
        }
        if (gap.isNotEmpty()) Text(gap, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            modifier = Modifier.padding(top = 14.dp).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("monthly" to "Monthly", "all_time" to "All-time", "streaks" to "Streaks").forEach { (key, label) ->
                ChallengeChip(label, scope == key, MaterialTheme.colorScheme.surfaceContainerHighest) { onSelectScope(key) }
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        )
        guildCardRows(entries, currentUserId).forEach { entry ->
            val isMe = currentUserId != null && entry.userId == currentUserId
            val first = entry.rank == 1 && entry.score > 0
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    rankLabel(entry),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (first) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(18.dp),
                )
                GuildAvatar(name = entry.username, avatarUrl = entry.avatarUrl, size = 32.dp)
                Text(
                    if (isMe) "${entry.username} (You)" else entry.username,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    if (scope == "streaks") "${entry.score}d" else String.format(Locale.US, "%,d XP", entry.score),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (first) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
