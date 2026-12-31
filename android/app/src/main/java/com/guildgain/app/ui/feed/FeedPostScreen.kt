package com.guildgain.app.ui.feed

import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.guildgain.app.ui.components.GuildAvatar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guildgain.app.core.network.dto.FeedPostDetailDto
import com.guildgain.app.core.network.dto.FeedPostDto
import com.guildgain.app.core.network.toUserErrorMessage
import com.guildgain.app.core.prefs.UnitSystem
import com.guildgain.app.data.repository.GuildGainRepository
import com.guildgain.app.ui.components.EmptyStateCard
import com.guildgain.app.ui.components.formatMetricValue
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedPostScreen(
    postId: String,
    onBack: () -> Unit,
    onDeleted: (String) -> Unit,
    currentUserId: String?,
    unitSystem: UnitSystem = UnitSystem.METRIC,
    viewModel: FeedPostViewModel = hiltViewModel(),
) {
    val result by viewModel.detail.collectAsState()
    LaunchedEffect(postId) { viewModel.load(postId) }
    val actionError by viewModel.actionError.collectAsState()
    val likers by viewModel.likers.collectAsState()
    val sending by viewModel.sending.collectAsState()
    var draft by rememberSaveable { mutableStateOf("") }
    var commentToDelete by rememberSaveable { mutableStateOf<String?>(null) }
    val composer = remember { FocusRequester() }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val mine = result?.getOrNull()?.post?.takeIf { it.author.id == currentUserId }

    if (confirmDelete && mine != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this post?") },
            text = { Text("It is removed from your guild's feed. Your logged sessions stay.") },
            confirmButton = {
                TextButton(shape = MaterialTheme.shapes.small, onClick = {
                    confirmDelete = false
                    viewModel.delete(mine, onDeleted)
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }

    likers?.let { people ->
        AlertDialog(
            onDismissRequest = viewModel::hideLikers,
            title = { Text("Likes") },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(people, key = { it.id }) { person ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GuildAvatar(name = person.username, avatarUrl = person.avatarUrl, size = 32.dp)
                            Text(person.username)
                        }
                    }
                }
            },
            confirmButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = viewModel::hideLikers) { Text("Close") } },
        )
    }

    commentToDelete?.let { id ->
        AlertDialog(
            onDismissRequest = { commentToDelete = null },
            title = { Text("Delete this comment?") },
            confirmButton = {
                TextButton(shape = MaterialTheme.shapes.small, onClick = {
                    commentToDelete = null
                    viewModel.deleteComment(id)
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = { commentToDelete = null }) { Text("Cancel") } },
        )
    }

    Scaffold(
        bottomBar = {
            if (result?.isSuccess == true) {
                Column(Modifier.navigationBarsPadding().imePadding().padding(horizontal = 18.dp, vertical = 8.dp)) {
                    actionError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { draft = it.take(500) },
                            placeholder = { Text("Add a comment") },
                            maxLines = 4,
                            modifier = Modifier.weight(1f).focusRequester(composer),
                        )
                        IconButton(
                            onClick = { viewModel.addComment(draft) { draft = "" } },
                            enabled = draft.isNotBlank() && !sending,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send comment")
                        }
                    }
                }
            }
        },
        topBar = {
            TopAppBar(
                title = { Text("Post") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (mine != null) {
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete post")
                        }
                    }
                },
            )
        },
    ) { padding ->
        val detail = result?.getOrNull()
        val failure = result?.exceptionOrNull()
        when {
            detail != null -> {
                val unitLabel = detail.post.competition.unitLabel.takeIf { detail.post.totals.size == 1 }
                // The graphic and photo run edge to edge; everything else is inset.
                val inset = Modifier.padding(horizontal = 16.dp)
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item { FeedPostBody(detail.post, unitSystem) }
                    item {
                        LikesAndComments(
                            detail.post,
                            onToggleLike = viewModel::toggleLike,
                            onShowLikers = viewModel::showLikers,
                            onComments = { composer.requestFocus() },
                            modifier = inset,
                        )
                    }
                    item {
                        Text("Sessions", inset, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    itemsIndexed(detail.sessions, key = { _, it -> it.id }) { index, session ->
                        Column(inset, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    "#${index + 1} · ${formatClock(session.recordedAt)}",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(formatMetricValue(session.value, session.metricType, unitLabel, unitSystem))
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        }
                    }
                    item {
                        Text("Comments", inset, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    if (detail.comments.isEmpty()) {
                        item { Text("No comments yet", inset, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    items(detail.comments, key = { it.id }) { comment ->
                        Row(inset, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GuildAvatar(
                                name = comment.author.username,
                                avatarUrl = comment.author.avatarUrl,
                                size = 32.dp,
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "${comment.author.username} · ${formatClock(comment.createdAt)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(comment.text, style = MaterialTheme.typography.bodyMedium)
                            }
                            if (comment.canDelete) {
                                IconButton(onClick = { commentToDelete = comment.id }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Delete comment")
                                }
                            }
                        }
                    }
                }
            }
            failure != null -> Box(Modifier.padding(padding).padding(18.dp)) {
                EmptyStateCard(
                    title = "Couldn't open this post",
                    subtitle = failure.toUserErrorMessage("Try again"),
                    actionLabel = "Retry",
                    onAction = { viewModel.load(postId) },
                )
            }
            else -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
    }
}
