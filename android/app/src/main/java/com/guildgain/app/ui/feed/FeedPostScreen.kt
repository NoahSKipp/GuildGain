package com.guildgain.app.ui.feed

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

@HiltViewModel
class FeedPostViewModel @Inject constructor(
    private val repository: GuildGainRepository,
) : ViewModel() {

    private val _detail = MutableStateFlow<Result<FeedPostDetailDto>?>(null)
    val detail: StateFlow<Result<FeedPostDetailDto>?> = _detail.asStateFlow()

    private val _deleteError = MutableStateFlow<String?>(null)
    val deleteError: StateFlow<String?> = _deleteError.asStateFlow()

    private var deleting = false

    fun delete(post: FeedPostDto, onDeleted: (String) -> Unit) {
        if (deleting) return
        deleting = true
        _deleteError.value = null
        viewModelScope.launch {
            repository.deleteGuildPost(post.guild.id, post.id)
                .onSuccess { onDeleted(post.id) }
                .onFailure { _deleteError.value = it.toUserErrorMessage("Unable to delete the post") }
            deleting = false
        }
    }

    fun load(postId: String) {
        viewModelScope.launch {
            _detail.value = null
            _detail.value = repository.getFeedPost(postId)
        }
    }
}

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
    val deleteError by viewModel.deleteError.collectAsState()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val mine = result?.getOrNull()?.post?.takeIf { it.author.id == currentUserId }

    if (confirmDelete && mine != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this post?") },
            text = { Text("It is removed from your guild's feed. Your logged sessions stay.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.delete(mine, onDeleted)
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }

    Scaffold(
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
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    deleteError?.let { message ->
                        item { Text(message, color = MaterialTheme.colorScheme.error) }
                    }
                    item { FeedPostBody(detail.post, unitSystem) }
                    item {
                        Text("Sessions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    itemsIndexed(detail.sessions, key = { _, it -> it.id }) { index, session ->
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
