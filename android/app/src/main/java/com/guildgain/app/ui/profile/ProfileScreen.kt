package com.guildgain.app.ui.profile

import com.guildgain.app.ui.components.LocalBottomBarInset
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import com.guildgain.app.ui.components.AppCard
import com.guildgain.app.ui.components.HeaderButton
import com.guildgain.app.ui.components.ManualStrengthLogSheet
import com.guildgain.app.ui.components.PageHeader
import com.guildgain.app.ui.components.formatMetricValue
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.guildgain.app.ui.components.GuildAvatar
import com.guildgain.app.ui.components.PunchCardDotGrid
import com.guildgain.app.ui.components.PunchDotState
import com.guildgain.app.ui.components.TransientSnackbarEffect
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
    onOpenCompetition: (String) -> Unit,
    onOpenApprovals: (String) -> Unit,
    onOpenRecap: (guildId: String, date: String?) -> Unit,
) {
    val me by viewModel.me.collectAsState()
    val appSettings by viewModel.appSettings.collectAsState()
    val history by viewModel.xpHistory.collectAsState()
    val cachedActivities by viewModel.cachedActivities.collectAsState()
    val message by viewModel.message.collectAsState()
    val logged by viewModel.logged.collectAsState()
    val notifications by viewModel.notifications.collectAsState()
    val unreadCount by viewModel.unreadCount.collectAsState()
    var showNotifications by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.refresh()
        viewModel.refreshNotifications()
    }

    val weekStartsOn = appSettings.weekStartsOn

    val recentLogs = remember(cachedActivities) { recentLogs(cachedActivities) { it.metricType } }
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
    com.guildgain.app.ui.components.UndoLogSnackbarEffect(
        entry = logged,
        snackbarHostState = snackbarHostState,
        onUndo = viewModel::undoLog,
        onConsumed = viewModel::clearLogged,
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
                            val competitionId = n.competitionId
                            val approvalsGuildId = n.approvalsGuildId
                            val open: (() -> Unit)? = when {
                                postId != null -> ({ onOpenPost(postId) })
                                approvalsGuildId != null -> ({ onOpenApprovals(approvalsGuildId) })
                                competitionId != null -> ({ onOpenCompetition(competitionId) })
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
                                Text(n.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold))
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

    var showStrengthSheet by remember { mutableStateOf(false) }
    var showMilestones by remember { mutableStateOf(false) }
    var allXp by remember { mutableStateOf(false) }
    val badges = me?.badges.orEmpty()

    if (showStrengthSheet) {
        ManualStrengthLogSheet(
            unitSystem = appSettings.unitSystem,
            onDismiss = { showStrengthSheet = false },
            onSubmit = viewModel::logStrengthVolume,
        )
    }

    if (showMilestones) {
        AlertDialog(
            onDismissRequest = { showMilestones = false },
            title = { Text("Milestones") },
            text = {
                LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(badges, key = { it.id }) { badge ->
                        Column {
                            Text(
                                badge.title + if (badge.unlocked) " · unlocked" else "",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(badge.description, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = { showMilestones = false }) { Text("Close") } },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            PageHeader("Profile") {
                HeaderButton(
                    if (unreadCount > 0) Icons.Rounded.NotificationsActive else Icons.Rounded.Notifications,
                    "Notifications",
                ) {
                    showNotifications = true
                    viewModel.markNotificationsRead()
                }
                HeaderButton(Icons.Rounded.Settings, "Settings", onOpenSettings)
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState, Modifier.padding(bottom = LocalBottomBarInset.current)) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp + LocalBottomBarInset.current),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        GuildAvatar(
                            name = me?.user?.username ?: "Athlete",
                            avatarUrl = me?.user?.avatarUrl,
                            size = 68.dp,
                            modifier = Modifier.clickable {
                                avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                me?.user?.username ?: "Loading…",
                                style = MaterialTheme.typography.headlineSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Level ${me?.levelProgress?.level ?: 1}", style = MaterialTheme.typography.labelLarge)
                        Muted(xpLine(me?.levelProgress?.xpIntoCurrentLevel ?: 0, me?.levelProgress?.xpForNextLevel ?: 100))
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { (me?.levelProgress?.progress ?: 0.0).toFloat() },
                        color = MaterialTheme.colorScheme.tertiary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        drawStopIndicator = {},
                        gapSize = 0.dp,
                        modifier = Modifier.fillMaxWidth().height(8.dp),
                    )
                    Spacer(Modifier.height(18.dp))
                    Row(Modifier.fillMaxWidth()) {
                        Stat(String.format(Locale.US, "%,d", me?.user?.totalXp ?: 0), "total XP", MaterialTheme.colorScheme.tertiary)
                        Stat("${me?.user?.currentStreak ?: 0}", "day streak", MaterialTheme.colorScheme.secondary)
                        Stat("$activeDaysCount", "active days", MaterialTheme.colorScheme.onSurface)
                    }
                }
            }

            item {
                AppCard {
                    PunchCardDotGrid(
                        cells = consistencyCells,
                        columns = 7,
                        columnHeaders = headers,
                        title = "Last 8 weeks",
                        accentColor = MaterialTheme.colorScheme.secondary,
                        dotSize = 14.dp,
                        spacing = 10.dp,
                    )
                }
            }

            if (badges.isNotEmpty()) {
                item { SectionHeader("Milestones", "See all") { showMilestones = true } }
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val shown = badges.sortedByDescending { it.unlocked }.take(4)
                        shown.forEach { badge ->
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                IconCircle(
                                    Icons.Rounded.EmojiEvents,
                                    if (badge.unlocked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    64.dp,
                                )
                                Spacer(Modifier.height(8.dp))
                                // Wrap between words only: a hyphen inside a short title reads as a mistake.
                                Text(badge.title, style = MaterialTheme.typography.labelMedium.copy(hyphens = Hyphens.None), textAlign = TextAlign.Center)
                            }
                        }
                        repeat(4 - shown.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }

            item {
                SectionHeader("Recent XP", if (history.size > 2) (if (allXp) "Show less" else "See all") else null) {
                    allXp = !allXp
                }
            }
            if (history.isEmpty()) {
                item { Muted("Finish a competition in 1st or 2nd place to record XP awards.") }
            } else {
                items(if (allXp) history else history.take(2), key = { it.id }) { entry ->
                    Column {
                        Row(Modifier.padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(entry.reason, style = MaterialTheme.typography.titleSmall)
                                entry.competitionName?.let { Muted(it) }
                            }
                            Text(
                                "+${entry.amount}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.tertiary,
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }

            item { SectionHeader("Recent logs", "+ Log lift") { showStrengthSheet = true } }
            if (recentLogs.isEmpty()) {
                item { Muted("No workouts logged yet. Sync Health Connect or log a session.") }
            } else {
                items(recentLogs, key = { "log-" + it.id }) { act ->
                    Column {
                        Row(
                            Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            IconCircle(metricIcon(act.metricType), MaterialTheme.colorScheme.onSurfaceVariant, 40.dp)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    formatMetricValue(act.value, act.metricType, null, appSettings.unitSystem),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Muted(act.title ?: if (act.source == "HEALTH_CONNECT") "Health Connect" else "Manual log")
                            }
                            Muted(timeAgo(act.recordedAt))
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }
}

private fun metricIcon(metricType: String): ImageVector = when (metricType) {
    "STEPS" -> Icons.AutoMirrored.Rounded.DirectionsWalk
    "DISTANCE_KM" -> Icons.AutoMirrored.Rounded.DirectionsRun
    "ACTIVE_MINUTES" -> Icons.Rounded.Timer
    else -> Icons.Rounded.FitnessCenter
}

@Composable
private fun Muted(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun IconCircle(icon: ImageVector, tint: Color, size: Dp) {
    Box(
        Modifier.size(size).background(tint.copy(alpha = 0.13f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size / 2))
    }
}

@Composable
private fun RowScope.Stat(value: String, label: String, color: Color) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineSmall, color = color)
        Muted(label)
    }
}

@Composable
private fun SectionHeader(title: String, action: String?, onAction: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (action != null) {
            Text(
                action,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clickable(onClick = onAction).padding(vertical = 4.dp),
            )
        }
    }
}
