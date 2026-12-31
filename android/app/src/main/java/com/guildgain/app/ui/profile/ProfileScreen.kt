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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guildgain.app.ui.components.AppTopBar
import com.guildgain.app.core.prefs.WeekStartDay
import com.guildgain.app.core.theme.AmberGold
import com.guildgain.app.core.theme.GuildGainNumericStyles
import com.guildgain.app.ui.components.GuildAvatar
import com.guildgain.app.ui.components.ProgressRing
import com.guildgain.app.ui.components.PunchCardDotGrid
import com.guildgain.app.ui.components.PunchDotState
import com.guildgain.app.ui.components.TransientSnackbarEffect
import com.guildgain.app.ui.components.XpPill
import com.guildgain.app.ui.home.buildConsistencyCalendar
import com.guildgain.app.ui.home.weekdayHeaders
import androidx.compose.runtime.LaunchedEffect
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    onOpenSettings: () -> Unit,
    onOpenPost: (String) -> Unit,
    onOpenRecap: (guildId: String, date: String?) -> Unit,
) {
    val me by viewModel.me.collectAsState()
    val appSettings by viewModel.appSettings.collectAsState()
    val history by viewModel.xpHistory.collectAsState()
    val cachedActivities by viewModel.cachedActivities.collectAsState()
    val message by viewModel.message.collectAsState()
    val notifications by viewModel.notifications.collectAsState()
    val unreadCount by viewModel.unreadCount.collectAsState()
    var showNotifications by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { viewModel.refreshNotifications() }

    val chartAccent = MaterialTheme.colorScheme.primary
    val weekStartsOn = appSettings.weekStartsOn

    val activeDatesSet = remember(cachedActivities) {
        val zone = ZoneId.systemDefault()
        cachedActivities.mapNotNull { act ->
            runCatching { Instant.parse(act.recordedAt).atZone(zone).toLocalDate() }.getOrNull()
        }.toSet()
    }
    val consistencyCells = remember(activeDatesSet, weekStartsOn) {
        buildConsistencyCalendar(
            activeDates = activeDatesSet,
            today = LocalDate.now(),
            weekStartsOn = weekStartsOn,
            weeks = 8,
        )
    }
    val headers = remember(weekStartsOn) { weekdayHeaders(weekStartsOn) }
    val activeDaysCount = remember(consistencyCells) {
        consistencyCells.count { it.state == PunchDotState.CLEARED || it.state == PunchDotState.TODAY_ACTIVE }
    }

    var cropSourceUri by remember { mutableStateOf<android.net.Uri?>(null) }
    cropSourceUri?.let { source ->
        com.guildgain.app.ui.components.ImageCropDialog(
            uri = source,
            onCancel = { cropSourceUri = null },
            onCropped = { cropped ->
                cropSourceUri = null
                viewModel.uploadAvatar(cropped)
            },
        )
    }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        uri?.let { cropSourceUri = it }
    }

    TransientSnackbarEffect(
        message = message,
        snackbarHostState = snackbarHostState,
        onConsumed = viewModel::clearMessage,
    )

    if (showNotifications) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showNotifications = false },
            title = { Text("Notifications") },
            text = {
                if (notifications.isEmpty()) {
                    Text("Nothing yet.")
                } else {
                    androidx.compose.foundation.lazy.LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.heightIn(max = 360.dp),
                    ) {
                        items(notifications.size) { index ->
                            val n = notifications[index]
                            val postId = n.postId
                            val recapGuildId = n.recapGuildId
                            val open: (() -> Unit)? = when {
                                postId != null -> ({ onOpenPost(postId) })
                                recapGuildId != null -> ({ onOpenRecap(recapGuildId, n.recapDate) })
                                else -> null
                            }
                            Column(
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = if (open == null) {
                                    Modifier.fillMaxWidth()
                                } else {
                                    Modifier.fillMaxWidth().clickable {
                                        showNotifications = false
                                        open()
                                    }
                                },
                            ) {
                                Text(n.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                Text(n.body, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { showNotifications = false }) { Text("Close") }
            },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            AppTopBar(title = "Profile") {
                IconButton(
                    onClick = {
                        showNotifications = true
                        viewModel.markNotificationsRead()
                    },
                ) {
                    Icon(
                        imageVector = if (unreadCount > 0) Icons.Rounded.NotificationsActive else Icons.Rounded.Notifications,
                        contentDescription = "Notifications",
                        tint = if (unreadCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp),
                    )
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Settings",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Hevy-inspired borderless athlete hero
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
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
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

            // 8-Week Consistency Dot-Matrix Card aligned to user's weekStartsOn
            item {
                Surface(
                    shape = RoundedCornerShape(10.dp),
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
                            columns = 7,
                            columnHeaders = headers,
                            title = "8-week consistency",
                            summaryLabel = "$activeDaysCount logged days",
                            accentColor = chartAccent,
                            dotSize = 11.dp,
                            spacing = 8.dp,
                        )
                        Text(
                            text = "Aligned to ${if (weekStartsOn == WeekStartDay.SUNDAY) "Sunday" else "Monday"} start. Change calendar, units, and sync options in Settings.",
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
                                    shape = RoundedCornerShape(10.dp),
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
                        shape = RoundedCornerShape(10.dp),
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
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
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
