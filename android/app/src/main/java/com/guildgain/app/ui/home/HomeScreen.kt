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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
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
import com.guildgain.app.core.theme.AmberGold
import com.guildgain.app.core.theme.CobaltActionDark
import com.guildgain.app.core.theme.CobaltActionLight
import com.guildgain.app.core.theme.CobaltChartDark
import com.guildgain.app.core.theme.CobaltChartLight
import com.guildgain.app.core.theme.DarkCanopy
import com.guildgain.app.core.theme.GuildGainNumericStyles
import com.guildgain.app.core.theme.LightCanopy
import com.guildgain.app.ui.components.CapsuleTone
import com.guildgain.app.ui.components.EmptyStateCard
import com.guildgain.app.ui.components.GuildAvatar
import com.guildgain.app.ui.components.HairlineSectionCard
import com.guildgain.app.ui.components.HeadToHeadMatchupCard
import com.guildgain.app.ui.components.HomeSkeleton
import com.guildgain.app.ui.components.ManualStrengthLogSheet
import com.guildgain.app.ui.components.OrganicWaveDivider
import com.guildgain.app.ui.components.ProgressRing
import com.guildgain.app.ui.components.ProportionalRaceTrack
import com.guildgain.app.ui.components.PunchCardCell
import com.guildgain.app.ui.components.PunchCardDotGrid
import com.guildgain.app.ui.components.PunchDotState
import com.guildgain.app.ui.components.SculpturalGoalDial
import com.guildgain.app.ui.components.SharedQuickMetricLogSheet
import com.guildgain.app.ui.components.SportCategoryChip
import com.guildgain.app.ui.components.TonalMetricCapsule
import com.guildgain.app.ui.components.XpPill
import com.guildgain.app.ui.components.formatMetricValue
import com.guildgain.app.ui.components.formatWinCondition
import com.guildgain.app.ui.components.isAppDarkTheme
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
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
    var quickLogTarget by remember { mutableStateOf<Pair<CachedCompetitionEntity, CompetitionDetailDto?>?>(null) }
    var selectedMetric by remember { mutableStateOf(HealthCadenceMetric.STEPS) }
    val todayLabel = remember {
        LocalDate.now()
            .format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.US))
    }

    val isDark = isAppDarkTheme()
    val canopyBg = if (isDark) DarkCanopy else LightCanopy
    val cobaltAction = if (isDark) CobaltActionDark else CobaltActionLight
    val cobaltChart = if (isDark) CobaltChartDark else CobaltChartLight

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

                val openSmartLog: (CachedCompetitionEntity?, CompetitionDetailDto?) -> Unit = { comp, detail ->
                    if (comp == null || comp.metricType == "VOLUME_KG") {
                        showStrengthSheet = true
                    } else {
                        quickLogTarget = comp to detail
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 28.dp),
                ) {
                    // 1. Pine Canopy Expressive Cockpit (Fitbit-inspired hardware deck)
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(canopyBg)
                                .padding(horizontal = 20.dp, vertical = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            // Greeting & compact telemetry pills
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top,
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = todayLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = user?.displayName?.substringBefore(' ')?.let { "Hey, $it" } ?: "Today",
                                        style = MaterialTheme.typography.headlineMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = (-0.5).sp,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    user?.let {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                                    val syncStatusText = when {
                                        viewModel.healthConnectAvailability != HealthConnectAvailability.AVAILABLE -> "Manual mode"
                                        !hasPermissions -> "Connect Health"
                                        else -> lastSyncLabel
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
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Sync,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(13.dp),
                                            )
                                            Text(
                                                text = syncStatusText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }

                            // Asymmetric Hero Row: Chunky Steps Dial + 3 Color-Drenched Metric Capsules
                            val stepsGoal = 10_000f
                            val stepsPct = (dailyHealth.stepsToday / stepsGoal).coerceIn(0f, 1f)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                SculpturalGoalDial(
                                    progress = stepsPct,
                                    valueText = String.format(Locale.US, "%,d", dailyHealth.stepsToday),
                                    labelText = "steps today",
                                    sublabelText = dailyHealth.stepsDeltaPct?.let {
                                        "${if (it >= 0) "+" else ""}$it% vs 7d avg"
                                    } ?: "${(stepsPct * 100).toInt()}% of 10k",
                                    size = 152.dp,
                                    strokeWidth = 17.dp,
                                    accentColor = MaterialTheme.colorScheme.primary,
                                )

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    TonalMetricCapsule(
                                        icon = Icons.AutoMirrored.Rounded.DirectionsRun,
                                        label = "Distance",
                                        value = String.format(Locale.US, "%.1f km", dailyHealth.distanceKmToday),
                                        tone = CapsuleTone.EMERALD,
                                        onClick = { selectedMetric = HealthCadenceMetric.DISTANCE_KM },
                                    )
                                    TonalMetricCapsule(
                                        icon = Icons.Rounded.Timer,
                                        label = "Active",
                                        value = "${dailyHealth.activeMinutesToday} min",
                                        tone = CapsuleTone.COBALT,
                                        onClick = { selectedMetric = HealthCadenceMetric.ACTIVE_MINUTES },
                                    )
                                    TonalMetricCapsule(
                                        icon = Icons.Rounded.FitnessCenter,
                                        label = "Strength",
                                        value = String.format(Locale.US, "%,d kg", dailyHealth.volumeKgToday),
                                        tone = CapsuleTone.VIOLET,
                                        onClick = { selectedMetric = HealthCadenceMetric.VOLUME_KG },
                                    )
                                }
                            }

                            // Full-pill tactile action row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Button(
                                    onClick = { openSmartLog(featured, matchingDetail) },
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = cobaltAction,
                                        contentColor = Color.White,
                                    ),
                                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Log", maxLines = 1)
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
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Rounded.Sync,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (hasPermissions) "Sync" else "Connect",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                        )
                                    }
                                }
                                Surface(
                                    onClick = onCreateCompetition,
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Rounded.Add,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Challenge",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Signature organic sine-wave seam
                    item {
                        OrganicWaveDivider(
                            topColor = canopyBg,
                            bottomColor = MaterialTheme.colorScheme.background,
                            label = if (featured != null) "Active challenge" else "Challenges",
                        )
                    }

                    // 2. Featured Active Competition Card (Editorial Headline + Punch-Card Grid + Rule-Aware Pills)
                    item {
                        Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                            if (featured != null) {
                                FeaturedCompetitionAnchor(
                                    allActive = activeCompetitions,
                                    competition = featured,
                                    detail = matchingDetail,
                                    currentUserId = user?.id,
                                    onSelectCompetition = { viewModel.selectCompetition(it) },
                                    onOpen = { onOpenCompetition(featured.id) },
                                    onLogMetric = { openSmartLog(featured, matchingDetail) },
                                    accentChartColor = cobaltChart,
                                )
                            } else {
                                EmptyStateCard(
                                    title = "No active competitions",
                                    subtitle = "Pick a colorful sport preset or build a custom ladder challenge with friends.",
                                    actionLabel = "Create challenge",
                                    onAction = onCreateCompetition,
                                )
                            }
                        }
                    }

                    // 3. Hevy-Inspired Tall Rounded Weekly Activity Bar Chart
                    item {
                        Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)) {
                            WeeklyCadenceCard(
                                summary = dailyHealth,
                                selectedMetric = selectedMetric,
                                onSelectMetric = { selectedMetric = it },
                                barAccentColor = cobaltChart,
                            )
                        }
                    }

                    // 4. Guild Standing Card
                    primaryGuild?.let { guild ->
                        item {
                            Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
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

                    // 5. Other Active Competitions
                    if (secondary.isNotEmpty()) {
                        item {
                            Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)) {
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
                                                    text = "${formatMetricValue(comp.myCurrentValue, comp.metricType, comp.unitLabel)} · ${formatTimeRemaining(comp.endTime)}",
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
                                                        comp.myRank != null -> "#${comp.myRank} · -${formatMetricValue(gap, comp.metricType, comp.unitLabel)}"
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

                    // 6. Recent Logs Ledger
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
                                                    text = formatMetricValue(act.value, act.metricType),
                                                    style = GuildGainNumericStyles.MetricSmall.copy(fontWeight = FontWeight.SemiBold),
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
                    }

                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }

    if (showStrengthSheet) {
        val activeStrengthId = activeCompetitions
            .find { it.id == selectedCompId && it.metricType == "VOLUME_KG" }?.id
        ManualStrengthLogSheet(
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
private fun WeeklyCadenceCard(
    summary: DailyHealthSummary,
    selectedMetric: HealthCadenceMetric,
    onSelectMetric: (HealthCadenceMetric) -> Unit,
    barAccentColor: Color,
) {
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
                        text = "This week",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${summary.activeDaysLast7} of 7 active days",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val total7d = summary.daysLast7.sumOf { it.valueFor(selectedMetric) }
                Text(
                    text = formatMetricValue(total7d, selectedMetric.metricType),
                    style = GuildGainNumericStyles.MetricSmall.copy(fontWeight = FontWeight.Bold),
                    color = barAccentColor,
                )
            }

            // Full-pill metric toggle row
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
                            text = metric.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            // Tall rounded Hevy-inspired bars
            if (summary.daysLast7.isNotEmpty()) {
                val maxVal = summary.daysLast7.maxOfOrNull { it.valueFor(selectedMetric) }?.coerceAtLeast(1.0) ?: 1.0
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    summary.daysLast7.forEach { day ->
                        val value = day.valueFor(selectedMetric)
                        val fraction = if (value > 0.0) (value / maxVal).toFloat().coerceIn(0.14f, 1f) else 0.08f
                        val barColor = when {
                            day.isToday && value > 0.0 -> barAccentColor
                            value > 0.0 -> barAccentColor.copy(alpha = 0.55f)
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
                                color = if (day.isToday) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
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
    onLogMetric: () -> Unit,
    accentChartColor: Color,
) {
    val unitLabel = detail?.unitLabel ?: detail?.rulesConfig?.unitLabel ?: competition.unitLabel
    val denominator = competition.targetValue ?: competition.leaderValue.coerceAtLeast(1.0)
    val progress = (competition.myCurrentValue / denominator).toFloat().coerceIn(0f, 1f)
    val isFirst = competition.myRank == 1
    val standing = remember(competition, detail, currentUserId) {
        computeCompetitionStandingInsight(competition, detail, currentUserId)
    }

    val isDailyRule = competition.winCondition == "DAILY_QUOTA_STREAK" || competition.winCondition == "LAST_STANDING"
    val todayKey = remember { LocalDate.now().toString() }
    val punchCells = remember(detail, currentUserId, todayKey) {
        if (!isDailyRule) return@remember emptyList<PunchCardCell>()
        val series = detail?.analytics?.dailySeries.orEmpty()
        if (series.isEmpty()) {
            // Generate a clean 14-day preview row centered on day 1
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
                        dayNum < cpNum -> PunchDotState.EMPTY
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
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Text(
                            text = c.name,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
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
                        )
                    }
                    Text(
                        text = competition.name,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = standing.headline,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    XpPill(competition.calculatedXpPool)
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
                        strokeWidth = 10.dp,
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = formatMetricValue(competition.myCurrentValue, competition.metricType, unitLabel),
                            style = GuildGainNumericStyles.MetricLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = buildString {
                                competition.targetValue?.let {
                                    append("of ${formatMetricValue(it, competition.metricType, unitLabel)} · ")
                                }
                                append("${competition.participantCount} players")
                            },
                            style = GuildGainNumericStyles.MetricSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onLogMetric,
                                shape = RoundedCornerShape(999.dp),
                                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                            ) {
                                Text("Log")
                            }
                            OutlinedButton(
                                onClick = onOpen,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Text("Standings")
                            }
                        }
                    }
                }

                // Tactile punch-card dot grid for daily/progressive challenges
                if (isDailyRule && punchCells.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        PunchCardDotGrid(
                            cells = punchCells,
                            columns = 7,
                            title = detail?.currentPeriod?.label ?: "Daily rhythm",
                            summaryLabel = standing.secondaryMetricValue,
                            accentColor = accentChartColor,
                            dotSize = 11.dp,
                            spacing = 7.dp,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }

                // Clean tonal stat pills (Standing / Rule-aware secondary / Payout)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        }
                    }
                    TonalStatTile(
                        label = "Payout",
                        value = standing.payoutLabel,
                        highlightColor = if (standing.inPayoutZone && standing.projectedXp > 0) AmberGold else null,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // Live Proportional Finish-Line Race Track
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

@Composable
private fun TonalStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    highlightColor: Color? = null,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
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
