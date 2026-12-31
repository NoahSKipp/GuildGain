package com.guildgain.app.ui.guilds

import com.guildgain.app.ui.components.cardBorder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.guildgain.app.core.network.dto.GuildPostDto
import com.guildgain.app.ui.components.GuildAvatar
import com.guildgain.app.ui.components.resolveAvatarUrl

@Composable
fun GuildBoardTab(
    guildId: String,
    viewModel: GuildsViewModel,
) {
    val posts by viewModel.posts.collectAsState()
    val boardHidden by viewModel.boardHidden.collectAsState()
    val isPosting by viewModel.isPosting.collectAsState()
    var text by remember { mutableStateOf("") }
    var imageUri by remember { mutableStateOf<Uri?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) imageUri = uri
    }

    LaunchedEffect(guildId) { viewModel.loadPosts(guildId) }

    if (boardHidden) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Guild board is hidden", style = MaterialTheme.typography.titleMedium)
            Text(
                "You turned the board off in Settings → Guild board. Turn it back on to see posts and progress photos.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(
                border = cardBorder(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it.take(1000) },
                        label = { Text("Share an update with your guild") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 80.dp),
                    )
                    imageUri?.let {
                        AsyncImage(
                            model = it,
                            contentDescription = "Selected photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp)
                                .clip(MaterialTheme.shapes.medium),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { picker.launch("image/*") }, shape = MaterialTheme.shapes.small) {
                            Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(if (imageUri == null) " Add photo" else " Change photo")
                        }
                        Button(
                            onClick = {
                                viewModel.createPost(guildId, text, imageUri)
                                text = ""
                                imageUri = null
                            },
                            enabled = !isPosting && (text.isNotBlank() || imageUri != null),
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Text(if (isPosting) "Posting…" else "Post")
                        }
                    }
                }
            }
        }

        if (posts.isEmpty()) {
            item {
                Text(
                    "No posts yet. Share a progress photo or a note.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        items(posts, key = { it.id }) { post ->
            GuildPostCard(
                post = post,
                onToggleVisible = { viewModel.setPostVisible(guildId, post.id, !post.isVisible) },
                onDelete = { viewModel.deletePost(guildId, post.id) },
            )
        }
    }
}

@Composable
private fun GuildPostCard(
    post: GuildPostDto,
    onToggleVisible: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        border = cardBorder(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GuildAvatar(name = post.author.username, avatarUrl = post.author.avatarUrl, size = 36.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        post.author.username,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                        post.createdAt.take(10),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (post.isMine) {
                    IconButton(onClick = onToggleVisible) {
                        Icon(
                            imageVector = if (post.isVisible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                            contentDescription = if (post.isVisible) "Hide from guild" else "Show to guild",
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete post")
                    }
                }
            }
            if (!post.isVisible) {
                Text(
                    "Hidden — only you can see this",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            post.text?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            post.imageUrl?.let {
                AsyncImage(
                    model = resolveAvatarUrl(it),
                    contentDescription = "Post photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .clip(MaterialTheme.shapes.medium),
                )
            }
        }
    }
}
