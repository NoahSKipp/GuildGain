package com.guildgain.app.ui.settings

import com.guildgain.app.ui.components.selectedChipColors
import com.guildgain.app.ui.components.cardBorder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.guildgain.app.ui.components.zoneLabel
import androidx.health.connect.client.PermissionController
import com.guildgain.app.ui.components.AppTopBar
import com.guildgain.app.BuildConfig
import com.guildgain.app.core.auth.AuthSessionState
import com.guildgain.app.core.prefs.AppLook
import com.guildgain.app.core.prefs.ThemeMode
import com.guildgain.app.core.prefs.UnitSystem
import com.guildgain.app.core.prefs.WeekStartDay
import com.guildgain.app.core.theme.GuildGainNumericStyles
import com.guildgain.app.core.update.AppUpdateState
import com.guildgain.app.ui.components.TransientSnackbarEffect

private val STEP_PRESETS = listOf(6_000, 8_000, 10_000, 12_000)
private val ACTIVE_MINUTE_PRESETS = listOf(30, 45, 60, 90)
private val SYNC_INTERVAL_HOURS = listOf(1, 2, 4, 6)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onSignOut: () -> Unit,
    onSwitchServer: () -> Unit,
) {
    val settings by viewModel.settings.collectAsState()
    val updateState by viewModel.updateState.collectAsState()
    val me by viewModel.me.collectAsState()
    val session by viewModel.sessionState.collectAsState()
    val serverConfig by viewModel.serverConfig.collectAsState()
    val hasPermissions by viewModel.hasHealthPermissions.collectAsState()
    val lastSyncLabel by viewModel.lastSyncLabel.collectAsState()
    val isSaving by viewModel.isSaving.collectAsState()
    val message by viewModel.message.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    var stepsText by remember { mutableStateOf(settings.dailyStepsGoal.toString()) }
    var minutesText by remember { mutableStateOf(settings.dailyActiveMinutesGoal.toString()) }
    var username by remember { mutableStateOf(me?.user?.username.orEmpty()) }
    var showSwitchServerDialog by remember { mutableStateOf(false) }

    LaunchedEffect(settings.dailyStepsGoal, settings.dailyActiveMinutesGoal) {
        stepsText = settings.dailyStepsGoal.toString()
        minutesText = settings.dailyActiveMinutesGoal.toString()
    }
    LaunchedEffect(me?.user?.username) {
        me?.user?.let { username = it.username }
    }

    val healthPermissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract(),
    ) {
        viewModel.refresh()
    }

    TransientSnackbarEffect(
        message = message,
        snackbarHostState = snackbarHostState,
        onConsumed = viewModel::clearMessage,
    )

    if (showSwitchServerDialog) {
        AlertDialog(
            onDismissRequest = { showSwitchServerDialog = false },
            title = { Text("Switch server?") },
            text = {
                Text("This will sign you out and take you back to server setup.")
            },
            confirmButton = {
                TextButton(
                    shape = MaterialTheme.shapes.small,
                    onClick = {
                        showSwitchServerDialog = false
                        onSwitchServer()
                    },
                ) {
                    Text("Switch server")
                }
            },
            dismissButton = {
                TextButton(shape = MaterialTheme.shapes.small, onClick = { showSwitchServerDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            AppTopBar(title = "Settings", onBack = onBack)
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. Calendar & Display (synced)
            item {
                SettingsSectionCard(
                    title = "Calendar & display",
                    subtitle = "Synced to your account across Android and Web.",
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Week starts on",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                colors = selectedChipColors(),
                                selected = settings.weekStartsOn == WeekStartDay.MONDAY,
                                onClick = { viewModel.setWeekStartsOn(WeekStartDay.MONDAY) },
                                label = { Text("Monday") },
                            )
                            FilterChip(
                                colors = selectedChipColors(),
                                selected = settings.weekStartsOn == WeekStartDay.SUNDAY,
                                onClick = { viewModel.setWeekStartsOn(WeekStartDay.SUNDAY) },
                                label = { Text("Sunday") },
                            )
                        }
                        Text(
                            text = if (settings.weekStartsOn == WeekStartDay.SUNDAY) {
                                "Weekly rhythm & 8-week consistency run Sun – Sat."
                            } else {
                                "Weekly rhythm & 8-week consistency run Mon – Sun."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val zone = java.time.ZoneId.systemDefault()
                        val now = java.time.Instant.now()
                        Text(
                            text = "Timezone: ${zoneLabel(zone, now)}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            text = "Taken from your phone. Your days, day streak and challenge days start at midnight here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Units",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                colors = selectedChipColors(),
                                selected = settings.unitSystem == UnitSystem.METRIC,
                                onClick = { viewModel.setUnitSystem(UnitSystem.METRIC) },
                                label = { Text("Metric (km, kg)") },
                            )
                            FilterChip(
                                colors = selectedChipColors(),
                                selected = settings.unitSystem == UnitSystem.IMPERIAL,
                                onClick = { viewModel.setUnitSystem(UnitSystem.IMPERIAL) },
                                label = { Text("Imperial (mi, lb)") },
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Default guild leaderboard",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(
                                "monthly" to "Monthly",
                                "all_time" to "All-time",
                                "streaks" to "Streaks",
                            ).forEach { (key, label) ->
                                FilterChip(
                                    colors = selectedChipColors(),
                                    selected = settings.defaultLeaderboardScope == key,
                                    onClick = { viewModel.setDefaultLeaderboardScope(key) },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }
                }
            }

            // 2. Daily Targets (synced)
            item {
                SettingsSectionCard(
                    title = "Daily targets",
                    subtitle = "Used on your Today Daily Pulse progress bars.",
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = stepsText,
                            onValueChange = { stepsText = it.filter(Char::isDigit) },
                            label = { Text("Daily steps goal") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            STEP_PRESETS.forEach { preset ->
                                FilterChip(
                                    colors = selectedChipColors(),
                                    selected = stepsText.toIntOrNull() == preset,
                                    onClick = { stepsText = preset.toString() },
                                    label = { Text("%,d".format(preset)) },
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = minutesText,
                            onValueChange = { minutesText = it.filter(Char::isDigit) },
                            label = { Text("Daily active minutes goal") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            ACTIVE_MINUTE_PRESETS.forEach { preset ->
                                FilterChip(
                                    colors = selectedChipColors(),
                                    selected = minutesText.toIntOrNull() == preset,
                                    onClick = { minutesText = preset.toString() },
                                    label = { Text("${preset}m") },
                                )
                            }
                        }
                    }

                    FilledTonalButton(
                        onClick = {
                            val steps = stepsText.toIntOrNull() ?: settings.dailyStepsGoal
                            val minutes = minutesText.toIntOrNull() ?: settings.dailyActiveMinutesGoal
                            viewModel.saveDailyGoals(steps, minutes)
                        },
                        enabled = !isSaving,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Text("Save targets")
                    }
                }
            }

            item {
                SettingsSectionCard(
                    title = "Daily recap",
                    subtitle = "How your guild did yesterday, on the first open of the day, with an 8 am notification.",
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Show the pop-up", modifier = Modifier.weight(1f))
                        Switch(
                            checked = settings.dailyRecap,
                            onCheckedChange = { viewModel.setDailyRecap(it) },
                        )
                    }
                }
            }

            item {
                SettingsSectionCard(
                    title = "Challenge reminders",
                    subtitle = "At 6, 9, 11, 11:30, 11:45 and 11:55 pm, for quotas not met yet.",
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Remind me", modifier = Modifier.weight(1f))
                        Switch(
                            checked = settings.challengeReminders,
                            onCheckedChange = { viewModel.setChallengeReminders(it) },
                        )
                    }
                }
            }

            // 3. Appearance
            item {
                SettingsSectionCard(
                    title = "Appearance",
                    subtitle = "Choose how GuildGain looks on this device.",
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            colors = selectedChipColors(),
                            selected = settings.themeMode == ThemeMode.SYSTEM,
                            onClick = { viewModel.setThemeMode(ThemeMode.SYSTEM) },
                            label = { Text("System") },
                        )
                        FilterChip(
                            colors = selectedChipColors(),
                            selected = settings.themeMode == ThemeMode.DARK,
                            onClick = { viewModel.setThemeMode(ThemeMode.DARK) },
                            label = { Text("Dark") },
                        )
                        FilterChip(
                            colors = selectedChipColors(),
                            selected = settings.themeMode == ThemeMode.LIGHT,
                            onClick = { viewModel.setThemeMode(ThemeMode.LIGHT) },
                            label = { Text("Light") },
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Theme",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            text = if (settings.look == AppLook.SLATE) {
                                "The earlier slate grey look with condensed titles"
                            } else {
                                "Flat black, or white in light mode"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                colors = selectedChipColors(),
                                selected = settings.look == AppLook.MONO,
                                onClick = { viewModel.setLook(AppLook.MONO) },
                                label = { Text("Mono") },
                            )
                            FilterChip(
                                colors = selectedChipColors(),
                                selected = settings.look == AppLook.SLATE,
                                onClick = { viewModel.setLook(AppLook.SLATE) },
                                label = { Text("Slate") },
                            )
                        }
                    }
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "Use phone colors",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                )
                                Text(
                                    text = "Take the accent color from your wallpaper (Material You)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = settings.useSystemAccent,
                                onCheckedChange = { viewModel.setUseSystemAccent(it) },
                            )
                        }
                    }
                }
            }

            // 4. Health Connect & Sync
            item {
                SettingsSectionCard(
                    title = "Health Connect & sync",
                    subtitle = lastSyncLabel,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Permissions",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                text = if (hasPermissions) "Connected" else "Permissions needed",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (hasPermissions) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (hasPermissions) {
                            FilledTonalButton(
                                onClick = { viewModel.syncHealthNow() },
                                enabled = !isSaving,
                                shape = MaterialTheme.shapes.small,
                            ) { Text("Sync now") }
                        } else {
                            Button(
                                onClick = { healthPermissionLauncher.launch(viewModel.requiredHealthPermissions) },
                                shape = MaterialTheme.shapes.small,
                            ) { Text("Allow") }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Background sync",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                text = "Periodic WorkManager sync while connected",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.backgroundSyncEnabled,
                            onCheckedChange = { viewModel.setBackgroundSyncEnabled(it) },
                        )
                    }

                    if (settings.backgroundSyncEnabled) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Sync frequency",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SYNC_INTERVAL_HOURS.forEach { hrs ->
                                    FilterChip(
                                        colors = selectedChipColors(),
                                        selected = settings.backgroundSyncIntervalHours == hrs,
                                        onClick = { viewModel.setBackgroundSyncIntervalHours(hrs) },
                                        label = { Text("${hrs}h") },
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Auto-sync on launch",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                text = "Pull fresh Health Connect data when opening the app",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.autoSyncOnOpen,
                            onCheckedChange = { viewModel.setAutoSyncOnOpen(it) },
                        )
                    }
                }
            }

            // 5. Account & Server
            item {
                SettingsSectionCard(
                    title = "Account & server",
                    subtitle = serverConfig.serverName,
                ) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FilledTonalButton(
                        onClick = { viewModel.saveProfile(username) },
                        enabled = !isSaving,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Text("Save profile")
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Connected server",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            text = serverConfig.apiBaseUrl.trimEnd('/'),
                            style = GuildGainNumericStyles.MetricSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val authLabel = when (val s = session) {
                            is AuthSessionState.Authenticated -> "Signed in · ${s.issuerUrl}"
                            else -> "Signed out"
                        }
                        Text(
                            text = authLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { showSwitchServerDialog = true },
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Switch server")
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Sign out", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            // Guild board & photos
            item {
                val showBoard by viewModel.showGuildBoard.collectAsState()
                val shareDefault by viewModel.shareProgressPhotos.collectAsState()
                SettingsSectionCard(
                    title = "Guild board & photos",
                    subtitle = "Control what you see and what you share. You can also hide individual posts from the board.",
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Show guild board",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                text = "See posts and progress photos from your guilds",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = showBoard, onCheckedChange = { viewModel.setShowGuildBoard(it) })
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Share progress photos to guild",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                text = "New challenge photos are posted to the guild board automatically",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = shareDefault, onCheckedChange = { viewModel.setShareProgressPhotos(it) })
                    }
                }
            }

            // 6. App & Storage
            item {
                SettingsSectionCard(
                    title = "App & storage",
                    subtitle = "GuildGain v${BuildConfig.VERSION_NAME} · build ${BuildConfig.VERSION_CODE} (${BuildConfig.GIT_SHA})",
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Auto-check for updates",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                text = "Check GitHub Releases when opening the app",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.autoCheckUpdates,
                            onCheckedChange = { viewModel.setAutoCheckUpdates(it) },
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val statusText = when (val s = updateState) {
                            is AppUpdateState.Idle -> "Tap Check now to look for newer APK releases"
                            is AppUpdateState.Checking -> "Checking GitHub Releases…"
                            is AppUpdateState.UpToDate -> "You're up to date"
                            is AppUpdateState.Available -> "Update available (${s.info.tagName}" +
                                (s.info.remoteBuildCode?.let { " · build $it" } ?: "") + ")"
                            is AppUpdateState.Downloading -> {
                                val pct = if (s.totalBytes > 0L) {
                                    ((s.bytesDownloaded.toFloat() / s.totalBytes.toFloat()) * 100).toInt().coerceIn(0, 100)
                                } else {
                                    0
                                }
                                "Downloading ${s.info.tagName}… $pct%"
                            }
                            is AppUpdateState.ReadyToInstall ->
                                if (s.needsInstallPermission) "Permission needed to install ${s.info.tagName}"
                                else "${s.info.tagName} ready to install"
                            is AppUpdateState.Error -> s.message
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "App updates",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                )
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = when (updateState) {
                                        is AppUpdateState.Available,
                                        is AppUpdateState.ReadyToInstall,
                                        is AppUpdateState.UpToDate,
                                        -> MaterialTheme.colorScheme.primary
                                        is AppUpdateState.Error -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                            when (val s = updateState) {
                                is AppUpdateState.Available -> FilledTonalButton(
                                    onClick = { viewModel.downloadUpdate(s.info) },
                                    shape = MaterialTheme.shapes.small,
                                ) { Text("Download") }
                                is AppUpdateState.ReadyToInstall -> Button(
                                    onClick = { viewModel.installReadyApk() },
                                    shape = MaterialTheme.shapes.small,
                                ) { Text(if (s.needsInstallPermission) "Allow" else "Install") }
                                is AppUpdateState.Checking,
                                is AppUpdateState.Downloading,
                                -> OutlinedButton(
                                    onClick = {},
                                    enabled = false,
                                    shape = MaterialTheme.shapes.small,
                                ) { Text("Working…") }
                                is AppUpdateState.Error -> OutlinedButton(
                                    onClick = {
                                        if (s.info != null) viewModel.downloadUpdate(s.info)
                                        else viewModel.checkForUpdatesNow()
                                    },
                                    shape = MaterialTheme.shapes.small,
                                ) { Text(if (s.info != null) "Retry" else "Check now") }
                                else -> OutlinedButton(
                                    onClick = { viewModel.checkForUpdatesNow() },
                                    shape = MaterialTheme.shapes.small,
                                ) { Text("Check now") }
                            }
                        }

                        if (updateState is AppUpdateState.Downloading) {
                            val d = updateState as AppUpdateState.Downloading
                            if (d.totalBytes > 0L) {
                                LinearProgressIndicator(
                                    progress = { (d.bytesDownloaded.toFloat() / d.totalBytes.toFloat()).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Offline cache",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                text = "Clear locally cached guilds, challenges, and logs and reload from server",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedButton(
                            onClick = { viewModel.clearOfflineCache() },
                            enabled = !isSaving,
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Text("Clear")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    subtitle: String? = null,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = cardBorder(),
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            content()
        }
    }
}
