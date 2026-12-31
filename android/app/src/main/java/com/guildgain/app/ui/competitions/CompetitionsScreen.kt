package com.guildgain.app.ui.competitions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.guildgain.app.core.network.dto.CompetitionSummaryDto
import com.guildgain.app.core.network.dto.CompetitionTemplateDto
import com.guildgain.app.core.prefs.UnitSystem
import com.guildgain.app.ui.components.EmptyStateCard
import com.guildgain.app.ui.components.HeaderButton
import com.guildgain.app.ui.components.PageHeader
import com.guildgain.app.ui.components.UnderlineTabs
import com.guildgain.app.ui.components.formatMetricValue
import com.guildgain.app.ui.components.formatWinCondition
import java.time.Instant
import java.time.ZoneId

@Composable
fun CompetitionsScreen(
    viewModel: CompetitionsViewModel,
    unitSystem: UnitSystem,
    onOpenCompetition: (String) -> Unit,
    onCreateCompetition: () -> Unit,
) {
    val competitions by viewModel.competitions.collectAsState()
    val templates by viewModel.templates.collectAsState()
    val message by viewModel.message.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Active", "Upcoming", "Done", "Templates")

    LaunchedEffect(Unit) {
        viewModel.refreshAll()
    }

    com.guildgain.app.ui.components.TransientSnackbarEffect(
        message = message,
        snackbarHostState = snackbarHostState,
        onConsumed = viewModel::clearMessage,
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            PageHeader("Compete") {
                HeaderButton(Icons.Rounded.Add, "Create competition") {
                    viewModel.selectTemplateForCreate(null)
                    onCreateCompetition()
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            UnderlineTabs(tabs, selectedTab, { selectedTab = it })

            if (selectedTab < 3) {
                val targetStatus = when (selectedTab) {
                    0 -> "ACTIVE"
                    1 -> "UPCOMING"
                    else -> "COMPLETED"
                }
                val filtered = competitions.filter { it.status == targetStatus }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                ) {
                    if (filtered.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No ${targetStatus.lowercase()} competitions",
                                subtitle = "Browse the Templates tab to launch a colorful sport preset in one tap.",
                                actionLabel = "Browse Templates",
                                onAction = { selectedTab = 3 },
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { comp ->
                            CompetitionListRow(comp, unitSystem) { onOpenCompetition(comp.id) }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                ) {
                    items(templates, key = { it.id }) { template ->
                        TemplateRow(template, unitSystem) {
                            viewModel.selectTemplateForCreate(template)
                            onCreateCompetition()
                        }
                    }
                }
            }
        }
    }
}

private fun sportIcon(metricType: String): ImageVector = when (metricType) {
    "STEPS" -> Icons.AutoMirrored.Rounded.DirectionsWalk
    "DISTANCE_KM" -> Icons.AutoMirrored.Rounded.DirectionsRun
    "ACTIVE_MINUTES" -> Icons.Rounded.Timer
    else -> Icons.Rounded.FitnessCenter
}

/** Icon tile, name and one line under it; whatever else the row needs goes in [below] and [trailing]. */
@Composable
private fun ListRow(
    metricType: String,
    title: String,
    meta: String,
    onClick: () -> Unit,
    below: @Composable () -> Unit = {},
    trailing: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.size(44.dp).background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.small),
                contentAlignment = Alignment.Center,
            ) {
                Icon(sportIcon(metricType), contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                below()
            }
            Column(horizontalAlignment = Alignment.End, content = trailing)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun CompetitionListRow(comp: CompetitionSummaryDto, units: UnitSystem, onClick: () -> Unit) {
    val row = remember(comp, units) { competitionRow(comp, units, Instant.now(), ZoneId.systemDefault()) }
    ListRow(
        metricType = comp.metricType,
        title = comp.name,
        meta = row.meta,
        onClick = onClick,
        below = {
            row.progress?.let { progress ->
                LinearProgressIndicator(
                    progress = { progress },
                    color = MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    drawStopIndicator = {},
                    gapSize = 0.dp,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp).height(4.dp),
                )
                Text(
                    row.progressLabel.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    ) {
        Text(
            row.trailing ?: if (comp.joined) "Joined" else "View",
            style = MaterialTheme.typography.titleMedium,
            color = if (row.trailing == "1st") {
                MaterialTheme.colorScheme.tertiary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        if (comp.status == "COMPLETED") {
            Text(
                if (comp.myXpAwarded > 0) "+${comp.myXpAwarded} XP" else "no XP",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TemplateRow(template: CompetitionTemplateDto, units: UnitSystem, onClick: () -> Unit) {
    val hours = template.defaultDurationHours
    val duration = when {
        hours % 24 != 0 -> "$hours hours"
        hours == 24 -> "1 day"
        else -> "${hours / 24} days"
    }
    val goal = template.defaultTargetValue?.let {
        formatMetricValue(it, template.metricType, template.unitLabel, units)
    }
    ListRow(
        metricType = template.metricType,
        title = template.name,
        meta = listOfNotNull(goal, duration).joinToString(" · "),
        onClick = onClick,
    ) {
        Text(
            formatWinCondition(template.winCondition),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
