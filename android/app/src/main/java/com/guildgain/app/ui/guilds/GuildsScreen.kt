package com.guildgain.app.ui.guilds

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.guildgain.app.ui.components.AppTopBar
import com.guildgain.app.ui.components.EmptyStateCard
import com.guildgain.app.ui.components.GuildAvatar
import com.guildgain.app.ui.components.XpPill

@Composable
fun GuildsScreen(
    viewModel: GuildsViewModel,
    onOpenGuild: (String) -> Unit,
) {
    val guilds by viewModel.guilds.collectAsState()
    val friends by viewModel.friends.collectAsState()
    val searchResults by viewModel.searchResults.collectAsState()
    val message by viewModel.message.collectAsState()
    val isSubmitting by viewModel.isSubmitting.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showJoinDialog by remember { mutableStateOf(false) }
    var friendSearch by remember { mutableStateOf("") }
    val snackbarHostState = remember { SnackbarHostState() }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current

    com.guildgain.app.ui.components.TransientSnackbarEffect(
        message = message,
        snackbarHostState = snackbarHostState,
        onConsumed = viewModel::clearMessage,
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            AppTopBar(title = "Guilds") {
                FilledTonalButton(onClick = { showJoinDialog = true }) {
                    Icon(Icons.Rounded.GroupAdd, contentDescription = null)
                    Text(" Join Code")
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (selectedTab == 0) {
                FloatingActionButton(
                    onClick = { showCreateDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Create guild")
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("My Guilds (${guilds.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Discover", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = {
                        val pending = friends.incoming.size
                        androidx.compose.material3.BadgedBox(
                            badge = { if (pending > 0) androidx.compose.material3.Badge { Text("$pending") } },
                        ) {
                            Text("Friends (${friends.accepted.size})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    },
                )
            }

            if (selectedTab == 0) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (guilds.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No guilds yet",
                                subtitle = "Create your own squad or paste an invite code to compete with friends.",
                                actionLabel = "Create Guild",
                                onAction = { showCreateDialog = true },
                            )
                        }
                    } else {
                        items(guilds, key = { it.id }) { g ->
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                ),
                                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenGuild(g.id) },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    GuildAvatar(name = g.name, avatarUrl = g.avatarUrl, size = 44.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = g.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = "${g.memberCount} members · ${g.activeCompetitionsCount} active · ${g.myTierName ?: g.myRole}",
                                            style = com.guildgain.app.core.theme.GuildGainNumericStyles.MetricSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (g.inviteCode.isNotBlank()) {
                                        Text(
                                            text = g.inviteCode,
                                            style = com.guildgain.app.core.theme.GuildGainNumericStyles.MetricSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (selectedTab == 1) {
                GuildDiscoverTab(viewModel = viewModel, onOpenGuild = onOpenGuild)
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        OutlinedTextField(
                            value = friendSearch,
                            onValueChange = {
                                friendSearch = it
                                viewModel.searchUsers(it)
                            },
                            label = { Text("Find friend by username") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    if (searchResults.isNotEmpty()) {
                        item { Text("Search Results", style = MaterialTheme.typography.titleSmall) }
                        items(searchResults, key = { it.id }) { u ->
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    GuildAvatar(name = u.displayName, avatarUrl = u.avatarUrl, size = 38.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(u.displayName, style = MaterialTheme.typography.titleSmall)
                                        Text("@${u.username}", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    when {
                                        friends.accepted.any { it.id == u.id } ->
                                            Text("Friends", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                        friends.outgoing.any { it.id == u.id } ->
                                            Text("Requested", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        friends.incoming.any { it.id == u.id } ->
                                            Button(onClick = { viewModel.acceptFriend(u.id) }) { Text("Accept") }
                                        else ->
                                            IconButton(onClick = {
                                                focusManager.clearFocus()
                                                viewModel.sendFriendRequest(u.username)
                                            }) {
                                                Icon(Icons.Rounded.PersonAdd, contentDescription = "Add friend")
                                            }
                                    }
                                }
                            }
                        }
                    }

                    if (friends.incoming.isNotEmpty()) {
                        item { Text("Incoming requests", style = MaterialTheme.typography.titleSmall) }
                        items(friends.incoming, key = { it.id }) { f ->
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    GuildAvatar(name = f.displayName, avatarUrl = f.avatarUrl, size = 38.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(f.displayName, style = MaterialTheme.typography.titleSmall)
                                        Text("@${f.username}", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Button(onClick = { viewModel.acceptFriend(f.id) }) { Text("Accept") }
                                    OutlinedButton(onClick = { viewModel.declineFriend(f.id) }) { Text("No") }
                                }
                            }
                        }
                    }

                    if (friends.outgoing.isNotEmpty()) {
                        item { Text("Sent requests", style = MaterialTheme.typography.titleSmall) }
                        items(friends.outgoing, key = { "out-${it.id}" }) { f ->
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    GuildAvatar(name = f.displayName, avatarUrl = f.avatarUrl, size = 38.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(f.displayName, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "@${f.username} · waiting for a reply",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                    OutlinedButton(onClick = { viewModel.cancelFriendRequest(f.id) }) { Text("Cancel") }
                                }
                            }
                        }
                    }

                    item { Text("Friends", style = MaterialTheme.typography.titleSmall) }
                    if (friends.accepted.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No friends added yet",
                                subtitle = "Search usernames above to invite friends to challenges.",
                            )
                        }
                    } else {
                        items(friends.accepted, key = { it.id }) { f ->
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    GuildAvatar(name = f.displayName, avatarUrl = f.avatarUrl, size = 40.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(f.displayName, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "Level ${f.level} • ${f.currentStreak}d streak",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                    XpPill(f.totalXp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateGuildDialog(
            isSubmitting = isSubmitting,
            onDismiss = { if (!isSubmitting) showCreateDialog = false },
            onCreate = { name, desc, uri, isPublic ->
                viewModel.createGuild(name, desc, uri, onCreated = { showCreateDialog = false }, isPublic = isPublic)
            },
        )
    }

    if (showJoinDialog) {
        JoinGuildDialog(
            isSubmitting = isSubmitting,
            onDismiss = { if (!isSubmitting) showJoinDialog = false },
            onJoin = { code ->
                viewModel.joinGuild(code) {
                    showJoinDialog = false
                }
            },
        )
    }
}

@Composable
private fun CreateGuildDialog(
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onCreate: (String, String?, Uri?, Boolean) -> Unit,
) {
    var isPrivate by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedImage by remember { mutableStateOf<Uri?>(null) }
    var cropSource by remember { mutableStateOf<Uri?>(null) }
    cropSource?.let { source ->
        com.guildgain.app.ui.components.ImageCropDialog(
            uri = source,
            onCancel = { cropSource = null },
            onCropped = { cropped ->
                cropSource = null
                selectedImage = cropped
            },
        )
    }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri -> if (uri != null) cropSource = uri }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Guild") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Guild name") },
                    singleLine = true,
                    enabled = !isSubmitting,
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    enabled = !isSubmitting,
                )
                OutlinedButton(
                    onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    enabled = !isSubmitting,
                ) {
                    Text(if (selectedImage != null) "Avatar selected ✓" else "Pick Avatar Photo")
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Private guild", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (isPrivate) "Only people with the invite code can join" else "Anyone can find and join it",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    androidx.compose.material3.Switch(
                        checked = isPrivate,
                        onCheckedChange = { isPrivate = it },
                        enabled = !isSubmitting,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name, description, selectedImage, !isPrivate) },
                enabled = !isSubmitting && name.trim().length >= 2,
            ) {
                Text(if (isSubmitting) "Creating..." else "Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text("Cancel") }
        },
    )
}

@Composable
private fun JoinGuildDialog(
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onJoin: (String) -> Unit,
) {
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Join Guild") },
        text = {
            OutlinedTextField(
                value = code,
                onValueChange = { code = it.uppercase() },
                label = { Text("Invite code") },
                singleLine = true,
                enabled = !isSubmitting,
            )
        },
        confirmButton = {
            Button(
                onClick = { onJoin(code) },
                enabled = !isSubmitting && code.trim().length >= 4,
            ) {
                Text(if (isSubmitting) "Joining..." else "Join")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text("Cancel") }
        },
    )
}
