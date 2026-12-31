package com.guildgain.app.ui.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guildgain.app.core.network.dto.FeedPostDto
import com.guildgain.app.core.network.toUserErrorMessage
import com.guildgain.app.data.repository.GuildGainRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FeedUiState(
    val posts: List<FeedPostDto> = emptyList(),
    val hidden: Boolean = false,
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    val loadingMore: Boolean = false,
    val nextCursor: String? = null,
    val error: String? = null,
)

@HiltViewModel
class FeedViewModel @Inject constructor(
    private val repository: GuildGainRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(FeedUiState())
    val state: StateFlow<FeedUiState> = _state.asStateFlow()

    private var job: Job? = null
    private var olderFailed = false

    /** An older page was asked for while the newest one was loading. */
    private var olderWanted = false

    /** Pull to refresh: start again from the newest post. */
    fun refresh() = loadNewest(keepOlder = false, pulled = true)

    /** The feed came back into view: pick up new posts and keep the older ones already loaded. */
    fun update() = loadNewest(keepOlder = true, pulled = false)

    /** The member deleted their own post: drop it, even from older pages that are not reloaded. */
    fun remove(postId: String) {
        _state.update { it.copy(posts = it.posts.filterNot { post -> post.id == postId }) }
    }

    private val liking = mutableSetOf<String>()

    fun toggleLike(postId: String) {
        val before = _state.value.posts.find { it.id == postId } ?: return
        if (!liking.add(postId)) return
        edit(postId) { before.toggledLike() }
        viewModelScope.launch {
            repository.setLike(postId, !before.likedByMe)
                .onSuccess { likes -> edit(postId) { it.with(likes) } }
                .onFailure { edit(postId) { it.copy(likedByMe = before.likedByMe, likeCount = before.likeCount) } }
            liking.remove(postId)
        }
    }

    private fun edit(postId: String, change: (FeedPostDto) -> FeedPostDto) {
        _state.update { state ->
            state.copy(posts = state.posts.map { if (it.id == postId) change(it) else it })
        }
    }

    fun retry() {
        if (olderFailed) loadMore() else update()
    }

    fun loadMore() {
        val current = _state.value
        val cursor = current.nextCursor ?: return
        if (current.loadingMore) return
        if (job?.isActive == true) {
            olderWanted = true
            return
        }
        _state.value = current.copy(loadingMore = true, error = null)
        job = viewModelScope.launch {
            repository.getFeed(cursor)
                .onSuccess { page ->
                    olderFailed = false
                    _state.update { state ->
                        state.copy(
                            posts = (state.posts + page.posts).distinctBy { it.id },
                            nextCursor = page.nextCursor,
                            loadingMore = false,
                        )
                    }
                }
                .onFailure { cause ->
                    olderFailed = true
                    _state.update {
                        it.copy(loadingMore = false, error = cause.toUserErrorMessage("Unable to load older posts"))
                    }
                }
        }
    }

    private fun loadNewest(keepOlder: Boolean, pulled: Boolean) {
        // A newer request replaces whatever was in flight.
        if (_state.value.loadingMore) olderWanted = true
        job?.cancel()
        _state.update {
            it.copy(loading = it.posts.isEmpty(), refreshing = pulled, loadingMore = false, error = null)
        }
        job = viewModelScope.launch {
            repository.getFeed(null)
                .onSuccess { page ->
                    olderFailed = false
                    val shown = _state.value
                    // Older posts stay only when the new page reaches them, so there is never a gap.
                    val seam = shown.posts.indexOfFirst { it.id == page.posts.lastOrNull()?.id }
                    val older = if (keepOlder && page.nextCursor != null && seam >= 0) {
                        shown.posts.drop(seam + 1)
                    } else {
                        emptyList()
                    }
                    _state.value = FeedUiState(
                        posts = page.posts + older,
                        hidden = page.hidden,
                        nextCursor = if (older.isEmpty()) page.nextCursor else shown.nextCursor,
                    )
                    if (olderWanted) {
                        olderWanted = false
                        job = null
                        loadMore()
                    }
                }
                .onFailure { cause ->
                    olderFailed = false
                    olderWanted = false
                    _state.update {
                        it.copy(loading = false, refreshing = false, error = cause.toUserErrorMessage("Unable to load the feed"))
                    }
                }
        }
    }
}
