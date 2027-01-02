package com.guildgain.app.ui.guilds

import com.guildgain.app.ui.components.selectedChipColors
import com.guildgain.app.ui.components.cardBorder
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.guildgain.app.ui.components.AppTopBar
import com.guildgain.app.core.network.dto.GuildMemberDto
import com.guildgain.app.core.network.dto.GuildPermissionMetaDto
import com.guildgain.app.core.network.dto.GuildRoleTierDto
import com.guildgain.app.core.theme.AmberGold
import com.guildgain.app.ui.components.GuildAvatar
import com.guildgain.app.ui.components.TransientSnackbarEffect
import com.guildgain.app.ui.components.XpPill

private val TIER_COLOR_OPTIONS = listOf(
    "#F59E0B",
    "#14B8A6",
    "#3B82F6",
    "#EC4899",
    "#8B5CF6",
    "#64748B",
)

private val FALLBACK_PERMISSIONS = listOf(
    GuildPermissionMetaDto("INVITE_MEMBERS", "Invite members", "View and share guild invite codes and links."),
    GuildPermissionMetaDto("ROTATE_INVITE_CODE", "Rotate invite code", "Invalidate and regenerate invite codes."),
    GuildPermissionMetaDto("CREATE_COMPETITIONS", "Create challenges", "Launch guild challenges and templates."),
    GuildPermissionMetaDto("MANAGE_COMPETITIONS", "Manage challenges", "Cancel or delete guild challenges."),
    GuildPermissionMetaDto("EDIT_GUILD", "Edit guild", "Update guild name, description, and avatar."),
    GuildPermissionMetaDto("KICK_MEMBERS", "Remove members", "Remove lower-ranked members."),
    GuildPermissionMetaDto("MANAGE_ROLES", "Manage roles & tiers", "Create/edit permission tiers and assign roles."),
)

