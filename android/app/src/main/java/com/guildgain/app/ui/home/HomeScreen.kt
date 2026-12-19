package com.guildgain.app.ui.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import com.guildgain.app.core.database.CachedCompetitionEntity
import com.guildgain.app.core.health.HealthConnectAvailability
import com.guildgain.app.core.theme.AmberXp
import com.guildgain.app.core.theme.CoralBurn
import com.guildgain.app.ui.components.EmptyStateCard
import com.guildgain.app.ui.components.ManualStrengthLogSheet
import com.guildgain.app.ui.components.ProgressRing
import com.guildgain.app.ui.components.SparklineChart
import com.guildgain.app.ui.components.SportCategoryChip
import com.guildgain.app.ui.components.XpPill
import com.guildgain.app.ui.components.formatMetricValue
import com.guildgain.app.ui.components.sportAccent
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
    val sparkline by viewModel.sparklinePoints.collectAsState()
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
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onCreateCompetition,
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("New challenge") },
                shape = RoundedCornerShape(50),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { viewModel.refresh(syncHealth = true) },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Today Header
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "TODAY · $todayLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Good to see you, ${user?.displayName?.substringBefore(' ') ?: "Athlete"}",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                // Unified Focus Hero Card
                item {
                    val xpProgress = user?.let {
                        if (it.xpForNextLevel > 0) it.xpIntoCurrentLevel.toFloat() / it.xpForNextLevel else 0f
                    } ?: 0f
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(20.dp),
                            ) {
                                ProgressRing(
                                    progress = xpProgress,
                                    valueText = "L${user?.level ?: 1}",
                                    labelText = "${(xpProgress * 100).toInt()}%",
                                    accentColor = MaterialTheme.colorScheme.primary,
                                    size = 96.dp,
                                    strokeWidth = 9.dp,
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "TOTAL EXPERIENCE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = "${user?.totalXp ?: 0}",
                                        style = MaterialTheme.typography.displaySmall,
                                    )
                                    Text(
                                        text = "${user?.xpIntoCurrentLevel ?: 0} / ${user?.xpForNextLevel ?: 100} XP to next level",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                TonalMetricTile(
                                    label = "STREAK",
                                    value = "${user?.currentStreak ?: 0}d",
                                    accent = CoralBurn,
                                    modifier = Modifier.weight(1f),
                                )
                                TonalMetricTile(
                                    label = "WINS",
                                    value = "${user?.competitionsWon ?: 0}",
                                    accent = AmberXp,
                                    modifier = Modifier.weight(1f),
                                )
                                TonalMetricTile(
                                    label = "GUILDS",
                                    value = "${user?.guildsCount ?: 0}",
                                    accent = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                // Health Connect Status Row
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(horizontal = 18.dp, vertical = 14.dp),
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
                                        "Enable Health Connect for automatic sync"
                                    !hasPermissions ->
                                        "Grant permissions to sync steps, runs & calories"
                                    else -> lastSyncLabel
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (viewModel.healthConnectAvailability == HealthConnectAvailability.AVAILABLE && !hasPermissions) {
                            FilledTonalButton(
                                onClick = { permissionLauncher.launch(viewModel.requiredHealthPermissions) },
                                shape = RoundedCornerShape(50),
                            ) {
                                Text("Connect")
                            }
                        } else {
                            IconButton(onClick = { viewModel.refresh(syncHealth = true) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Sync,
                                    contentDescription = "Sync now",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }

                // 7-Day Activity Bar Chart
                item {
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text(
                                        text = "ACTIVITY",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = "Last 7 days",
                                        style = MaterialTheme.typography.titleLarge,
                                    )
                                }
                                FilledTonalButton(
                                    onClick = { showStrengthSheet = true },
                                    shape = RoundedCornerShape(50),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FitnessCenter,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("Log lift")
                                }
                            }
                            SparklineChart(
                                points = sparkline,
                                height = 104.dp,
                                lineColor = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                // Active Competitions header
                item {
                    Text(
                        text = "Active competitions (${activeCompetitions.size})",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }

                if (activeCompetitions.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = "Start your first challenge",
                            subtitle = "Launch a sports preset or invite your guild to start earning XP.",
                            actionLabel = "Create challenge",
                            onAction = onCreateCompetition,
                        )
                    }
                } else {
                    items(activeCompetitions, key = { it.id }) { comp ->
                        ActiveCompetitionCard(
                            competition = comp,
                            onClick = { onOpenCompetition(comp.id) },
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(76.dp)) }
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
private fun TonalMetricTile(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = accent,
        )
    }
}

@Composable
private fun ActiveCompetitionCard(
    competition: CachedCompetitionEntity,
    onClick: () -> Unit,
) {
    val denominator = competition.targetValue
        ?: competition.leaderValue.coerceAtLeast(1.0)
    val progress = (competition.myCurrentValue / denominator).toFloat().coerceIn(0f, 1f)
    val accent = sportAccent(competition.sportCategory)

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ProgressRing(
                progress = progress,
                valueText = "${(progress * 100).toInt()}%",
                labelText = if (competition.myRank != null) "#${competition.myRank}" else "Open",
                accentColor = if (competition.myRank == 1) AmberXp else accent,
                size = 76.dp,
                strokeWidth = 8.dp,
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = competition.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SportCategoryChip(competition.sportCategory)
                    XpPill(competition.calculatedXpPool)
                }
                Text(
                    text = "${formatMetricValue(competition.myCurrentValue, competition.metricType)}" +
                        (competition.targetValue?.let { " / ${formatMetricValue(it, competition.metricType)}" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
