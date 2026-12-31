package com.guildgain.app.ui.auth

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import com.guildgain.app.core.health.HealthConnectAvailability
import com.guildgain.app.core.theme.GuildGainNumericStyles
import com.guildgain.app.ui.components.GuildAvatar
import com.guildgain.app.ui.guilds.GuildsViewModel
import com.guildgain.app.ui.home.HomeViewModel

private data class PermissionRow(val title: String, val detail: String)

private val healthPermissionRows = listOf(
    PermissionRow("Steps", "Counted for daily step sprints and totals"),
    PermissionRow("Distance", "Tracks running, walking, and cycling km"),
    PermissionRow("Exercise sessions", "Workout logs and active session duration"),
    PermissionRow("Active & total calories", "Energy burn metrics for cardio challenges"),
)

@Composable
fun OnboardingFlowScreen(
    homeViewModel: HomeViewModel,
    guildsViewModel: GuildsViewModel,
    onComplete: () -> Unit,
) {
    // 0 = Health Connect Permissions, 1 = Join or Create Guild
    var stage by remember { mutableIntStateOf(0) }
    val hasPermissions by homeViewModel.hasHealthPermissions.collectAsState()
    val existingGuilds by guildsViewModel.guilds.collectAsState()
    val guildMessage by guildsViewModel.message.collectAsState()
    val isSubmitting by guildsViewModel.isSubmitting.collectAsState()

    var guildMode by remember { mutableIntStateOf(0) } // 0 = Join, 1 = Create
    var showAddGuildForm by remember { mutableStateOf(false) }
    var inviteCode by remember { mutableStateOf("") }
    var guildName by remember { mutableStateOf("") }
    var guildDescription by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        guildsViewModel.refreshAll()
    }

    LaunchedEffect(stage) {
        if (stage == 1) {
            guildsViewModel.refreshAll()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract(),
    ) {
        homeViewModel.checkPermissions()
        homeViewModel.refresh(syncHealth = true)
        stage = 1
    }

    val availability = homeViewModel.healthConnectAvailability
    val hasExistingGuilds = existingGuilds.isNotEmpty()
    val formVisible = !hasExistingGuilds || showAddGuildForm

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (stage == 0) {
                    Button(
                        onClick = {
                            if (availability == HealthConnectAvailability.AVAILABLE && !hasPermissions) {
                                permissionLauncher.launch(homeViewModel.requiredHealthPermissions)
                            } else {
                                stage = 1
                            }
                        },
                        shape = MaterialTheme.shapes.small,
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) {
                        Text(
                            text = if (availability == HealthConnectAvailability.AVAILABLE && !hasPermissions) {
                                "Grant permissions"
                            } else {
                                "Continue"
                            },
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    TextButton(
                        shape = MaterialTheme.shapes.small,
                        onClick = { stage = 1 },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Skip for now",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else if (!formVisible) {
                    Button(
                        onClick = {
                            guildsViewModel.clearMessage()
                            onComplete()
                        },
                        shape = MaterialTheme.shapes.small,
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) {
                        Text(
                            text = "Continue",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                } else {
                    Button(
                        onClick = {
                            localError = null
                            if (guildMode == 0) {
                                val trimmed = inviteCode.trim()
                                if (trimmed.length < 4) {
                                    localError = "Enter a valid invite code (at least 4 characters)."
                                    return@Button
                                }
                                guildsViewModel.joinGuild(trimmed) {
                                    guildsViewModel.clearMessage()
                                    onComplete()
                                }
                            } else {
                                val trimmed = guildName.trim()
                                if (trimmed.length < 2) {
                                    localError = "Enter a guild name (at least 2 characters)."
                                    return@Button
                                }
                                guildsViewModel.clearMessage()
                                guildsViewModel.createGuild(
                                    trimmed,
                                    guildDescription.trim().ifBlank { null },
                                    null,
                                ) {
                                    guildsViewModel.clearMessage()
                                    onComplete()
                                }
                            }
                        },
                        enabled = !isSubmitting,
                        shape = MaterialTheme.shapes.small,
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) {
                        Text(
                            text = when {
                                isSubmitting && guildMode == 0 -> "Joining..."
                                isSubmitting -> "Creating..."
                                guildMode == 0 -> "Join guild"
                                else -> "Create guild"
                            },
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    TextButton(
                        shape = MaterialTheme.shapes.small,
                        onClick = {
                            guildsViewModel.clearMessage()
                            onComplete()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = if (hasExistingGuilds) {
                                "Continue with existing guilds"
                            } else {
                                "Continue without a guild"
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            if (stage == 0) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "HEALTH DATA",
                        style = GuildGainNumericStyles.Eyebrow,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Connect Health Connect",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = when {
                            availability != HealthConnectAvailability.AVAILABLE ->
                                "Health Connect is not installed or ready on this device. You can still log workouts manually and connect later in Profile."
                            hasPermissions ->
                                "Health Connect permissions are already granted for automatic hourly sync."
                            else ->
                                "Allow read access so GuildGain can sync workouts automatically and deduplicate records on your server."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        healthPermissionRows.forEachIndexed { idx, row ->
                            if (idx > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = row.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = row.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "GUILD SETUP",
                        style = GuildGainNumericStyles.Eyebrow,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (hasExistingGuilds) "Your guilds are ready" else "Join or create a guild",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = if (hasExistingGuilds) {
                            "You are already a member of ${existingGuilds.size} ${if (existingGuilds.size == 1) "guild" else "guilds"}. Continue to jump right in, or join/create another below."
                        } else {
                            "Guilds scope shared leaderboards, invite codes, and head-to-head fitness challenges."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (hasExistingGuilds) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            existingGuilds.forEachIndexed { idx, g ->
                                if (idx > 0) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    GuildAvatar(name = g.name, avatarUrl = g.avatarUrl, size = 40.dp)
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = g.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = "${g.memberCount} members · ${g.activeCompetitionsCount} active · ${g.myTierName ?: g.myRole}",
                                            style = GuildGainNumericStyles.MetricSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            localError = null
                            guildsViewModel.clearMessage()
                            showAddGuildForm = !showAddGuildForm
                        },
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (showAddGuildForm) "Hide form" else "Join or create another guild")
                    }
                }

                if (formVisible) {
                    // Hairline segmented switcher
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            listOf("Join code", "Create guild").forEachIndexed { idx, label ->
                                val selected = guildMode == idx
                                Surface(
                                    onClick = {
                                        localError = null
                                        guildsViewModel.clearMessage()
                                        guildMode = idx
                                    },
                                    shape = MaterialTheme.shapes.small,
                                    color = if (selected) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(vertical = 10.dp),
                                        horizontalArrangement = Arrangement.Center,
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (guildMode == 0) {
                        OutlinedTextField(
                            value = inviteCode,
                            onValueChange = { inviteCode = it.uppercase() },
                            label = { Text("Invite code") },
                            placeholder = { Text("AB12CD34") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedTextField(
                                value = guildName,
                                onValueChange = { guildName = it },
                                label = { Text("Guild name") },
                                placeholder = { Text("Morning Run Club") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = guildDescription,
                                onValueChange = { guildDescription = it },
                                label = { Text("Description (optional)") },
                                maxLines = 3,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    val shownError = localError ?: guildMessage?.takeUnless {
                        it.startsWith("Created ") || it.startsWith("Joined ")
                    }
                    if (!shownError.isNullOrBlank()) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.errorContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = shownError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}
