package com.guildgain.app.ui.home

import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.runtime.saveable.rememberSaveable
import com.guildgain.app.ui.feed.FeedViewModel
import com.guildgain.app.ui.feed.feedItems
import androidx.hilt.navigation.compose.hiltViewModel
import com.guildgain.app.ui.feed.FinishButton
import com.guildgain.app.ui.feed.FinishDayDialog
import com.guildgain.app.ui.feed.FinishDayViewModel
import com.guildgain.app.ui.feed.FinishState
import com.guildgain.app.ui.feed.finishState
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.PermissionController
import com.guildgain.app.core.database.CachedCompetitionEntity
import com.guildgain.app.core.database.CachedGuildEntity
import com.guildgain.app.core.health.HealthConnectAvailability
import com.guildgain.app.core.network.dto.CompetitionDetailDto
import com.guildgain.app.core.network.dto.GuildLeaderboardEntryDto
import com.guildgain.app.core.prefs.UnitSystem
import com.guildgain.app.core.prefs.WeekStartDay
import com.guildgain.app.core.theme.AmberGold
import com.guildgain.app.core.theme.DarkCanopy
import com.guildgain.app.core.theme.GuildGainNumericStyles
import com.guildgain.app.core.theme.LightCanopy
import com.guildgain.app.ui.components.ArenaSectionHeader
import com.guildgain.app.ui.components.CapsuleTone
import com.guildgain.app.ui.components.DailyVitalTile
import com.guildgain.app.ui.components.EmptyStateCard
import com.guildgain.app.ui.components.GuildAvatar
import com.guildgain.app.ui.components.HairlineSectionCard
import com.guildgain.app.ui.components.HeadToHeadMatchupCard
import com.guildgain.app.ui.components.HomeSkeleton
import com.guildgain.app.ui.components.ManualStrengthLogSheet
import com.guildgain.app.ui.components.ProportionalRaceTrack
import com.guildgain.app.ui.components.PunchCardCell
import com.guildgain.app.ui.components.PunchCardDotGrid
import com.guildgain.app.ui.components.PunchDotState
import com.guildgain.app.ui.components.SharedQuickMetricLogSheet
import com.guildgain.app.ui.components.SportCategoryChip
import com.guildgain.app.ui.components.XpPill
import com.guildgain.app.ui.components.formatDistanceValue
import com.guildgain.app.ui.components.formatMetricValue
import com.guildgain.app.ui.components.formatWeightValue
import com.guildgain.app.ui.components.formatWinCondition
import com.guildgain.app.ui.components.isAppDarkTheme
import java.time.Duration
import java.time.Instant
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
    deletedPostId: String? = null,
    finishViewModel: FinishDayViewModel = hiltViewModel(),
    feedViewModel: FeedViewModel = hiltViewModel(),
) {
    val feed by feedViewModel.state.collectAsState()
    var showFeed by rememberSaveable { mutableStateOf(false) }
    // Runs when Feed is picked and again on the way back from another screen.
    LaunchedEffect(showFeed) { if (showFeed) feedViewModel.update() }
    LaunchedEffect(deletedPostId) { deletedPostId?.let(feedViewModel::remove) }
    val dayStatus by finishViewModel.status.collectAsState()
    val finishUi by finishViewModel.ui.collectAsState()
    val finishMessage by finishViewModel.message.collectAsState()
    val user by viewModel.user.collectAsState()
    val appSettings by viewModel.appSettings.collectAsState()
    val activeCompetitions by viewModel.activeCompetitions.collectAsState()
    val selectedCompId by viewModel.selectedCompetitionId.collectAsState()
    val featuredDetail by viewModel.featuredDetail.collectAsState()
    val dailyHealth by viewModel.dailyHealthSummary.collectAsState()
    val primaryGuild by viewModel.primaryGuild.collectAsState()
    val guildScope by viewModel.guildLeaderboardScope.collectAsState()
    val guildLeaderboard by viewModel.guildLeaderboard.collectAsState()
    val recentActivities by viewModel.recentActivities.collectAsState()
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

    val isDark = isAppDarkTheme()
    val arenaWashTop = if (isDark) DarkCanopy else LightCanopy
    val chartAccent = MaterialTheme.colorScheme.primary
    val dailyQuestAccent = MaterialTheme.colorScheme.secondary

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

    // Zero insets on inner Scaffold so our Arena header wash bleeds seamlessly behind the status bar
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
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
                val secondary = if (featured != null) {
                    activeCompetitions.filter { it.id != featured.id }
                } else {
                    emptyList()
                }
                val matchingDetail = featuredDetail?.takeIf { featured != null && it.id == featured.id }

                // Reload on a challenge switch, after a log, and after a session is removed elsewhere.
                LaunchedEffect(featured?.id, featured?.myCurrentValue, matchingDetail) {
                    featured?.let { finishViewModel.load(it.id) }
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
                        if (showFeed && listState.firstVisibleItemIndex > 0) {
                            drawRect(barColor, size = Size(size.width, statusBar.getTop(this).toFloat()))
                        }
                    },
                    contentPadding = PaddingValues(bottom = 28.dp),
                ) {
                    // 1. Seamless Edge-to-Edge Arena Header (flows behind status bar, zero black bar!)
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            arenaWashTop,
                                            MaterialTheme.colorScheme.background,
                                        ),
                                    ),
                                )
                                .statusBarsPadding()
                                .padding(horizontal = 18.dp)
                                .padding(top = 6.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().height(com.guildgain.app.ui.components.AppTopBarHeight),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    GuildAvatar(
                                        name = user?.displayName ?: "Athlete",
                                        avatarUrl = user?.avatarUrl,
                                        size = 44.dp,
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        Text(
                                            text = todayLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = user?.displayName?.substringBefore(' ')?.let { "Hey, $it" } ?: "Today",
                                            style = MaterialTheme.typography.headlineSmall.copy(
                                                fontWeight = FontWeight.ExtraBold,
                                                letterSpacing = (-0.5).sp,
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    user?.let {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainer,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = "L${it.level}",
                                                    style = GuildGainNumericStyles.MetricSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                )
                                                Text("·", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Text(
                                                    text = "${it.totalXp} XP",
                                                    style = GuildGainNumericStyles.MetricSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = AmberGold,
                                                )
                                            }
                                        }
                                    }
                                    Surface(
                                        onClick = {
                                            if (viewModel.healthConnectAvailability == HealthConnectAvailability.AVAILABLE && !hasPermissions) {
                                                permissionLauncher.launch(viewModel.requiredHealthPermissions)
                                            } else {
                                                viewModel.refresh(syncHealth = true)
                                            }
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Sync,
                                                contentDescription = "Sync Health Connect",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                listOf("Today", "Feed").forEachIndexed { index, label ->
                                    SegmentedButton(
                                        selected = showFeed == (index == 1),
                                        onClick = { showFeed = index == 1 },
                                        shape = SegmentedButtonDefaults.itemShape(index, 2),
                                        icon = {},
                                        colors = SegmentedButtonDefaults.colors(
                                            activeContainerColor = MaterialTheme.colorScheme.primary,
                                            activeContentColor = MaterialTheme.colorScheme.onPrimary,
                                        ),
                                    ) { Text(label) }
                                }
                            }

                            // Challenge Switcher + Quick Create Pill Row
                            if (!showFeed) Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                activeCompetitions.forEach { comp ->
                                    val selected = featured?.id == comp.id
                                    Surface(
                                        onClick = { viewModel.selectCompetition(comp.id) },
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainer
                                        },
                                        border = if (selected) null else BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                        ),
                                    ) {
                                        Text(
                                            text = comp.name,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            ),
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                        )
                                    }
                                }
                                Surface(
                                    onClick = onCreateCompetition,
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = "New challenge",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                        )
                                    }
                                }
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

                    // 2. HERO ANCHOR #1 (Above the Fold) — GuildGain Clubhouse Scoreboard Stage
                    item {
                        Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)) {
                            if (featured != null) {
                                ClubhouseChallengeStage(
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
                                    dailyQuestAccent = dailyQuestAccent,
                                    chartAccent = chartAccent,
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

                    // 3. DAILY PULSE — GuildGain's Original 2x2 Tactile Icon Grid
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp)
                                .padding(top = 18.dp, bottom = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ArenaSectionHeader(
                                title = "Daily pulse",
                                trailing = {
                                    val needsConnect =
                                        viewModel.healthConnectAvailability == HealthConnectAvailability.AVAILABLE && !hasPermissions
                                    val statusLabel = when {
                                        viewModel.healthConnectAvailability != HealthConnectAvailability.AVAILABLE -> "Manual logs"
                                        needsConnect -> "Connect Health"
                                        else -> lastSyncLabel
                                    }
                                    Surface(
                                        onClick = {
                                            if (needsConnect) {
                                                permissionLauncher.launch(viewModel.requiredHealthPermissions)
                                            } else {
                                                viewModel.refresh(syncHealth = true)
                                            }
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (needsConnect) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainer
                                        },
                                    ) {
                                        Text(
                                            text = statusLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (needsConnect) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        )
                                    }
                                },
                            )

                            val stepsGoal = appSettings.dailyStepsGoal
                            val activeGoal = appSettings.dailyActiveMinutesGoal
                            val unitSystem = appSettings.unitSystem
                            val stepsPct = (dailyHealth.stepsToday / stepsGoal.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                            val activePct = (dailyHealth.activeMinutesToday / activeGoal.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                DailyVitalTile(
                                    icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
                                    label = "Steps",
                                    value = String.format(Locale.US, "%,d", dailyHealth.stepsToday),
                                    subtitle = dailyHealth.stepsDeltaPct?.let {
                                        "${if (it >= 0) "+" else ""}$it% vs 7d avg"
                                    } ?: String.format(Locale.US, "Goal %,d", stepsGoal),
                                    progress = stepsPct,
                                    tone = CapsuleTone.EMERALD,
                                    selected = selectedMetric == HealthCadenceMetric.STEPS,
                                    onClick = { selectedMetric = HealthCadenceMetric.STEPS },
                                    modifier = Modifier.weight(1f),
                                )
                                DailyVitalTile(
                                    icon = Icons.AutoMirrored.Rounded.DirectionsRun,
                                    label = "Distance",
                                    value = formatDistanceValue(dailyHealth.distanceKmToday, unitSystem),
                                    subtitle = "${formatDistanceValue(dailyHealth.distanceKm7dTotal, unitSystem)} · 7d",
                                    tone = CapsuleTone.CORAL,
                                    selected = selectedMetric == HealthCadenceMetric.DISTANCE_KM,
                                    onClick = { selectedMetric = HealthCadenceMetric.DISTANCE_KM },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                DailyVitalTile(
                                    icon = Icons.Rounded.Timer,
                                    label = "Active",
                                    value = "${dailyHealth.activeMinutesToday} min",
                                    subtitle = "Goal ${activeGoal}m · avg ${dailyHealth.activeMinutes7dAvg}m",
                                    progress = activePct,
                                    tone = CapsuleTone.COBALT,
                                    selected = selectedMetric == HealthCadenceMetric.ACTIVE_MINUTES,
                                    onClick = { selectedMetric = HealthCadenceMetric.ACTIVE_MINUTES },
                                    modifier = Modifier.weight(1f),
                                )
                                DailyVitalTile(
                                    icon = Icons.Rounded.FitnessCenter,
                                    label = "Strength",
                                    value = formatWeightValue(dailyHealth.volumeKgToday.toDouble(), unitSystem),
                                    subtitle = "${formatWeightValue(dailyHealth.volumeKg7dTotal.toDouble(), unitSystem)} · 7d",
                                    tone = CapsuleTone.VIOLET,
                                    selected = selectedMetric == HealthCadenceMetric.VOLUME_KG,
                                    onClick = { selectedMetric = HealthCadenceMetric.VOLUME_KG },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    // 4. WEEKLY RHYTHM Bar Chart
                    item {
                        Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                            WeeklyCadenceCard(
                                summary = dailyHealth,
                                selectedMetric = selectedMetric,
                                unitSystem = appSettings.unitSystem,
                                onSelectMetric = { selectedMetric = it },
                                barAccentColor = chartAccent,
                            )
                        }
                    }

                    // 5. Guild Clubhouse Standing Card
                    primaryGuild?.let { guild ->
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                ArenaSectionHeader(title = "Guild clubhouse")
                                GuildStandingCard(
                                    guild = guild,
                                    scope = guildScope,
                                    entries = guildLeaderboard,
                                    currentUserId = user?.id,
                                    onSelectScope = { viewModel.setGuildLeaderboardScope(it) },
                                    onOpenGuild = { onOpenGuild(guild.id) },
                                )
                            }
                        }
                    }

                    // 6. Other Active Competitions
                    if (secondary.isNotEmpty()) {
                        item {
                            Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
                                HairlineSectionCard {
                                    Text(
                                        text = "OTHER ACTIVE (${secondary.size})",
                                        style = GuildGainNumericStyles.Eyebrow,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                                    )
                                    secondary.forEach { comp ->
                                        val gap = (comp.leaderValue - comp.myCurrentValue).coerceAtLeast(0.0)
                                        val isFirst = comp.myRank == 1
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onOpenCompetition(comp.id) }
                                                .padding(horizontal = 18.dp, vertical = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 10.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = comp.name,
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = "${formatMetricValue(comp.myCurrentValue, comp.metricType, comp.unitLabel, appSettings.unitSystem)} · ${formatTimeRemaining(comp.endTime)}",
                                                    style = GuildGainNumericStyles.MetricSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Text(
                                                    text = when {
                                                        isFirst -> "#1 · Lead"
                                                        comp.myRank != null -> "#${comp.myRank} · -${formatMetricValue(gap, comp.metricType, comp.unitLabel, appSettings.unitSystem)}"
                                                        else -> "Open"
                                                    },
                                                    style = GuildGainNumericStyles.MetricSmall,
                                                    color = if (isFirst) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                Icon(
                                                    imageVector = Icons.Rounded.ChevronRight,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 7. Recent Logs Ledger
                    item {
                        Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
                            HairlineSectionCard {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp, vertical = 14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "RECENT LOGS",
                                        style = GuildGainNumericStyles.Eyebrow,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = "+ Log lift",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.clickable { showStrengthSheet = true },
                                    )
                                }

                                if (recentActivities.isEmpty()) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                    Text(
                                        text = "No workouts logged yet. Sync Health Connect or log a session.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(18.dp),
                                    )
                                } else {
                                    recentActivities.forEach { act ->
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 18.dp, vertical = 12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = formatMetricValue(act.value, act.metricType, null, appSettings.unitSystem),
                                                    style = GuildGainNumericStyles.MetricSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                )
                                                Text(
                                                    text = act.title ?: if (act.source == "HEALTH_CONNECT") "Health Connect" else "Manual log",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            Text(
                                                text = formatRelativeInstant(act.recordedAt),
                                                style = GuildGainNumericStyles.MetricSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item { Spacer(modifier = Modifier.height(16.dp)) }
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
            unitSystem = appSettings.unitSystem,
        )
    }

    if (showStrengthSheet) {
        val activeStrengthId = activeCompetitions
            .find { it.id == selectedCompId && it.metricType == "VOLUME_KG" }?.id
        ManualStrengthLogSheet(
            unitSystem = appSettings.unitSystem,
            onDismiss = { showStrengthSheet = false },
            onSubmit = { exercise, sets, reps, weightKg ->
                viewModel.logStrengthVolume(exercise, sets, reps, weightKg, competitionId = activeStrengthId)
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
                viewModel.logCompetitionMetric(
                    competitionId = comp.id,
                    metricType = comp.metricType,
                    value = value,
                    exerciseName = exerciseName,
                )
            },
        )
    }
}

@Composable
private fun ClubhouseChallengeStage(
    competition: CachedCompetitionEntity,
    detail: CompetitionDetailDto?,
    currentUserId: String?,
    unitSystem: UnitSystem,
    onOpen: () -> Unit,
    onLogMetric: () -> Unit,
    finishState: FinishState,
    onFinish: () -> Unit,
    dailyQuestAccent: Color,
    chartAccent: Color,
) {
    val unitLabel = detail?.unitLabel ?: detail?.rulesConfig?.unitLabel ?: competition.unitLabel
    val denominator = competition.targetValue ?: competition.leaderValue.coerceAtLeast(1.0)
    val progress = (competition.myCurrentValue / denominator).toFloat().coerceIn(0f, 1f)
    val isFirst = competition.myRank == 1
    val isDailyRule = competition.winCondition == "DAILY_QUOTA_STREAK" || competition.winCondition == "LAST_STANDING"
    val playerCount = maxOf(
        competition.participantCount,
        detail?.participants?.size ?: 0,
        if (competition.joined) 1 else 0,
    )
    val stripeColor = when {
        isFirst && playerCount >= 2 -> AmberGold
        isDailyRule -> dailyQuestAccent
        else -> MaterialTheme.colorScheme.primary
    }

    val standing = remember(competition, detail, currentUserId, unitSystem) {
        computeCompetitionStandingInsight(competition, detail, currentUserId, unitSystem = unitSystem)
    }

    val todayKey = remember { LocalDate.now().toString() }
    val punchCells = remember(detail, currentUserId, todayKey) {
        if (!isDailyRule) return@remember emptyList<PunchCardCell>()
        val series = detail?.analytics?.dailySeries.orEmpty()
        if (series.isEmpty()) {
            val cpNum = detail?.currentPeriod?.periodNumber ?: 1
            List(14) { i ->
                val dayNum = i + 1
                PunchCardCell(
                    key = "p-$dayNum",
                    state = when {
                        dayNum == cpNum -> if ((detail?.currentPeriod?.myValue ?: 0.0) >= (detail?.currentPeriod?.effectiveTarget ?: 1.0)) {
                            PunchDotState.TODAY_ACTIVE
                        } else {
                            PunchDotState.TODAY_PENDING
                        }
                        else -> PunchDotState.EMPTY
                    },
                )
            }
        } else {
            series.takeLast(21).map { pt ->
                val myVal = currentUserId?.let { pt.values[it] } ?: 0.0
                val target = pt.dailyTarget ?: 0.0
                val met = myVal > 0.0 && (target <= 0.0 || myVal >= target)
                val isToday = pt.dateKey == todayKey
                PunchCardCell(
                    key = pt.dateKey,
                    state = when {
                        isToday && met -> PunchDotState.TODAY_ACTIVE
                        isToday -> PunchDotState.TODAY_PENDING
                        met -> PunchDotState.CLEARED
                        else -> PunchDotState.EMPTY
                    },
                )
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Bold colored top accent stripe (Arena signature)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(stripeColor),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SportCategoryChip(competition.sportCategory)
                            Text(
                                text = formatWinCondition(competition.winCondition),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = competition.name,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = standing.headline,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = stripeColor,
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FinishButton(state = finishState, onClick = onFinish, outlined = true)
                            XpPill(competition.calculatedXpPool)
                        }
                        Text(
                            text = formatTimeRemaining(competition.endTime),
                            style = GuildGainNumericStyles.MetricSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                val h2h = if (detail?.analytics?.mode == "HEAD_TO_HEAD") detail.analytics.headToHead else null
                if (detail != null && detail.analytics != null && h2h != null) {
                    HeadToHeadMatchupCard(
                        competition = detail,
                        analytics = detail.analytics,
                        h2h = h2h,
                        currentUserId = currentUserId,
                        compact = true,
                        actions = {
                            Button(
                                onClick = onLogMetric,
                                shape = RoundedCornerShape(999.dp),
                                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (competition.metricType == "VOLUME_KG") "Log lift" else "Log ${unitLabel ?: "progress"}")
                            }
                            OutlinedButton(
                                onClick = onOpen,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Text("Full matchup")
                            }
                        },
                    )
                } else {
                    // Scoreboard primary total + full-width stadium progress bar
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = formatMetricValue(competition.myCurrentValue, competition.metricType, unitLabel),
                                    style = GuildGainNumericStyles.MetricLarge.copy(
                                        fontSize = 30.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = (-0.8).sp,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = buildString {
                                        competition.targetValue?.let {
                                            append("of ${formatMetricValue(it, competition.metricType, unitLabel)} · ")
                                        }
                                        append(if (playerCount == 1) "1 player" else "$playerCount players")
                                    },
                                    style = GuildGainNumericStyles.MetricSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = stripeColor.copy(alpha = 0.16f),
                            ) {
                                Text(
                                    text = "${(progress * 100).toInt()}%",
                                    style = GuildGainNumericStyles.MetricSmall.copy(fontWeight = FontWeight.Bold),
                                    color = stripeColor,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f)),
                        ) {
                            if (progress > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(progress.coerceAtLeast(0.03f))
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(stripeColor),
                                )
                            }
                        }
                    }

                    // Tactile punch-card dot grid for daily/progressive challenges
                    if (isDailyRule && punchCells.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            PunchCardDotGrid(
                                cells = punchCells,
                                columns = 7,
                                title = detail?.currentPeriod?.label ?: "Daily rhythm",
                                summaryLabel = standing.secondaryMetricValue,
                                accentColor = chartAccent,
                                dotSize = 11.dp,
                                spacing = 7.dp,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    }

                    // Rule-aware tonal stat pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TonalStatTile(
                            label = "Standing",
                            value = standing.gapLabel,
                            modifier = Modifier.weight(1f),
                        )
                        if (standing.secondaryMetricTitle != null && standing.secondaryMetricValue != null) {
                            TonalStatTile(
                                label = standing.secondaryMetricTitle,
                                value = standing.secondaryMetricValue,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            TonalStatTile(
                                label = "Payout",
                                value = standing.payoutLabel,
                                highlightColor = if (standing.inPayoutZone && standing.projectedXp > 0) AmberGold else null,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    if (standing.secondaryMetricTitle != null && standing.secondaryMetricValue != null) {
                        TonalStatTile(
                            label = "Payout",
                            value = standing.payoutLabel,
                            highlightColor = if (standing.inPayoutZone && standing.projectedXp > 0) AmberGold else null,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    // Action row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onLogMetric,
                            shape = RoundedCornerShape(999.dp),
                            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (competition.metricType == "VOLUME_KG") "Log lift" else "Log ${unitLabel ?: "progress"}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = onOpen,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.weight(0.75f),
                        ) {
                            Text("Standings", maxLines = 1)
                        }
                    }

                    if (detail != null && detail.participants.size >= 2) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        ProportionalRaceTrack(
                            participants = detail.participants,
                            metricType = detail.metricType,
                            targetValue = detail.targetValue,
                            unitLabel = unitLabel,
                            currentUserId = currentUserId,
                            elapsedPct = detail.analytics?.timeProgress?.elapsedPct,
                            dayLabel = detail.analytics?.timeProgress?.dayLabel,
                            maxMarkers = 4,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WeeklyCadenceCard(
    summary: DailyHealthSummary,
    selectedMetric: HealthCadenceMetric,
    unitSystem: UnitSystem,
    onSelectMetric: (HealthCadenceMetric) -> Unit,
    barAccentColor: Color,
) {
    val weekSeries = if (summary.weekDays.size == 7) summary.weekDays else summary.daysLast7
    HairlineSectionCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Weekly rhythm",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${summary.activeDaysThisWeek} active days · ${if (summary.weekStartsOn == WeekStartDay.SUNDAY) "Sun–Sat" else "Mon–Sun"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val totalWeek = weekSeries.sumOf { it.valueFor(selectedMetric) }
                Text(
                    text = formatMetricValue(totalWeek, selectedMetric.metricType, null, unitSystem),
                    style = GuildGainNumericStyles.MetricSmall.copy(fontWeight = FontWeight.Bold),
                    color = barAccentColor,
                )
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                HealthCadenceMetric.entries.forEach { metric ->
                    val active = metric == selectedMetric
                    Surface(
                        onClick = { onSelectMetric(metric) },
                        shape = RoundedCornerShape(999.dp),
                        color = if (active) barAccentColor else MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Text(
                            text = metric.labelFor(unitSystem),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            if (weekSeries.isNotEmpty()) {
                val maxVal = weekSeries.maxOfOrNull { it.valueFor(selectedMetric) }?.coerceAtLeast(1.0) ?: 1.0
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    weekSeries.forEach { day ->
                        val value = day.valueFor(selectedMetric)
                        val fraction = if (!day.isFuture && value > 0.0) (value / maxVal).toFloat().coerceIn(0.14f, 1f) else 0.08f
                        val barColor = when {
                            day.isFuture -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f)
                            day.isToday && value > 0.0 -> MaterialTheme.colorScheme.secondary
                            value > 0.0 -> barAccentColor.copy(alpha = 0.52f)
                            else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f)
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.Bottom,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.72f)
                                    .fillMaxHeight(fraction * 0.78f)
                                    .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                                    .background(barColor),
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = day.dayLabel,
                                style = GuildGainNumericStyles.MetricSmall.copy(fontSize = 11.sp),
                                fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal,
                                color = when {
                                    day.isToday -> MaterialTheme.colorScheme.onSurface
                                    day.isFuture -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TonalStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    highlightColor: Color? = null,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                text = value,
                style = GuildGainNumericStyles.MetricSmall.copy(fontWeight = FontWeight.SemiBold),
                color = highlightColor ?: MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun GuildStandingCard(
    guild: CachedGuildEntity,
    scope: String,
    entries: List<GuildLeaderboardEntryDto>,
    currentUserId: String?,
    onSelectScope: (String) -> Unit,
    onOpenGuild: () -> Unit,
) {
    val standing = remember(entries, currentUserId, scope) {
        computeGuildStandingSummary(entries, currentUserId, scope)
    }

    HairlineSectionCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = guild.name,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "Full table",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable(onClick = onOpenGuild),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf("monthly" to "Monthly", "all_time" to "All-time", "streaks" to "Streaks").forEach { (key, label) ->
                val active = scope == key
                Surface(
                    onClick = { onSelectScope(key) },
                    shape = RoundedCornerShape(999.dp),
                    color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }

        if (entries.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = standing.myRank?.let { "#$it of ${standing.totalMembers}" } ?: "${standing.totalMembers} ranked",
                        style = GuildGainNumericStyles.MetricSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (standing.myRank == 1) AmberGold else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = standing.gapLabel,
                        style = GuildGainNumericStyles.MetricSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            entries.take(4).forEach { entry ->
                val isFirst = entry.rank == 1
                val isMe = currentUserId != null && entry.userId == currentUserId
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = "${entry.rank}",
                            style = GuildGainNumericStyles.MetricSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isFirst) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(16.dp),
                        )
                        GuildAvatar(name = entry.displayName, avatarUrl = entry.avatarUrl, size = 30.dp)
                        Text(
                            text = if (isMe) "${entry.displayName} (You)" else entry.displayName,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (scope == "streaks") {
                        Text(
                            text = "${entry.score}d",
                            style = GuildGainNumericStyles.MetricSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isFirst) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else if (isFirst) {
                        XpPill(entry.score)
                    } else {
                        Text(
                            text = String.format(Locale.US, "%,d XP", entry.score),
                            style = GuildGainNumericStyles.MetricSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private fun formatRelativeInstant(iso: String): String {
    val parsed = runCatching { Instant.parse(iso) }.getOrNull() ?: return ""
    val mins = Duration.between(parsed, Instant.now()).toMinutes().coerceAtLeast(0)
    return when {
        mins < 1 -> "now"
        mins < 60 -> "${mins}m ago"
        mins < 1440 -> "${mins / 60}h ago"
        else -> "${mins / 1440}d ago"
    }
}
