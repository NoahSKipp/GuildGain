package com.guildgain.app.ui.guilds

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guildgain.app.core.network.dto.FriendsListResponseDto
import com.guildgain.app.core.network.dto.GuildDetailDto
import com.guildgain.app.core.network.dto.GuildEventDto
import com.guildgain.app.core.network.dto.GuildLeaderboardEntryDto
import com.guildgain.app.core.network.dto.GuildPostDto
import com.guildgain.app.core.network.dto.GuildSummaryDto
import com.guildgain.app.core.network.dto.UserDto
import com.guildgain.app.core.network.toUserErrorMessage
import com.guildgain.app.data.repository.GuildGainRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val TYPING_PAUSE_MS = 250L

@HiltViewModel
class GuildsViewModel @Inject constructor(
    private val repository: GuildGainRepository,
) : ViewModel() {

    private val _guilds = MutableStateFlow<List<GuildSummaryDto>>(emptyList())
    val guilds: StateFlow<List<GuildSummaryDto>> = _guilds.asStateFlow()

    private val _friends = MutableStateFlow(FriendsListResponseDto())
    val friends: StateFlow<FriendsListResponseDto> = _friends.asStateFlow()

    private val _searchResults = MutableStateFlow<List<UserDto>>(emptyList())
    val searchResults: StateFlow<List<UserDto>> = _searchResults.asStateFlow()

    private val _guildDetail = MutableStateFlow<GuildDetailDto?>(null)
    val guildDetail: StateFlow<GuildDetailDto?> = _guildDetail.asStateFlow()

    private val _leaderboard = MutableStateFlow<List<GuildLeaderboardEntryDto>>(emptyList())
    val leaderboard: StateFlow<List<GuildLeaderboardEntryDto>> = _leaderboard.asStateFlow()

    private val _feed = MutableStateFlow<List<GuildEventDto>>(emptyList())
    val feed: StateFlow<List<GuildEventDto>> = _feed.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    /** False until the guild list has been asked for, so the screen doesn't call it empty. */
    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    /** The screen asks when it opens: nothing loads for a tab nobody has visited. */
    fun refreshAll() {
        viewModelScope.launch {
            repository.refreshGuilds().onSuccess { _guilds.value = it }
            _loaded.value = true
        }
        viewModelScope.launch { repository.getFriends().onSuccess { _friends.value = it } }
    }

    fun createGuild(
        name: String,
        description: String?,
        avatarUri: Uri?,
        isPublic: Boolean = true,
        onCreated: ((String) -> Unit)? = null,
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            try {
                repository.createGuild(name.trim(), description?.trim()?.ifBlank { null }, avatarUri, isPublic)
                    .onSuccess {
                        _message.value = "Created ${it.name}!"
                        refreshAll()
                        onCreated?.invoke(it.id)
                    }
                    .onFailure { _message.value = it.toUserErrorMessage("Failed to create guild") }
            } finally {
                _isSubmitting.value = false
            }
        }
    }

    fun joinGuild(inviteCode: String, onJoined: ((String) -> Unit)? = null) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            try {
                repository.joinGuild(inviteCode)
                    .onSuccess { guildId ->
                        _message.value = "Joined guild!"
                        refreshAll()
                        onJoined?.invoke(guildId)
                    }
                    .onFailure { _message.value = it.toUserErrorMessage("Invalid invite code") }
            } finally {
                _isSubmitting.value = false
            }
        }
    }

    private var searchJob: Job? = null

    /** Called on every letter typed: waits for a pause, and only the last search counts. */
    fun searchUsers(query: String) {
        searchJob?.cancel()
        if (query.trim().length < 2) {
            _searchResults.value = emptyList()
            return
        }
        searchJob = viewModelScope.launch {
            delay(TYPING_PAUSE_MS)
            repository.searchUsers(query.trim()).onSuccess { _searchResults.value = it }
        }
    }

    // ---- Discover public guilds ----
    private val _discover = MutableStateFlow<List<com.guildgain.app.core.network.dto.DiscoverGuildDto>>(emptyList())
    val discover: StateFlow<List<com.guildgain.app.core.network.dto.DiscoverGuildDto>> = _discover.asStateFlow()

    private var discoverJob: Job? = null

    fun loadDiscover(query: String? = null) {
        discoverJob?.cancel()
        discoverJob = viewModelScope.launch {
            repository.discoverGuilds(query)
                .onSuccess { _discover.value = it }
                .onFailure { _message.value = it.toUserErrorMessage("Unable to load public guilds") }
        }
    }

    fun joinPublicGuild(guildId: String, onJoined: (String) -> Unit) {
        viewModelScope.launch {
            repository.joinPublicGuild(guildId)
                .onSuccess {
                    _message.value = "Joined guild!"
                    loadDiscover()
                    refreshAll()
                    onJoined(it)
                }
                .onFailure { _message.value = it.toUserErrorMessage("Unable to join guild") }
        }
    }

    fun setGuildPublic(guildId: String, isPublic: Boolean) {
        viewModelScope.launch {
            repository.setGuildPublic(guildId, isPublic)
                .onSuccess {
                    _message.value = if (isPublic) "Guild is now open to everyone" else "Guild is now invite-only"
                    loadGuildDetail(guildId)
                }
                .onFailure { _message.value = it.toUserErrorMessage("Unable to update guild") }
        }
    }

    fun sendFriendRequest(username: String) {
        viewModelScope.launch {
            repository.sendFriendRequest(username)
                .onSuccess {
                    _message.value = "Friend request sent to $username"
                    _searchResults.value = emptyList()
                    refreshAll()
                }
                .onFailure { _message.value = it.toUserErrorMessage("Failed to send request") }
        }
    }

    fun cancelFriendRequest(userId: String) {
        viewModelScope.launch {
            repository.cancelFriendRequest(userId)
                .onSuccess {
                    _message.value = "Request cancelled"
                    refreshAll()
                }
                .onFailure { _message.value = it.toUserErrorMessage("Unable to cancel request") }
        }
    }

    fun acceptFriend(requesterId: String) {
        viewModelScope.launch {
            repository.acceptFriend(requesterId)
                .onSuccess {
                    _message.value = "Friend added"
                    refreshAll()
                }
                .onFailure { _message.value = it.toUserErrorMessage("Unable to accept request") }
        }
    }

    fun declineFriend(requesterId: String) {
        viewModelScope.launch {
            repository.declineFriend(requesterId).onSuccess {
                _message.value = "Request declined"
                refreshAll()
            }
        }
    }

    // ---- Activity board ----
    private val _posts = MutableStateFlow<List<GuildPostDto>>(emptyList())
    val posts: StateFlow<List<GuildPostDto>> = _posts.asStateFlow()

    private val _boardHidden = MutableStateFlow(false)
    val boardHidden: StateFlow<Boolean> = _boardHidden.asStateFlow()

    private val _isPosting = MutableStateFlow(false)
    val isPosting: StateFlow<Boolean> = _isPosting.asStateFlow()

    fun loadPosts(guildId: String) {
        viewModelScope.launch {
            repository.getGuildPosts(guildId).onSuccess {
                if (guildId != openGuildId) return@onSuccess
                _posts.value = it.posts
                _boardHidden.value = it.boardHidden
            }.onFailure { _message.value = it.toUserErrorMessage("Unable to load the board") }
        }
    }

    fun createPost(guildId: String, text: String, imageUri: Uri?) {
        if (_isPosting.value) return
        viewModelScope.launch {
            _isPosting.value = true
            var imageUrl: String? = null
            if (imageUri != null) {
                val uploaded = repository.uploadPhoto(imageUri)
                uploaded.onSuccess { imageUrl = it }
                if (uploaded.isFailure) {
                    _message.value = (uploaded.exceptionOrNull() ?: IllegalStateException("Upload failed")).toUserErrorMessage("Unable to upload photo")
                    _isPosting.value = false
                    return@launch
                }
            }
            repository.createGuildPost(guildId, text.trim().ifBlank { null }, imageUrl)
                .onSuccess { loadPosts(guildId) }
                .onFailure { _message.value = it.toUserErrorMessage("Unable to post") }
            _isPosting.value = false
        }
    }

    fun setPostVisible(guildId: String, postId: String, visible: Boolean) {
        viewModelScope.launch {
            repository.setGuildPostVisible(guildId, postId, visible)
                .onSuccess {
                    _message.value = if (visible) "Post is visible to the guild" else "Post hidden from the guild"
                    loadPosts(guildId)
                }
                .onFailure { _message.value = it.toUserErrorMessage("Unable to update post") }
        }
    }

    fun deletePost(guildId: String, postId: String) {
        viewModelScope.launch {
            repository.deleteGuildPost(guildId, postId)
                .onSuccess { loadPosts(guildId) }
                .onFailure { _message.value = it.toUserErrorMessage("Unable to delete post") }
        }
    }

    private var openGuildId: String? = null
    private var leaderboardScope = "all_time"

    /** Shows a guild's page. The previous guild's lists go first, so they never show under this name. */
    fun openGuild(guildId: String, scope: String) {
        if (openGuildId != guildId) {
            openGuildId = guildId
            _leaderboard.value = emptyList()
            _feed.value = emptyList()
            _posts.value = emptyList()
            _boardHidden.value = false
        }
        leaderboardScope = scope
        loadGuildDetail(guildId)
    }

    /** Reloads the open guild, keeping the leaderboard the member picked. */
    private fun loadGuildDetail(guildId: String) {
        if (guildId != openGuildId) return
        viewModelScope.launch {
            repository.getGuildDetail(guildId).onSuccess { if (guildId == openGuildId) _guildDetail.value = it }
        }
        viewModelScope.launch {
            repository.getGuildFeed(guildId).onSuccess { if (guildId == openGuildId) _feed.value = it }
        }
        loadLeaderboard(guildId, leaderboardScope)
    }

    fun loadLeaderboard(guildId: String, scope: String) {
        leaderboardScope = scope
        viewModelScope.launch {
            repository.getGuildLeaderboard(guildId, scope).onSuccess {
                if (guildId == openGuildId && scope == leaderboardScope) _leaderboard.value = it
            }
        }
    }

    fun rotateInviteCode(guildId: String) {
        viewModelScope.launch {
            repository.rotateInviteCode(guildId)
                .onSuccess {
                    _message.value = "New invite code: $it"
                    loadGuildDetail(guildId)
                }
                .onFailure { _message.value = it.toUserErrorMessage("Unable to rotate code") }
        }
    }

    fun updateMemberRole(guildId: String, userId: String, role: String) {
        viewModelScope.launch {
            repository.updateMemberRole(guildId, userId, role)
                .onSuccess { loadGuildDetail(guildId) }
                .onFailure { _message.value = it.toUserErrorMessage("Failed to update role") }
        }
    }

    fun assignMemberTier(guildId: String, userId: String, tierId: String) {
        viewModelScope.launch {
            repository.assignMemberTier(guildId, userId, tierId)
                .onSuccess {
                    _message.value = "Member role updated"
                    loadGuildDetail(guildId)
                }
                .onFailure { _message.value = it.toUserErrorMessage("Failed to update member tier") }
        }
    }

    fun deleteGuild(guildId: String, onDeleted: () -> Unit) {
        viewModelScope.launch {
            repository.deleteGuild(guildId)
                .onSuccess {
                    if (_guildDetail.value?.id == guildId) {
                        _guildDetail.value = null
                    }
                    _message.value = "Guild deleted"
                    refreshAll()
                    onDeleted()
                }
                .onFailure { _message.value = it.toUserErrorMessage("Failed to delete guild") }
        }
    }

    fun createGuildTier(
        guildId: String,
        name: String,
        description: String?,
        color: String?,
        position: Int,
        isDefault: Boolean,
        permissions: List<String>,
        onDone: () -> Unit = {},
    ) {
        viewModelScope.launch {
            repository.createGuildTier(guildId, name, description, color, position, isDefault, permissions)
                .onSuccess {
                    _message.value = "Created tier ${it.name}"
                    loadGuildDetail(guildId)
                    onDone()
                }
                .onFailure { _message.value = it.toUserErrorMessage("Failed to create tier") }
        }
    }

    fun updateGuildTier(
        guildId: String,
        tierId: String,
        name: String?,
        description: String?,
        color: String?,
        position: Int?,
        isDefault: Boolean?,
        permissions: List<String>?,
        onDone: () -> Unit = {},
    ) {
        viewModelScope.launch {
            repository.updateGuildTier(guildId, tierId, name, description, color, position, isDefault, permissions)
                .onSuccess {
                    _message.value = "Updated tier ${it.name}"
                    loadGuildDetail(guildId)
                    onDone()
                }
                .onFailure { _message.value = it.toUserErrorMessage("Failed to update tier") }
        }
    }

    fun deleteGuildTier(guildId: String, tierId: String) {
        viewModelScope.launch {
            repository.deleteGuildTier(guildId, tierId)
                .onSuccess {
                    _message.value = "Tier deleted"
                    loadGuildDetail(guildId)
                }
                .onFailure { _message.value = it.toUserErrorMessage("Failed to delete tier") }
        }
    }

    fun removeMember(guildId: String, userId: String) {
        viewModelScope.launch {
            repository.removeGuildMember(guildId, userId)
                .onSuccess {
                    _message.value = "Member removed"
                    refreshAll()
                    loadGuildDetail(guildId)
                }
                .onFailure { _message.value = it.toUserErrorMessage("Failed to remove member") }
        }
    }

    fun clearMessage() {
        _message.value = null
    }
}
