package com.guildgain.app.ui.guilds

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.guildgain.app.ui.components.EmptyStateCard

@Composable
fun GuildDiscoverTab(
    viewModel: GuildsViewModel,
    onOpenGuild: (String) -> Unit,
) {
    val guilds by viewModel.discover.collectAsState()
    var query by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { viewModel.loadDiscover() }
    LaunchedEffect(query) {
        if (query.isNotBlank()) {
            kotlinx.coroutines.delay(300)
            viewModel.loadDiscover(query)
        } else {
            viewModel.loadDiscover()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    ) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search public guilds") },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (guilds.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No public guilds to join",
                    subtitle = "Create one, or use an invite code to join a private guild.",
                )
            }
        }
        items(guilds, key = { it.id }) { g ->
            GuildListRow(g.name, g.avatarUrl, guildLine(g.memberCount, g.activeCompetitionsCount), avatarSize = 52.dp) {
                Button(shape = MaterialTheme.shapes.small, onClick = { viewModel.joinPublicGuild(g.id, onOpenGuild) }) { Text("Join") }
            }
        }
        item {
            Text(
                "Private guilds need an invite code. Use Join.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}
