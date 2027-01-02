package com.guildgain.app.ui.recap

import androidx.lifecycle.ViewModel
import com.guildgain.app.core.network.dto.DayStatusDto
import com.guildgain.app.core.network.dto.RecapChallengeDto
import androidx.lifecycle.viewModelScope
import com.guildgain.app.core.network.dto.DayWindowDto
import com.guildgain.app.core.network.dto.PersonDto
import com.guildgain.app.core.network.dto.RecapDto
import com.guildgain.app.core.network.dto.RoastDto
import com.guildgain.app.core.network.toUserErrorMessage
import com.guildgain.app.core.prefs.AppSettingsStore
import com.guildgain.app.core.prefs.UnitSystem
import com.guildgain.app.data.repository.GuildGainRepository
import com.guildgain.app.ui.feed.dayWindow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RecapUiState(
    val visible: Boolean = false,
    val recaps: List<RecapDto> = emptyList(),
    val page: Int = 0,
    /** The day being shown; roasts are sent for this same day. */
    val window: DayWindowDto? = null,
    /** Only yesterday can be roasted. */
    val isYesterday: Boolean = true,
    val myUserId: String? = null,
    val unitSystem: UnitSystem = UnitSystem.METRIC,
    /** Who the roast sheet is open for. */
    val roasting: PersonDto? = null,
    val sending: Boolean = false,
    val error: String? = null,
    /** Asked about before the recap shows: what yesterday left unfinished. */
    val due: List<DueItem> = emptyList(),
    val unposted: List<UnpostedItem> = emptyList(),
    val logging: Boolean = false,
)

/** A challenge whose yesterday can still be finished and posted. */
data class UnpostedItem(val challenge: RecapChallengeDto, val status: DayStatusDto)

