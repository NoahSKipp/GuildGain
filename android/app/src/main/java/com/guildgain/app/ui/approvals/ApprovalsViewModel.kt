package com.guildgain.app.ui.approvals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guildgain.app.core.network.dto.LogRequestDto
import com.guildgain.app.core.network.dto.ManualActivityRequestDto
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

data class ApprovalsUiState(
    val requests: List<LogRequestDto> = emptyList(),
    val loaded: Boolean = false,
    /** Why the list could not be loaded. */
    val error: String? = null,
    /** Requests with a change on its way, which take no further taps. */
    val busy: Set<String> = emptySet(),
    val sending: Boolean = false,
    /** Why the last entry did not go out; shown on the form, which is still up. */
    val sendError: String? = null,
    val message: String? = null,
)

/** Late entries across my guilds: mine, and the ones I am asked about. */
@HiltViewModel
class ApprovalsViewModel @Inject constructor(
    private val repository: GuildGainRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ApprovalsUiState())
    val state: StateFlow<ApprovalsUiState> = _state.asStateFlow()

    private var loading: Job? = null

    fun refresh() {
        loading?.cancel()
        loading = viewModelScope.launch {
            repository.getLogRequests()
                .onSuccess { list -> _state.update { it.copy(requests = list, loaded = true, error = null) } }
                .onFailure { e -> _state.update { it.copy(error = e.toUserErrorMessage("Couldn't load approvals.")) } }
        }
    }

    /** Ticks [approve]; tapping the ticked answer again takes the vote back. */
    fun vote(requestId: String, approve: Boolean) {
        val request = _state.value.requests.find { it.id == requestId } ?: return
        if (!request.canVote) return
        val choice = approve.takeIf { it != request.myVote }
        change(requestId, "Couldn't save your vote.") {
            repository.voteOnLogRequest(requestId, choice).map { updated ->
                _state.update { state -> state.copy(requests = state.requests.map { if (it.id == requestId) updated else it }) }
            }
        }
    }

    fun withdraw(requestId: String) {
        change(requestId, "Couldn't withdraw that.") {
            repository.withdrawLogRequest(requestId).map {
                _state.update { state ->
                    state.copy(requests = state.requests.filter { it.id != requestId }, message = "Withdrawn")
                }
            }
        }
    }

    /** Asks the guild to let an entry count for yesterday. [onSent] hears whether it counted at once. */
    fun send(request: ManualActivityRequestDto, onSent: (LogRequestDto) -> Unit = {}) {
        if (_state.value.sending) return
        _state.update { it.copy(sending = true, sendError = null) }
        viewModelScope.launch {
            repository.sendLogRequest(request)
                .onSuccess { sent ->
                    // A list fetched before this went out would not have it.
                    loading?.cancel()
                    _state.update {
                        it.copy(
                            requests = listOf(sent) + it.requests,
                            sending = false,
                            message = if (sent.pending) "Sent to your guild for approval" else "Added to yesterday",
                        )
                    }
                    onSent(sent)
                }
                .onFailure { e ->
                    _state.update { it.copy(sending = false, sendError = e.toUserErrorMessage("Couldn't send that.")) }
                }
        }
    }

    fun clearSendError() = _state.update { it.copy(sendError = null) }

    fun clearMessage() = _state.update { it.copy(message = null) }

    /** On sign out: the next account must not see this one's list. */
    fun clear() {
        loading?.cancel()
        _state.value = ApprovalsUiState()
    }

    private fun change(requestId: String, failed: String, call: suspend () -> Result<Unit>) {
        if (requestId in _state.value.busy) return
        loading?.cancel()
        _state.update { it.copy(busy = it.busy + requestId) }
        viewModelScope.launch {
            call().onFailure { e ->
                _state.update { it.copy(message = e.toUserErrorMessage(failed)) }
                // Voting may have closed, or the request been withdrawn.
                refresh()
            }
            _state.update { it.copy(busy = it.busy - requestId) }
        }
    }
}
