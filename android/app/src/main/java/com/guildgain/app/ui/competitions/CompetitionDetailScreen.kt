package com.guildgain.app.ui.competitions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.unit.dp
import com.guildgain.app.core.theme.AmberXp
import com.guildgain.app.core.theme.EmeraldPrimary
import com.guildgain.app.ui.components.GuildAvatar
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
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(detail?.name ?: "Competition") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { innerPadding ->
        val comp = detail ?: return@Scaffold
        val leaderMax = comp.participants.maxOfOrNull { it.currentValue }?.coerceAtLeast(1.0)
            ?: comp.targetValue?.coerceAtLeast(1.0)
            ?: 1.0

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SportCategoryChip(comp.sportCategory)
                            XpPill(comp.calculatedXpPool)
                        }
                        comp.description?.let {
                            Text(it, style = MaterialTheme.typography.bodyMedium)
                        }
                        Text(
                            text = "${formatWinCondition(comp.winCondition)} • Status: ${comp.status}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = if (comp.payoutBreakdown.rule == "TOP_HEAVY_75_25") {
                                "Payout: 1st ${comp.payoutBreakdown.firstPlaceXp} XP (75%) • 2nd ${comp.payoutBreakdown.secondPlaceXp} XP (25%) • 3rd+ 0 XP"
                            } else {
                                "Payout: Winner-takes-all ${comp.payoutBreakdown.firstPlaceXp} XP (100%)"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = AmberXp,
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (comp.status != "COMPLETED" && comp.status != "CANCELLED") {
                                if (comp.joined) {
                                    OutlinedButton(onClick = { viewModel.leaveCompetition(comp.id) }) {
                                        Text("Leave")
                                    }
                                } else {
                                    Button(onClick = { viewModel.joinCompetition(comp.id) }) {
                                        Text("Join Competition")
                                    }
                                }
                            }
                            if (comp.joined && comp.metricType == "VOLUME_KG" && comp.status == "ACTIVE") {
                                FilledTonalButton(onClick = { showStrengthSheet = true }) {
                                    Icon(Icons.Rounded.FitnessCenter, contentDescription = null)
                                    Text(" Log Lift")
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text("Leaderboard", style = MaterialTheme.typography.titleLarge)
            }

            items(comp.participants, key = { it.userId }) { p ->
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "#${p.rank}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (p.rank == 1) AmberXp else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        GuildAvatar(name = p.displayName, avatarUrl = p.avatarUrl, size = 40.dp)
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(p.displayName, style = MaterialTheme.typography.titleSmall)
                                if (p.xpAwarded > 0) {
                                    XpPill(p.xpAwarded)
                                }
                            }
                            HorizontalComparisonBar(
                                label = "Lvl ${p.level}",
                                valueText = formatMetricValue(p.currentValue, comp.metricType),
                                fraction = (p.currentValue / leaderMax).toFloat(),
                                color = if (p.rank == 1) AmberXp else EmeraldPrimary,
                            )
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
