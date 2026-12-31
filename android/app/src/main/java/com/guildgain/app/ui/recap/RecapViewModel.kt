package com.guildgain.app.ui.recap

import androidx.lifecycle.ViewModel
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
)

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
            markOnDismiss = userId to today
            _state.value = RecapUiState(
                visible = true,
                recaps = recaps,
                window = window,
                myUserId = userId,
                unitSystem = settings.unitSystem,
            )
        }
    }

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
