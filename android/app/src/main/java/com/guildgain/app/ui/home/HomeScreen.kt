package com.guildgain.app.ui.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import com.guildgain.app.core.database.CachedCompetitionEntity
import com.guildgain.app.core.health.HealthConnectAvailability
import com.guildgain.app.core.theme.AmberGold
import com.guildgain.app.core.theme.GuildGainNumericStyles
import com.guildgain.app.ui.components.EmptyStateCard
import com.guildgain.app.ui.components.HairlineSectionCard
import com.guildgain.app.ui.components.HomeSkeleton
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
) {
    val user by viewModel.user.collectAsState()
    val activeCompetitions by viewModel.activeCompetitions.collectAsState()
    val recentActivities by viewModel.recentActivities.collectAsState()
    val isInitialLoading by viewModel.isInitialLoading.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val syncMessage by viewModel.syncMessage.collectAsState()
    val hasPermissions by viewModel.hasHealthPermissions.collectAsState()
    val lastSyncLabel by viewModel.lastSyncLabel.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    var showStrengthSheet by remember { mutableStateOf(false) }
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
                val featured = activeCompetitions.firstOrNull()
                val secondary = if (activeCompetitions.size > 1) activeCompetitions.drop(1) else emptyList()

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

                    // Compact Health Connect Sync Strip
                    item {
                        HairlineSectionCard {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Health Connect",
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        text = when {
                                            viewModel.healthConnectAvailability != HealthConnectAvailability.AVAILABLE ->
                                                "Unavailable on this device"
                                            !hasPermissions ->
                                                "Permissions required"
                                            else -> lastSyncLabel
                                        },
                                        style = GuildGainNumericStyles.MetricSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (viewModel.healthConnectAvailability == HealthConnectAvailability.AVAILABLE && !hasPermissions) {
                                    OutlinedButton(
                                        onClick = { permissionLauncher.launch(viewModel.requiredHealthPermissions) },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    ) {
                                        Text("Connect")
                                    }
                                } else {
                                    IconButton(onClick = { viewModel.refresh(syncHealth = true) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Sync,
                                            contentDescription = "Sync now",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // ONE Clear Visual Anchor: Featured Active Competition
                    item {
                        if (featured != null) {
                            FeaturedCompetitionAnchor(
                                competition = featured,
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

                    // Secondary Active Competitions Ledger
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
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            Text(
                                                text = comp.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = formatMetricValue(comp.myCurrentValue, comp.metricType),
                                                style = GuildGainNumericStyles.MetricSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                text = comp.myRank?.let { "#$it" } ?: "Open",
                                                style = GuildGainNumericStyles.MetricSmall,
                                                color = if (comp.myRank == 1) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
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

                    // Recent Activity Ledger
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
private fun FeaturedCompetitionAnchor(
    competition: CachedCompetitionEntity,
    onOpen: () -> Unit,
    onLogLift: () -> Unit,
) {
    val denominator = competition.targetValue
        ?: competition.leaderValue.coerceAtLeast(1.0)
    val progress = (competition.myCurrentValue / denominator).toFloat().coerceIn(0f, 1f)
    val isFirst = competition.myRank == 1

    HairlineSectionCard(modifier = Modifier.clickable(onClick = onOpen)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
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
                XpPill(competition.calculatedXpPool)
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
                    verticalArrangement = Arrangement.spacedBy(8.dp),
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
