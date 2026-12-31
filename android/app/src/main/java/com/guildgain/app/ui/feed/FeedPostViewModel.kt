package com.guildgain.app.ui.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guildgain.app.core.network.dto.FeedPostDetailDto
import com.guildgain.app.core.network.dto.FeedPostDto
import com.guildgain.app.core.network.dto.PersonDto
import com.guildgain.app.core.network.toUserErrorMessage
import com.guildgain.app.data.repository.GuildGainRepository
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

    /** Why the last delete, like or comment did not go through. */
    private val _actionError = MutableStateFlow<String?>(null)
    val actionError: StateFlow<String?> = _actionError.asStateFlow()

    /** Everyone who liked the post, while that list is open. */
    private val _likers = MutableStateFlow<List<PersonDto>?>(null)
    val likers: StateFlow<List<PersonDto>?> = _likers.asStateFlow()

    private val _sending = MutableStateFlow(false)
    val sending: StateFlow<Boolean> = _sending.asStateFlow()

    private var deleting = false
    private var liking = false

    private val shown: FeedPostDetailDto? get() = _detail.value?.getOrNull()

    private fun change(edit: (FeedPostDetailDto) -> FeedPostDetailDto) {
        shown?.let { _detail.value = Result.success(edit(it)) }
    }

    private fun failed(cause: Throwable, message: String) {
        _actionError.value = cause.toUserErrorMessage(message)
    }

    fun load(postId: String) {
        viewModelScope.launch {
            _detail.value = null
            _detail.value = repository.getFeedPost(postId)
        }
    }

    fun delete(post: FeedPostDto, onDeleted: (String) -> Unit) {
        if (deleting) return
        deleting = true
        _actionError.value = null
        viewModelScope.launch {
            repository.deleteGuildPost(post.guild.id, post.id)
                .onSuccess { onDeleted(post.id) }
                .onFailure { failed(it, "Unable to delete the post") }
            deleting = false
        }
    }

    fun toggleLike() {
        val before = shown?.post ?: return
        if (liking) return
        liking = true
        _actionError.value = null
        change { it.copy(post = before.toggledLike()) }
        viewModelScope.launch {
            repository.setLike(before.id, !before.likedByMe)
                .onSuccess { likes -> change { it.copy(post = it.post.with(likes)) } }
                .onFailure { cause ->
                    change {
                        it.copy(
                            post = it.post.copy(likedByMe = before.likedByMe, likeCount = before.likeCount),
                        )
                    }
                    failed(cause, "Unable to save your like")
                }
            liking = false
        }
    }

    fun showLikers() {
        val postId = shown?.post?.id ?: return
        viewModelScope.launch {
            repository.getLikers(postId)
                .onSuccess { _likers.value = it.users }
                .onFailure { failed(it, "Unable to load likes") }
        }
    }

    fun hideLikers() {
        _likers.value = null
    }

    fun addComment(text: String, onSent: () -> Unit) {
        val postId = shown?.post?.id ?: return
        val trimmed = text.trim()
        if (trimmed.isEmpty() || _sending.value) return
        _sending.value = true
        _actionError.value = null
        viewModelScope.launch {
            repository.addComment(postId, trimmed)
                .onSuccess { comment ->
                    change {
                        it.copy(
                            post = it.post.copy(commentCount = it.post.commentCount + 1),
                            comments = it.comments + comment,
                        )
                    }
                    onSent()
                }
                .onFailure { failed(it, "Unable to send your comment") }
            _sending.value = false
        }
    }

    fun deleteComment(commentId: String) {
        val postId = shown?.post?.id ?: return
        _actionError.value = null
        viewModelScope.launch {
            repository.deleteComment(postId, commentId)
                .onSuccess {
                    change { detail ->
                        val left = detail.comments.filterNot { it.id == commentId }
                        val removed = detail.comments.size - left.size
                        detail.copy(
                            post = detail.post.copy(commentCount = detail.post.commentCount - removed),
                            comments = left,
                        )
                    }
                }
                .onFailure { failed(it, "Unable to delete the comment") }
        }
    }
}
