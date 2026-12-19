package com.guildgain.app.ui.competitions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.guildgain.app.core.theme.AmberGold
import com.guildgain.app.core.theme.GuildGainNumericStyles
import com.guildgain.app.ui.components.CompetitionDetailSkeleton
import com.guildgain.app.ui.components.GuildAvatar
import com.guildgain.app.ui.components.HairlineSectionCard
import com.guildgain.app.ui.components.HorizontalComparisonBar
import com.guildgain.app.ui.components.ManualStrengthLogSheet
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
) {
    val detail by viewModel.detail.collectAsState()
    val message by viewModel.message.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showStrengthSheet by remember { mutableStateOf(false) }

    LaunchedEffect(competitionId) {
        viewModel.loadDetail(competitionId)
    }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(detail?.name ?: "Competition", style = MaterialTheme.typography.titleMedium) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        },
    ) { innerPadding ->
        val comp = detail
        if (comp == null || comp.id != competitionId) {
            CompetitionDetailSkeleton(modifier = Modifier.padding(innerPadding))
            return@Scaffold
        }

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
                HairlineSectionCard {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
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
                                        onClick = { viewModel.joinCompetition(comp.id) },
                                        shape = RoundedCornerShape(10.dp),
                                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                    ) {
                                        Text("Join competition")
                                    }
                                }
                            }
                            if (comp.joined && comp.metricType == "VOLUME_KG" && comp.status == "ACTIVE") {
                                Button(
                                    onClick = { showStrengthSheet = true },
                                    shape = RoundedCornerShape(10.dp),
                                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                ) {
                                    Text("Log lift")
                                }
                            }
                        }
                    }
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
                            text = comp.targetValue?.let { "Goal ${formatMetricValue(it, comp.metricType)}" } ?: "Open",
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
                        comp.participants.forEach { p ->
                            val isFirst = p.rank == 1
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = "${p.rank}",
                                    style = GuildGainNumericStyles.MetricMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isFirst) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(22.dp),
                                )
                                GuildAvatar(name = p.displayName, avatarUrl = p.avatarUrl, size = 36.dp)
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(p.displayName, style = MaterialTheme.typography.titleSmall)
                                        if (p.xpAwarded > 0) {
                                            XpPill(p.xpAwarded)
                                        }
                                    }
                                    HorizontalComparisonBar(
                                        label = "Lvl ${p.level} · @${p.username}",
                                        valueText = formatMetricValue(p.currentValue, comp.metricType),
                                        fraction = (p.currentValue / leaderMax).toFloat(),
                                        color = if (isFirst) AmberGold else MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showStrengthSheet) {
        ManualStrengthLogSheet(
            onDismiss = { showStrengthSheet = false },
            onSubmit = { exercise, sets, reps, weightKg ->
                viewModel.logVolumeForCompetition(competitionId, exercise, sets, reps, weightKg)
            },
        )
    }
}