private fun parseTierColor(hex: String?): Color {
    if (hex.isNullOrBlank()) return Color(0xFF64748B)
    return runCatching {
        Color(android.graphics.Color.parseColor(hex))
    }.getOrDefault(Color(0xFF64748B))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuildDetailScreen(
    guildId: String,
    viewModel: GuildsViewModel,
    onBack: () -> Unit,
    onDeleted: () -> Unit = onBack,
    onOpenRecap: () -> Unit,
    newApprovals: Int,
    onOpenApprovals: () -> Unit,
) {
    val context = LocalContext.current
    val detail by viewModel.guildDetail.collectAsState()
    val leaderboard by viewModel.leaderboard.collectAsState()
    val feed by viewModel.feed.collectAsState()
    val message by viewModel.message.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    var tabIndex by remember { mutableIntStateOf(0) }
    var scope by remember { mutableStateOf("all_time") }
    var showDeleteGuildDialog by remember { mutableStateOf(false) }
    var editingTier by remember { mutableStateOf<GuildRoleTierDto?>(null) }
    var showCreateTierDialog by remember { mutableStateOf(false) }
    var tierPickerMember by remember { mutableStateOf<GuildMemberDto?>(null) }

    LaunchedEffect(guildId) {
        viewModel.openGuild(guildId, scope)
    }

    TransientSnackbarEffect(
        message = message,
        snackbarHostState = snackbarHostState,
        onConsumed = viewModel::clearMessage,
    )

    val activeDetail = detail?.takeIf { it.id == guildId }
    val isOwner = activeDetail?.myRole == "OWNER"
    val myPerms = activeDetail?.myPermissions.orEmpty()
    val canInvite = isOwner || myPerms.contains("INVITE_MEMBERS")
    val canRotate = isOwner || myPerms.contains("ROTATE_INVITE_CODE")
    val canManageRoles = isOwner || myPerms.contains("MANAGE_ROLES")
    val canKick = isOwner || myPerms.contains("KICK_MEMBERS")
    val canDeleteGuild = activeDetail?.canDelete == true || isOwner
    val permCatalog = activeDetail?.availablePermissions?.ifEmpty { FALLBACK_PERMISSIONS } ?: FALLBACK_PERMISSIONS

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            AppTopBar(
                title = activeDetail?.name ?: "Guild",
                onBack = onBack,
                actions = {
                    activeDetail?.let { g ->
                        if (canInvite && g.inviteCode.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "Join my GuildGain squad \"${g.name}\"! Code: ${g.inviteCode}\n${g.inviteLink}",
                                        )
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, "Share Guild Invite"))
                                },
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = "Share invite")
                            }
                        }
                        if (canDeleteGuild) {
                            IconButton(onClick = { showDeleteGuildDialog = true }) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete guild",
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        val g = activeDetail ?: return@Scaffold
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Card(
                border = cardBorder(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    GuildAvatar(name = g.name, avatarUrl = g.avatarUrl, size = 56.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(g.name, style = MaterialTheme.typography.titleLarge)
                        g.description?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = if (g.isPublic) "Public · anyone can join" else "Private · invite code only",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (isOwner || myPerms.contains("EDIT_GUILD")) {
                                androidx.compose.material3.Switch(
                                    checked = !g.isPublic,
                                    onCheckedChange = { priv -> viewModel.setGuildPublic(g.id, !priv) },
                                    modifier = Modifier.padding(start = 4.dp),
                                )
                                Text("Private", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (canInvite && g.inviteCode.isNotBlank()) {
                            Text(
                                "Invite: ${g.inviteCode} · ${g.myTierName ?: g.myRole}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        } else {
                            Text(
                                "Role: ${g.myTierName ?: g.myRole}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (canRotate) {
                        IconButton(onClick = { viewModel.rotateInviteCode(g.id) }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Rotate code")
                        }
                    }
                }
            }

            OutlinedButton(
                shape = MaterialTheme.shapes.small,
                onClick = onOpenRecap,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) { Text("Yesterday's recap") }
            OutlinedButton(
                shape = MaterialTheme.shapes.small,
                onClick = onOpenApprovals,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Text(
                    if (newApprovals > 0) "Approvals · $newApprovals new" else "Approvals",
                    color = if (newApprovals > 0) MaterialTheme.colorScheme.secondary else Color.Unspecified,
                )
            }

            ScrollableTabRow(selectedTabIndex = tabIndex, edgePadding = 0.dp) {
                Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Rank", maxLines = 1, softWrap = false) })
                Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Feed", maxLines = 1, softWrap = false) })
                Tab(selected = tabIndex == 2, onClick = { tabIndex = 2 }, text = { Text("Members", maxLines = 1, softWrap = false) })
                Tab(selected = tabIndex == 3, onClick = { tabIndex = 3 }, text = { Text("Roles", maxLines = 1, softWrap = false) })
                Tab(selected = tabIndex == 4, onClick = { tabIndex = 4 }, text = { Text("Board", maxLines = 1, softWrap = false) })
            }

            when (tabIndex) {
                0 -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf("all_time" to "All-Time", "monthly" to "Monthly", "streaks" to "Streaks").forEach { (key, label) ->
                            FilterChip(
                                colors = selectedChipColors(),
                                selected = scope == key,
                                onClick = {
                                    scope = key
                                    viewModel.loadLeaderboard(guildId, key)
                                },
                                label = { Text(label) },
                            )
                        }
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(leaderboard, key = { it.userId }) { entry ->
                            Card(
                                border = cardBorder(),
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = if (entry.score > 0) "#${entry.rank}" else "-",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (entry.rank == 1 && entry.score > 0) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    GuildAvatar(name = entry.username, avatarUrl = entry.avatarUrl, size = 40.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(entry.username, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "Lvl ${entry.level} • ${entry.tierName ?: entry.role}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (scope == "streaks") {
                                        Text("${entry.score}d", style = MaterialTheme.typography.titleMedium, color = AmberGold)
                                    } else {
                                        XpPill(entry.score)
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(feed, key = { it.id }) { event ->
                            Card(
                                border = cardBorder(),
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(event.summary, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        event.eventType.replace("_", " "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                2 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(g.members, key = { it.userId }) { m ->
                            Card(
                                border = cardBorder(),
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    GuildAvatar(name = m.username, avatarUrl = m.avatarUrl, size = 40.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(m.username, style = MaterialTheme.typography.titleSmall)
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(parseTierColor(m.tierColor)),
                                            )
                                            Text(
                                                m.tierName ?: m.role,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    if (m.role != "OWNER" && canManageRoles && g.tiers.isNotEmpty()) {
                                        TextButton(shape = MaterialTheme.shapes.small, onClick = { tierPickerMember = m }) {
                                            Text("Tier")
                                        }
                                    }
                                    if (m.role != "OWNER" && canKick) {
                                        IconButton(onClick = { viewModel.removeMember(g.id, m.userId) }) {
                                            Icon(
                                                Icons.Rounded.DeleteOutline,
                                                contentDescription = "Remove member",
                                                tint = MaterialTheme.colorScheme.error,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                4 -> {
                    GuildBoardTab(guildId = guildId, viewModel = viewModel)
                }

                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (canManageRoles) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "Custom permission tiers",
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Button(
                                        shape = MaterialTheme.shapes.small,
                                        onClick = { showCreateTierDialog = true },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Text(" New Tier")
                                    }
                                }
                            }
                        }

                        items(g.tiers, key = { it.id }) { tier ->
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(parseTierColor(tier.color)),
                                            )
                                            Column {
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Text(tier.name, style = MaterialTheme.typography.titleSmall)
                                                    if (tier.isDefault) {
                                                        Surface(
                                                            shape = RoundedCornerShape(6.dp),
                                                            color = MaterialTheme.colorScheme.primaryContainer,
                                                        ) {
                                                            Text(
                                                                "Default",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.primary,
                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                            )
                                                        }
                                                    }
                                                }
                                                Text(
                                                    "Priority ${tier.position} • ${tier.memberCount} members",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                        if (canManageRoles) {
                                            Row {
                                                IconButton(onClick = { editingTier = tier }) {
                                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit tier", modifier = Modifier.size(18.dp))
                                                }
                                                if (!tier.isDefault) {
                                                    IconButton(onClick = { viewModel.deleteGuildTier(g.id, tier.id) }) {
                                                        Icon(
                                                            Icons.Rounded.DeleteOutline,
                                                            contentDescription = "Delete tier",
                                                            tint = MaterialTheme.colorScheme.error,
                                                            modifier = Modifier.size(18.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    tier.description?.takeIf { it.isNotBlank() }?.let {
                                        Text(
                                            it,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        if (tier.permissions.isEmpty()) {
                                            Text(
                                                "No extra permissions",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        } else {
                                            tier.permissions.forEach { key ->
                                                val label = permCatalog.find { it.key == key }?.label ?: key
                                                Surface(
                                                    shape = MaterialTheme.shapes.small,
                                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                ) {
                                                    Text(
                                                        label,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteGuildDialog && activeDetail != null) {
        AlertDialog(
            onDismissRequest = { showDeleteGuildDialog = false },
            title = { Text("Delete guild?") },
            text = {
                Text("Permanently delete \"${activeDetail.name}\", all members, custom tiers, and guild challenges?")
            },
            confirmButton = {
                Button(
                    shape = MaterialTheme.shapes.small,
                    onClick = {
                        showDeleteGuildDialog = false
                        viewModel.deleteGuild(activeDetail.id, onDeleted = onDeleted)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(shape = MaterialTheme.shapes.small, onClick = { showDeleteGuildDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    tierPickerMember?.let { member ->
        val tiers = activeDetail?.tiers.orEmpty()
        AlertDialog(
            onDismissRequest = { tierPickerMember = null },
            title = { Text("Assign role tier") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Choose a tier for ${member.username}:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    tiers.forEach { tier ->
                        val selected = member.tierId == tier.id
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    tierPickerMember = null
                                    viewModel.assignMemberTier(guildId, member.userId, tier.id)
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(parseTierColor(tier.color)),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tier.name, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Priority ${tier.position} • ${tier.permissions.size} permissions",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(shape = MaterialTheme.shapes.small, onClick = { tierPickerMember = null }) { Text("Close") }
            },
        )
    }

    if (showCreateTierDialog) {
        TierEditorDialog(
            title = "Create permission tier",
            initial = null,
            permCatalog = permCatalog,
            onDismiss = { showCreateTierDialog = false },
            onSave = { name, desc, color, position, isDefault, perms ->
                showCreateTierDialog = false
                viewModel.createGuildTier(guildId, name, desc, color, position, isDefault, perms)
            },
        )
    }

    editingTier?.let { existing ->
        TierEditorDialog(
            title = "Edit ${existing.name}",
            initial = existing,
            permCatalog = permCatalog,
            onDismiss = { editingTier = null },
            onSave = { name, desc, color, position, isDefault, perms ->
                editingTier = null
                viewModel.updateGuildTier(guildId, existing.id, name, desc, color, position, isDefault, perms)
            },
        )
    }
}

@Composable
private fun TierEditorDialog(
    title: String,
    initial: GuildRoleTierDto?,
    permCatalog: List<GuildPermissionMetaDto>,
    onDismiss: () -> Unit,
    onSave: (String, String?, String, Int, Boolean, List<String>) -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var description by remember { mutableStateOf(initial?.description ?: "") }
    var color by remember { mutableStateOf(initial?.color ?: "#14B8A6") }
    var positionText by remember { mutableStateOf((initial?.position ?: 25).toString()) }
    var isDefault by remember { mutableStateOf(initial?.isDefault ?: false) }
    val selectedPerms = remember {
        mutableStateListOf<String>().apply {
            addAll(initial?.permissions ?: listOf("INVITE_MEMBERS", "CREATE_COMPETITIONS"))
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Tier name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = positionText,
                    onValueChange = { positionText = it.filter(Char::isDigit) },
                    label = { Text("Priority (0–999)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Color", style = MaterialTheme.typography.labelMedium)
                    TIER_COLOR_OPTIONS.forEach { hex ->
                        val selected = color.equals(hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(parseTierColor(hex))
                                .border(
                                    width = if (selected) 2.dp else 0.dp,
                                    color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .clickable { color = hex },
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Default for new members", style = MaterialTheme.typography.bodySmall)
                    Switch(
                        checked = isDefault,
                        onCheckedChange = { isDefault = it },
                        enabled = !(initial?.isDefault ?: false),
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("Permissions", style = MaterialTheme.typography.labelMedium)
                permCatalog.forEach { perm ->
                    val checked = selectedPerms.contains(perm.key)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (checked) selectedPerms.remove(perm.key) else selectedPerms.add(perm.key)
                            }
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(perm.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            if (perm.description.isNotBlank()) {
                                Text(
                                    perm.description,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Switch(
                            checked = checked,
                            onCheckedChange = { on ->
                                if (on && !selectedPerms.contains(perm.key)) selectedPerms.add(perm.key)
                                else if (!on) selectedPerms.remove(perm.key)
                            },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }
        },
        confirmButton = {
            Button(
                shape = MaterialTheme.shapes.small,
                onClick = {
                    val pos = positionText.trim().toIntOrNull()?.coerceIn(0, 999) ?: 25
                    onSave(name.trim(), description.trim().ifBlank { null }, color, pos, isDefault, selectedPerms.toList())
                },
                enabled = name.trim().length >= 2,
            ) {
                Text(if (initial == null) "Create" else "Save")
            }
        },
        dismissButton = {
            TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) { Text("Cancel") }
        },
    )
}
