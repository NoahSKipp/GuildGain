package com.guildgain.app.ui.guilds

import com.guildgain.app.ui.components.LocalBottomBarInset
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.unit.dp
import com.guildgain.app.ui.components.EmptyStateCard
import com.guildgain.app.ui.components.HeaderButton
import com.guildgain.app.ui.components.PageHeader
import com.guildgain.app.ui.components.UnderlineTabs
import java.util.Locale

@Composable
fun GuildsScreen(
    viewModel: GuildsViewModel,
    onOpenGuild: (String) -> Unit,
    onOpenRecap: (String) -> Unit,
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

    val loaded by viewModel.loaded.collectAsState()
    LaunchedEffect(Unit) { viewModel.refreshAll() }

    com.guildgain.app.ui.components.TransientSnackbarEffect(
        message = message,
        snackbarHostState = snackbarHostState,
        onConsumed = viewModel::clearMessage,
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            PageHeader("Guilds") {
                TextButton(shape = MaterialTheme.shapes.small, onClick = { showJoinDialog = true }) { Text("Join") }
                HeaderButton(Icons.Rounded.Add, "Create guild") { showCreateDialog = true }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState, Modifier.padding(bottom = LocalBottomBarInset.current)) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            UnderlineTabs(
                listOf("Mine", "Discover", "Friends"),
                selectedTab,
                { selectedTab = it },
                badges = mapOf(2 to friends.incoming.size),
            )

            if (selectedTab == 0) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 8.dp + LocalBottomBarInset.current),
                ) {
                    if (guilds.isEmpty() && loaded) {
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
                            GuildListRow(
                                name = g.name,
                                avatarUrl = g.avatarUrl,
                                line = guildLine(g.memberCount, g.activeCompetitionsCount),
                                avatarSize = 52.dp,
                                onClick = { onOpenGuild(g.id) },
                            ) {
                                // The row opens the guild; only this opens its recap.
                                OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { onOpenRecap(g.id) }) { Text("Recap") }
                            }
                        }
                    }
                }
            } else if (selectedTab == 1) {
                GuildDiscoverTab(viewModel = viewModel, onOpenGuild = onOpenGuild)
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 12.dp + LocalBottomBarInset.current),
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
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    if (searchResults.isNotEmpty()) {
                        item { ListLabel("Search results") }
                        items(searchResults, key = { "found-${it.id}" }) { u ->
                            GuildListRow(u.username, u.avatarUrl, null) {
                                when {
                                    friends.accepted.any { it.id == u.id } ->
                                        Text("Friends", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                    friends.outgoing.any { it.id == u.id } ->
                                        Text("Requested", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    friends.incoming.any { it.id == u.id } ->
                                        Button(shape = MaterialTheme.shapes.small, onClick = { viewModel.acceptFriend(u.id) }) { Text("Accept") }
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

                    if (friends.incoming.isNotEmpty()) {
                        item { ListLabel("Requests") }
                        items(friends.incoming, key = { it.id }) { f ->
                            GuildListRow(f.username, f.avatarUrl, null) {
                                Button(shape = MaterialTheme.shapes.small, onClick = { viewModel.acceptFriend(f.id) }) { Text("Accept") }
                                TextButton(shape = MaterialTheme.shapes.small, onClick = { viewModel.declineFriend(f.id) }) { Text("Decline") }
                            }
                        }
                    }

                    if (friends.outgoing.isNotEmpty()) {
                        item { ListLabel("Sent") }
                        items(friends.outgoing, key = { "out-${it.id}" }) { f ->
                            GuildListRow(f.username, f.avatarUrl, "Waiting") {
                                TextButton(shape = MaterialTheme.shapes.small, onClick = { viewModel.cancelFriendRequest(f.id) }) { Text("Cancel") }
                            }
                        }
                    }

                    item { ListLabel("Friends") }
                    if (friends.accepted.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No friends added yet",
                                subtitle = "Search usernames above to invite friends to challenges.",
                            )
                        }
                    } else {
                        items(friends.accepted, key = { it.id }) { f ->
                            GuildListRow(f.username, f.avatarUrl, "Level ${f.level} · ${f.currentStreak} day streak") {
                                Text(
                                    String.format(Locale.US, "%,d XP", f.totalXp),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.tertiary,
                                )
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
                    shape = MaterialTheme.shapes.small,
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
                shape = MaterialTheme.shapes.small,
                onClick = { onCreate(name, description, selectedImage, !isPrivate) },
                enabled = !isSubmitting && name.trim().length >= 2,
            ) {
                Text(if (isSubmitting) "Creating..." else "Create")
            }
        },
        dismissButton = {
            TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss, enabled = !isSubmitting) { Text("Cancel") }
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
                shape = MaterialTheme.shapes.small,
                onClick = { onJoin(code) },
                enabled = !isSubmitting && code.trim().length >= 4,
            ) {
                Text(if (isSubmitting) "Joining..." else "Join")
            }
        },
        dismissButton = {
            TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss, enabled = !isSubmitting) { Text("Cancel") }
        },
    )
}
