package com.guildgain.app.ui.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.PermissionController
import com.guildgain.app.core.auth.AuthSessionState
import com.guildgain.app.core.theme.AmberGold
import com.guildgain.app.core.theme.CobaltChartDark
import com.guildgain.app.core.theme.CobaltChartLight
import com.guildgain.app.core.theme.EmeraldPrimary
import com.guildgain.app.core.theme.GuildGainNumericStyles
import com.guildgain.app.ui.components.GuildAvatar
import com.guildgain.app.ui.components.ProgressRing
import com.guildgain.app.ui.components.PunchCardCell
import com.guildgain.app.ui.components.PunchCardDotGrid
import com.guildgain.app.ui.components.PunchDotState
import com.guildgain.app.ui.components.XpPill
import com.guildgain.app.ui.components.isAppDarkTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    isDarkMode: Boolean,
    onToggleDarkMode: (Boolean) -> Unit,
    onSignOut: () -> Unit,
) {
    val me by viewModel.me.collectAsState()
    val history by viewModel.xpHistory.collectAsState()
    val cachedActivities by viewModel.cachedActivities.collectAsState()
    val hasPermissions by viewModel.hasHealthPermissions.collectAsState()
    val session by viewModel.sessionState.collectAsState()
    val message by viewModel.message.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    val chartAccent = if (isAppDarkTheme()) CobaltChartDark else CobaltChartLight

    val activeDatesSet = remember(cachedActivities) {
        val zone = ZoneId.systemDefault()
        cachedActivities.mapNotNull { act ->
            runCatching { Instant.parse(act.recordedAt).atZone(zone).toLocalDate() }.getOrNull()
        }.toSet()
    }
    val consistencyCells = remember(activeDatesSet) {
        val today = LocalDate.now()
        List(56) { idx ->
            val date = today.minusDays((55 - idx).toLong())
            val isActive = date in activeDatesSet
            val isToday = idx == 55
            PunchCardCell(
                key = date.toString(),
                state = when {
                    isToday && isActive -> PunchDotState.TODAY_ACTIVE
                    isToday -> PunchDotState.TODAY_PENDING
                    isActive -> PunchDotState.CLEARED
                    else -> PunchDotState.EMPTY
                },
            )
        }
    }
    val activeDaysCount = remember(consistencyCells) {
        consistencyCells.count { it.state == PunchDotState.CLEARED || it.state == PunchDotState.TODAY_ACTIVE }
    }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        uri?.let { viewModel.uploadAvatar(it) }
    }

    val healthPermissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract(),
    ) {
        viewModel.refresh()
    }

    com.guildgain.app.ui.components.TransientSnackbarEffect(
        message = message,
        snackbarHostState = snackbarHostState,
        onConsumed = viewModel::clearMessage,
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets.statusBars,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Text(
                    "Profile",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                )
            }

            // Hevy-inspired borderless athlete hero
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            GuildAvatar(
                                name = me?.user?.displayName ?: "Athlete",
                                avatarUrl = me?.user?.avatarUrl,
                                size = 72.dp,
                                modifier = Modifier.clickable {
                                    avatarPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(
                                    text = me?.user?.displayName ?: "Loading…",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                )
                                Text(
                                    text = "@${me?.user?.username ?: ""}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            ProgressRing(
                                progress = (me?.levelProgress?.progress ?: 0.0).toFloat(),
                                valueText = "L${me?.levelProgress?.level ?: 1}",
                                labelText = "${me?.levelProgress?.xpIntoCurrentLevel ?: 0}/${me?.levelProgress?.xpForNextLevel ?: 100}",
                                accentColor = AmberGold,
                                size = 74.dp,
                                strokeWidth = 8.dp,
                            )
                        }

                        // Bold 3-column Hevy stat strip
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            AthleteStatCol(
                                label = "Level",
                                value = "${me?.levelProgress?.level ?: 1}",
                                modifier = Modifier.weight(1f),
                            )
                            AthleteStatCol(
                                label = "Total XP",
                                value = String.format(Locale.US, "%,d", me?.user?.totalXp ?: 0),
                                valueColor = AmberGold,
                                modifier = Modifier.weight(1f),
                            )
                            AthleteStatCol(
                                label = "Streak",
                                value = "${me?.user?.currentStreak ?: 0}d",
                                valueColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // 8-Week Consistency Dot-Matrix Card (Hevy Year-in-Review inspired)
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        PunchCardDotGrid(
                            cells = consistencyCells,
                            columns = 14,
                            title = "8-week consistency",
                            summaryLabel = "$activeDaysCount / 56 days",
                            accentColor = chartAccent,
                            dotSize = 11.dp,
                            spacing = 7.dp,
                        )
                        Text(
                            text = "Every dot marks a day with synced Health Connect or manual workout logs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Milestones Section
            item {
                Text(
                    "Milestones",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                )
            }
            item {
                val badges = me?.badges.orEmpty()
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    badges.chunked(2).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            row.forEach { b ->
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = if (b.unlocked) {
                                        MaterialTheme.colorScheme.tertiaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainer
                                    },
                                    tonalElevation = 0.dp,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = b.title,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = if (b.unlocked) {
                                                MaterialTheme.colorScheme.onTertiaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        )
                                        Text(
                                            text = b.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            if (row.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // Settings Card (Theme, Health Connect, Authentik)
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Dark mode", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                            Switch(checked = isDarkMode, onCheckedChange = onToggleDarkMode)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Health Connect sync", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                                Text(
                                    text = if (hasPermissions) "Connected · hourly WorkManager sync" else "Permissions needed",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (hasPermissions) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (hasPermissions) {
                                FilledTonalButton(
                                    onClick = { viewModel.syncHealthNow() },
                                    shape = RoundedCornerShape(999.dp),
                                ) { Text("Sync") }
                            } else {
                                Button(
                                    onClick = { healthPermissionLauncher.launch(viewModel.requiredHealthPermissions) },
                                    shape = RoundedCornerShape(999.dp),
                                ) {
                                    Text("Allow")
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Authentik account", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                            val authenticated = session as? AuthSessionState.Authenticated
                            Text(
                                text = if (authenticated != null) {
                                    "Connected · ${authenticated.issuerUrl}"
                                } else {
                                    "Signed out"
                                },
                                style = GuildGainNumericStyles.MetricSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        OutlinedButton(
                            onClick = onSignOut,
                            shape = RoundedCornerShape(999.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Sign out")
                        }
                    }
                }
            }

            // XP History
            item {
                Text(
                    "XP ledger",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                )
            }
            if (history.isEmpty()) {
                item {
                    Text(
                        text = "Finish a competition in 1st or 2nd place to record XP awards.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(history, key = { it.id }) { entry ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        tonalElevation = 0.dp,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.reason, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                                entry.competitionName?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            XpPill(entry.amount)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AthleteStatCol(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.padding(horizontal = 3.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = GuildGainNumericStyles.MetricMedium.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = valueColor,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