@HiltViewModel
class RecapViewModel @Inject constructor(
    private val repository: GuildGainRepository,
    private val settingsStore: AppSettingsStore,
) : ViewModel() {

    private val _state = MutableStateFlow(RecapUiState())
    val state: StateFlow<RecapUiState> = _state.asStateFlow()

    /** Set while the pop-up of the day is up, so closing it counts as seen. */
    private var markOnDismiss: Pair<String, String>? = null

    /** The first open of the day. Anything that cannot load waits for the next open. */
    fun openIfDue() {
        viewModelScope.launch {
            val settings = settingsStore.settings.value
            if (!settings.dailyRecap || _state.value.visible) return@launch
            val userId = repository.getMyUserId().getOrElse { return@launch }
            val today = dayWindow().localDate
            if (!shouldShowRecap(true, settingsStore.recapLastShown(userId), today)) return@launch

            val window = yesterdayWindow()
            val guildIds = repository.getGuildIds().getOrElse { return@launch }
            val loaded = coroutineScope {
                guildIds.map { async { repository.getRecap(it, window) } }.awaitAll()
            }
            if (loaded.any { it.isFailure }) return@launch
            val recaps = worthShowing(loaded.map { it.getOrThrow() })
            // Something the user asked for meanwhile wins over the pop-up.
            if (recaps.isEmpty() || _state.value.visible) return@launch
            // One already waiting on the guild is not asked about again. An older server has none.
            val waiting = repository.getLogRequests().getOrDefault(emptyList())
                .filter { it.mine && it.pending && it.localDate == window.localDate }
                .map { it.competitionId }
                .toSet()
            val due = coroutineScope {
                dueItems(recaps, userId).filter { it.challenge.id !in waiting }.map { item ->
                    async {
                        val policy = repository.getCompetitionDetail(item.challenge.id).getOrNull()?.photoPolicy
                        item.copy(needsPhoto = policy != null && policy != "NONE")
                    }
                }.awaitAll()
            }
            val unposted = unpostedItems(recaps, window, userId)
            if (_state.value.visible) return@launch
            markOnDismiss = userId to today
            _state.value = RecapUiState(
                visible = true,
                recaps = recaps,
                window = window,
                myUserId = userId,
                unitSystem = settings.unitSystem,
                due = due,
                unposted = unposted,
            )
        }
    }

    /**
     * Sends what was ticked to the guild for approval, then shows the recap. Each one leaves the
     * list once sent, so trying again after a failure cannot send it twice.
     */
    fun checkOff(ticked: Map<String, CheckEntry>) {
        val current = _state.value
        val window = current.window ?: return
        if (current.logging) return
        val requests = current.due.mapNotNull { item ->
            val entry = ticked[item.challenge.id] ?: return@mapNotNull null
            logRequest(item, entry, window, current.unitSystem)
        }
        _state.update { it.copy(logging = true, error = null) }
        viewModelScope.launch {
            // Only one with nobody to ask counts, and changes the recap, straight away.
            var saved = false
            var error: String? = null
            for (request in requests) {
                val sent = repository.sendLogRequest(request).getOrElse {
                    error = it.toUserErrorMessage("Couldn't send that.")
                    null
                } ?: break
                if (!sent.pending) saved = true
                _state.update { state -> state.copy(due = state.due.filter { it.challenge.id != request.competitionId }) }
            }
            // Whatever did save counts, even if something after it failed.
            // If the reload fails, the recap from before is still worth showing.
            val fresh = if (saved) {
                coroutineScope {
                    current.recaps.map { async { repository.getRecap(it.guild.id, window).getOrDefault(it) } }.awaitAll()
                }
            } else {
                current.recaps
            }
            // A day with nothing logged before can be posted now.
            val unposted = if (saved) unpostedItems(current.recaps, window, current.myUserId) else current.unposted
            _state.update {
                it.copy(
                    recaps = fresh,
                    due = if (error == null) emptyList() else it.due,
                    unposted = unposted,
                    logging = false,
                    error = error,
                )
            }
        }
    }

    /** Leaves the list without logging anything. */
    fun skipCheck() = _state.update { if (it.logging) it else it.copy(due = emptyList(), error = null) }

    /** Challenges with sessions that day which the member never finished. The server decides. */
    private suspend fun unpostedItems(recaps: List<RecapDto>, window: DayWindowDto, userId: String?): List<UnpostedItem> =
        coroutineScope {
            val mine = recaps.flatMap { it.challenges }.filter { c -> c.members.any { it.user.id == userId } }
            mine.distinctBy { it.id }.map { challenge ->
                async {
                    repository.getDayStatus(challenge.id, window).getOrNull()
                        ?.takeIf { it.canFinish }
                        ?.let { UnpostedItem(challenge, it) }
                }
            }.awaitAll().filterNotNull()
        }

    fun posted(competitionId: String) =
        _state.update { state -> state.copy(unposted = state.unposted.filter { it.challenge.id != competitionId }) }

    /** Leaves the finishing page without posting the rest. */
    fun skipPosting() = _state.update { it.copy(unposted = emptyList()) }

    /** One guild's recap, asked for from its page or from a roast notification. */
    fun open(guildId: String, date: String? = null) {
        viewModelScope.launch {
            val window = recapWindow(date)
            val userId = repository.getMyUserId().getOrNull()
            val result = repository.getRecap(guildId, window)
            val recaps = worthShowing(listOfNotNull(result.getOrNull()))
            markOnDismiss = null
            _state.value = RecapUiState(
                visible = true,
                recaps = recaps,
                window = window,
                isYesterday = window.localDate == yesterdayWindow().localDate,
                myUserId = userId,
                unitSystem = settingsStore.settings.value.unitSystem,
                error = when {
                    result.isFailure -> result.exceptionOrNull()?.toUserErrorMessage("Couldn't load the recap.")
                    recaps.isEmpty() -> "Nothing to show for that day."
                    else -> null
                },
            )
        }
    }

    fun dismiss() {
        markOnDismiss?.let { (userId, date) -> settingsStore.markRecapShown(userId, date) }
        markOnDismiss = null
        _state.value = RecapUiState()
    }

    fun showPage(page: Int) = _state.update { it.copy(page = page) }

    fun startRoast(target: PersonDto) = _state.update { it.copy(roasting = target, error = null) }

    fun cancelRoast() = _state.update { it.copy(roasting = null, error = null) }

    fun sendRoast(targetUserId: String, text: String) {
        val current = _state.value
        val guildId = current.recaps.getOrNull(current.page)?.guild?.id ?: return
        val window = current.window ?: return
        val line = text.trim()
        if (line.isEmpty() || current.sending) return
        _state.update { it.copy(sending = true, error = null) }
        viewModelScope.launch {
            repository.roast(guildId, window, targetUserId, line)
                .onSuccess { roast ->
                    _state.update {
                        it.copy(roasting = null, sending = false, recaps = it.recaps.withRoast(guildId, targetUserId, roast))
                    }
                }
                .onFailure { failure ->
                    _state.update {
                        it.copy(sending = false, error = failure.toUserErrorMessage("Couldn't send that."))
                    }
                }
        }
    }

    fun deleteRoast(roastId: String) {
        val current = _state.value
        val guildId = current.recaps.getOrNull(current.page)?.guild?.id ?: return
        viewModelScope.launch {
            repository.deleteRoast(guildId, roastId)
                .onSuccess { _state.update { it.copy(recaps = it.recaps.withoutRoast(roastId)) } }
                .onFailure { failure ->
                    _state.update { it.copy(error = failure.toUserErrorMessage("Couldn't remove that.")) }
                }
        }
    }
}

/** A roast lands on every row the person missed, replacing the one it edits. */
private fun List<RecapDto>.withRoast(guildId: String, targetUserId: String, roast: RoastDto): List<RecapDto> =
    map { recap ->
        if (recap.guild.id != guildId) return@map recap
        recap.copy(
            challenges = recap.challenges.map { challenge ->
                challenge.copy(
                    members = challenge.members.map { member ->
                        if (member.user.id != targetUserId || member.status == "DONE") member
                        else member.copy(roasts = member.roasts.filter { it.id != roast.id } + roast)
                    },
                )
            },
        )
    }

private fun List<RecapDto>.withoutRoast(roastId: String): List<RecapDto> = map { recap ->
    recap.copy(
        challenges = recap.challenges.map { challenge ->
            challenge.copy(
                members = challenge.members.map { member ->
                    member.copy(roasts = member.roasts.filter { it.id != roastId })
                },
            )
        },
    )
}
