package com.guildgain.app.ui.guilds

import android.content.Intent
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
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.guildgain.app.core.theme.AmberXp
import com.guildgain.app.ui.components.GuildAvatar
import com.guildgain.app.ui.components.XpPill

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuildDetailScreen(
    guildId: String,
    viewModel: GuildsViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val detail by viewModel.guildDetail.collectAsState()
    val leaderboard by viewModel.leaderboard.collectAsState()
    val feed by viewModel.feed.collectAsState()
    var tabIndex by remember { mutableIntStateOf(0) }
    var scope by remember { mutableStateOf("all_time") }

    LaunchedEffect(guildId) {
        viewModel.loadGuildDetail(guildId, scope)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(detail?.name ?: "Guild") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    detail?.let { g ->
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
                },
            )
        },
    ) { innerPadding ->
        val g = detail ?: return@Scaffold
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Card(
                shape = RoundedCornerShape(20.dp),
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
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            "Invite: ${g.inviteCode}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (g.myRole == "OWNER" || g.myRole == "ADMIN") {
                        IconButton(onClick = { viewModel.rotateInviteCode(g.id) }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Rotate code")
                        }
                    }
                }
            }

            TabRow(selectedTabIndex = tabIndex) {
                Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Leaderboard") })
                Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Feed") })
                Tab(selected = tabIndex == 2, onClick = { tabIndex = 2 }, text = { Text("Members") })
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
                                shape = RoundedCornerShape(16.dp),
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
                                        text = "#${entry.rank}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (entry.rank == 1) AmberXp else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    GuildAvatar(name = entry.displayName, avatarUrl = entry.avatarUrl, size = 40.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(entry.displayName, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "Lvl ${entry.level} • ${entry.role}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (scope == "streaks") {
                                        Text("${entry.score}d", style = MaterialTheme.typography.titleMedium, color = AmberXp)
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
                                shape = RoundedCornerShape(16.dp),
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

                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(g.members, key = { it.userId }) { m ->
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    GuildAvatar(name = m.displayName, avatarUrl = m.avatarUrl, size = 40.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(m.displayName, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "@${m.username} • ${m.role}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (g.myRole == "OWNER" && m.role != "OWNER") {
                                        val nextRole = if (m.role == "ADMIN") "MEMBER" else "ADMIN"
                                        TextButton(onClick = { viewModel.updateMemberRole(g.id, m.userId, nextRole) }) {
                                            Text(if (nextRole == "ADMIN") "Make Admin" else "Demote")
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
