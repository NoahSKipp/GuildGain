package com.guildgain.app.ui.home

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import com.guildgain.app.core.database.CachedCompetitionEntity
import com.guildgain.app.core.database.CachedGuildEntity
import com.guildgain.app.core.health.HealthConnectAvailability
import com.guildgain.app.core.network.dto.CompetitionDetailDto
import com.guildgain.app.core.network.dto.GuildLeaderboardEntryDto
import com.guildgain.app.core.theme.AmberGold
import com.guildgain.app.core.theme.GuildGainNumericStyles
import com.guildgain.app.ui.components.EmptyStateCard
import com.guildgain.app.ui.components.GuildAvatar
import com.guildgain.app.ui.components.HairlineSectionCard
import com.guildgain.app.ui.components.HomeSkeleton
import com.guildgain.app.ui.components.HorizontalComparisonBar
import com.guildgain.app.ui.components.ManualStrengthLogSheet
import com.guildgain.app.ui.components.ProgressRing
import com.guildgain.app.ui.components.SportCategoryChip
import com.guildgain.app.ui.components.XpPill
import com.guildgain.app.ui.components.formatMetricValue
import com.guildgain.app.ui.components.formatWinCondition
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
) {
    val user by viewModel.user.collectAsState()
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
    var selectedMetric by remember { mutableStateOf(HealthCadenceMetric.STEPS) }
    val todayLabel = remember {
        LocalDate.now()
            .format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.US))
            .uppercase(Locale.US)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract(),
    ) {
        viewModel.checkPermissions()
        viewModel.refresh(syncHealth = true)
    }

    LaunchedEffect(syncMessage) {
        syncMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearSyncMessage()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onCreateCompetition,
                shape = RoundedCornerShape(14.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "New challenge")
            }
        },
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { viewModel.refresh(syncHealth = true) },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (isInitialLoading && user == null) {
                HomeSkeleton()
            } else {
                val featured = activeCompetitions.find { it.id == selectedCompId }
                    ?: activeCompetitions.firstOrNull()
                val secondary = if (featured != null) {
                    activeCompetitions.filter { it.id != featured.id }
                } else {
                    emptyList()
                }
                val matchingDetail = featuredDetail?.takeIf { featured != null && it.id == featured.id }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Compact header with inline mono telemetry
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = todayLabel,
                                style = GuildGainNumericStyles.Eyebrow,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "Today",
                                style = MaterialTheme.typography.headlineMedium,
                            )
                            user?.let {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Level ${it.level}",
                                        style = GuildGainNumericStyles.MetricSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text("·", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = "${it.totalXp} XP",
                                        style = GuildGainNumericStyles.MetricSmall,
                                        color = AmberGold,
                                    )
                                    Text("·", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = "${it.currentStreak}d streak",
                                        style = GuildGainNumericStyles.MetricSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    // 1. Google Health Daily Insights Card
                    item {
                        GoogleHealthInsightsCard(
                            summary = dailyHealth,
                            selectedMetric = selectedMetric,
                            onSelectMetric = { selectedMetric = it },
                            healthAvailability = viewModel.healthConnectAvailability,
                            hasPermissions = hasPermissions,
                            lastSyncLabel = lastSyncLabel,
                            onConnect = { permissionLauncher.launch(viewModel.requiredHealthPermissions) },
                            onSync = { viewModel.refresh(syncHealth = true) },
                        )
                    }

                    // 2. Featured Active Competition + Standing Insights + Live Head-to-Head Leaderboard
                    item {
                        if (featured != null) {
                            FeaturedCompetitionAnchor(
                                allActive = activeCompetitions,
                                competition = featured,
                                detail = matchingDetail,
                                currentUserId = user?.id,
                                onSelectCompetition = { viewModel.selectCompetition(it) },
                                onOpen = { onOpenCompetition(featured.id) },
                                onLogLift = { showStrengthSheet = true },
                            )
                        } else {
                            EmptyStateCard(
                                title = "No active competitions",
                                subtitle = "Launch a running, steps, strength, or cardio preset to start tracking standings.",
                                actionLabel = "Create challenge",
                                onAction = onCreateCompetition,
                            )
                        }
                    }

                    // 3. Active Guild Leaderboard & Standing Card
                    primaryGuild?.let { guild ->
                        item {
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

                    // 4. Secondary Active Competitions Ledger (with live rank & gap)
                    if (secondary.isNotEmpty()) {
                        item {
                            HairlineSectionCard {
                                Text(
                                    text = "OTHER ACTIVE (${secondary.size})",
                                    style = GuildGainNumericStyles.Eyebrow,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                )
                                secondary.forEach { comp ->
                                    val gap = (comp.leaderValue - comp.myCurrentValue).coerceAtLeast(0.0)
                                    val isFirst = comp.myRank == 1
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onOpenCompetition(comp.id) }
                                            .padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f).padding(end = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            Text(
                                                text = comp.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = "${formatMetricValue(comp.myCurrentValue, comp.metricType)} · ${formatTimeRemaining(comp.endTime)}",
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
                                                    comp.myRank != null -> "#${comp.myRank} · -${formatMetricValue(gap, comp.metricType)}"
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

                    // 5. Recent Logs Ledger
                    item {
                        HairlineSectionCard {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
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
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable { showStrengthSheet = true },
                                )
                            }

                            if (recentActivities.isEmpty()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Text(
                                    text = "No workouts logged yet. Sync Health Connect or log a lift.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp),
                                )
                            } else {
                                recentActivities.forEach { act ->
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = formatMetricValue(act.value, act.metricType),
                                                style = GuildGainNumericStyles.MetricSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = if (act.source == "HEALTH_CONNECT") "Health Connect" else "Manual log",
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

                    item { Spacer(modifier = Modifier.height(72.dp)) }
                }
            }
        }
    }

    if (showStrengthSheet) {
        ManualStrengthLogSheet(
            onDismiss = { showStrengthSheet = false },
            onSubmit = { exercise, sets, reps, weightKg ->
                viewModel.logStrengthVolume(exercise, sets, reps, weightKg)
            },
        )
    }
}

@Composable
private fun GoogleHealthInsightsCard(
    summary: DailyHealthSummary,
    selectedMetric: HealthCadenceMetric,
    onSelectMetric: (HealthCadenceMetric) -> Unit,
    healthAvailability: HealthConnectAvailability,
    hasPermissions: Boolean,
    lastSyncLabel: String,
    onConnect: () -> Unit,
    onSync: () -> Unit,
) {
    val stepsPct = (summary.stepsToday / 10_000f).coerceIn(0f, 1f)
    val activePct = (summary.activeMinutesToday / 45f).coerceIn(0f, 1f)

    HairlineSectionCard {
        // Header + Sync Control
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "GOOGLE HEALTH · TODAY",
                        style = GuildGainNumericStyles.Eyebrow,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${summary.activeDaysLast7}/7d",
                        style = GuildGainNumericStyles.MetricSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = when {
                        healthAvailability != HealthConnectAvailability.AVAILABLE ->
                            "Health Connect unavailable · manual logs"
                        !hasPermissions ->
                            "Grant permissions for auto-sync"
                        else -> lastSyncLabel
                    },
                    style = GuildGainNumericStyles.MetricSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (healthAvailability == HealthConnectAvailability.AVAILABLE && !hasPermissions) {
                OutlinedButton(
                    onClick = onConnect,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Text("Connect")
                }
            } else {
                IconButton(onClick = onSync) {
                    Icon(
                        imageVector = Icons.Rounded.Sync,
                        contentDescription = "Sync now",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Hairline 2x2 Vitals Matrix
        Row(modifier = Modifier.fillMaxWidth()) {
            VitalCell(
                label = "Steps",
                value = String.format(Locale.US, "%,d", summary.stepsToday),
                subtitle = summary.stepsDeltaPct?.let {
                    "${if (it >= 0) "+" else ""}$it% vs 7d avg"
                } ?: "${(stepsPct * 100).toInt()}% of 10k goal",
                progress = stepsPct,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(88.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant),
            )
            VitalCell(
                label = "Distance",
                value = String.format(Locale.US, "%.1f km", summary.distanceKmToday),
                subtitle = String.format(Locale.US, "%.1f km (7d)", summary.distanceKm7dTotal),
                progress = null,
                modifier = Modifier.weight(1f),
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(modifier = Modifier.fillMaxWidth()) {
            VitalCell(
                label = "Active time",
                value = "${summary.activeMinutesToday} min",
                subtitle = "Avg ${summary.activeMinutes7dAvg}m/d",
                progress = activePct,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(88.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant),
            )
            VitalCell(
                label = "Strength",
                value = String.format(Locale.US, "%,d kg", summary.volumeKgToday),
                subtitle = String.format(Locale.US, "%,d kg (7d)", summary.volumeKg7dTotal),
                progress = null,
                modifier = Modifier.weight(1f),
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Real 7-Day Cadence Strip
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    HealthCadenceMetric.entries.forEach { metric ->
                        val active = metric == selectedMetric
                        Surface(
                            onClick = { onSelectMetric(metric) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            Text(
                                text = metric.label,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            if (summary.daysLast7.isNotEmpty()) {
                val maxVal = summary.daysLast7.maxOfOrNull { it.valueFor(selectedMetric) }?.coerceAtLeast(1.0) ?: 1.0
                val avg7d = summary.daysLast7.sumOf { it.valueFor(selectedMetric) } / 7.0
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    summary.daysLast7.forEach { day ->
                        val value = day.valueFor(selectedMetric)
                        val fraction = if (value > 0.0) (value / maxVal).toFloat().coerceIn(0.14f, 1f) else 0.08f
                        val barColor = when {
                            day.isToday && value > 0.0 -> MaterialTheme.colorScheme.primary
                            value > 0.0 -> MaterialTheme.colorScheme.outline
                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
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
                                    .fillMaxHeight(fraction * 0.72f)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(barColor),
                            )
                            Spacer(modifier = Modifier.height(5.dp))
                            Text(
                                text = day.dayLabel,
                                style = GuildGainNumericStyles.MetricSmall,
                                fontWeight = if (day.isToday) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (day.isToday) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Text(
                    text = "7d avg: ${formatMetricValue(avg7d, selectedMetric.metricType)}",
                    style = GuildGainNumericStyles.MetricSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun VitalCell(
    label: String,
    value: String,
    subtitle: String,
    progress: Float?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = GuildGainNumericStyles.MetricMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (progress != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                if (progress > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress.coerceAtLeast(0.04f))
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
        } else {
            Spacer(modifier = Modifier.height(3.dp))
        }
        Text(
            text = subtitle,
            style = GuildGainNumericStyles.MetricSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun FeaturedCompetitionAnchor(
    allActive: List<CachedCompetitionEntity>,
    competition: CachedCompetitionEntity,
    detail: CompetitionDetailDto?,
    currentUserId: String?,
    onSelectCompetition: (String) -> Unit,
    onOpen: () -> Unit,
    onLogLift: () -> Unit,
) {
    val denominator = competition.targetValue
        ?: competition.leaderValue.coerceAtLeast(1.0)
    val progress = (competition.myCurrentValue / denominator).toFloat().coerceIn(0f, 1f)
    val isFirst = competition.myRank == 1
    val standing = remember(competition, detail, currentUserId) {
        computeCompetitionStandingInsight(competition, detail, currentUserId)
    }

    HairlineSectionCard {
        if (allActive.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                allActive.forEach { c ->
                    val selected = c.id == competition.id
                    Surface(
                        onClick = { onSelectCompetition(c.id) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Text(
                            text = c.name,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }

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
                    modifier = Modifier.weight(1f).padding(end = 10.dp),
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
                        )
                    }
                    Text(
                        text = competition.name,
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    XpPill(competition.calculatedXpPool)
                    Text(
                        text = formatTimeRemaining(competition.endTime),
                        style = GuildGainNumericStyles.MetricSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                ProgressRing(
                    progress = progress,
                    valueText = "${(progress * 100).toInt()}%",
                    labelText = competition.myRank?.let { "Rank #$it" } ?: "Open",
                    accentColor = if (isFirst) AmberGold else MaterialTheme.colorScheme.primary,
                    size = 104.dp,
                    strokeWidth = 9.dp,
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = formatMetricValue(competition.myCurrentValue, competition.metricType),
                        style = GuildGainNumericStyles.MetricLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = buildString {
                            competition.targetValue?.let {
                                append("of ${formatMetricValue(it, competition.metricType)} · ")
                            }
                            append("${competition.participantCount} players")
                        },
                        style = GuildGainNumericStyles.MetricSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onLogLift,
                            shape = RoundedCornerShape(10.dp),
                            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        ) {
                            Text("Log")
                        }
                        OutlinedButton(
                            onClick = onOpen,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Text("Standings")
                        }
                    }
                }
            }

            // Actionable Standing Insights Strip
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "STANDING",
                            style = GuildGainNumericStyles.Eyebrow,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = standing.gapLabel,
                            style = GuildGainNumericStyles.MetricSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    standing.paceLabel?.let { pace ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "PACE",
                                style = GuildGainNumericStyles.Eyebrow,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = pace,
                                style = GuildGainNumericStyles.MetricSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "PAYOUT",
                            style = GuildGainNumericStyles.Eyebrow,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = standing.payoutLabel,
                            style = GuildGainNumericStyles.MetricSmall,
                            color = if (standing.inPayoutZone && standing.projectedXp > 0) {
                                AmberGold
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }

            // Live Head-to-Head Active Leaderboard
            if (detail != null && detail.participants.isNotEmpty()) {
                val sorted = detail.participants.sortedBy { it.rank }.take(4)
                val maxVal = maxOf(
                    detail.targetValue ?: 0.0,
                    sorted.maxOfOrNull { it.currentValue } ?: 0.0,
                    1.0,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "HEAD-TO-HEAD PACE",
                        style = GuildGainNumericStyles.Eyebrow,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    sorted.forEach { p ->
                        val isLeader = p.rank == 1
                        val isMe = currentUserId != null && p.userId == currentUserId
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "${p.rank}",
                                style = GuildGainNumericStyles.MetricSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isLeader) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.End,
                                modifier = Modifier.width(16.dp),
                            )
                            GuildAvatar(name = p.displayName, avatarUrl = p.avatarUrl, size = 28.dp)
                            HorizontalComparisonBar(
                                label = if (isMe) "${p.displayName} (You)" else p.displayName,
                                valueText = formatMetricValue(p.currentValue, detail.metricType),
                                fraction = (p.currentValue / maxVal).toFloat(),
                                color = when {
                                    isLeader -> AmberGold
                                    isMe -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.outline
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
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
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = guild.name.uppercase(Locale.US),
                style = GuildGainNumericStyles.Eyebrow,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "Full table",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable(onClick = onOpenGuild),
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf("monthly" to "Monthly", "all_time" to "All-time", "streaks" to "Streaks").forEach { (key, label) ->
                val active = scope == key
                Surface(
                    onClick = { onSelectScope(key) },
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }

        if (entries.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = standing.myRank?.let { "#$it of ${standing.totalMembers}" } ?: "${standing.totalMembers} ranked",
                    style = GuildGainNumericStyles.MetricSmall,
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

            entries.take(4).forEach { entry ->
                val isFirst = entry.rank == 1
                val isMe = currentUserId != null && entry.userId == currentUserId
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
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
                            fontWeight = FontWeight.SemiBold,
                            color = if (isFirst) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(16.dp),
                        )
                        GuildAvatar(name = entry.displayName, avatarUrl = entry.avatarUrl, size = 28.dp)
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
                            style = GuildGainNumericStyles.MetricSmall,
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
