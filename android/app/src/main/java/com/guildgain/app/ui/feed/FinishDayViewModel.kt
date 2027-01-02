package com.guildgain.app.ui.feed

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guildgain.app.core.network.dto.DayStatusDto
import com.guildgain.app.core.network.dto.DayWindowDto
import com.guildgain.app.core.network.toUserErrorMessage
import com.guildgain.app.data.repository.GuildGainRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import retrofit2.HttpException
import javax.inject.Inject

/** The open popup. [window] is fixed when it opens, so a post after midnight keeps its day. */
data class FinishUi(
    val competitionId: String,
    val window: DayWindowDto,
    val status: DayStatusDto,
    val sending: Boolean = false,
    val error: String? = null,
    /** True when the app offered the post itself, so the member may put it off. */
    val optional: Boolean = false,
)

private const val RELOAD_SETTLE_MS = 300L

@HiltViewModel
class FinishDayViewModel @Inject constructor(
    private val repository: GuildGainRepository,
) : ViewModel() {

    private val _status = MutableStateFlow<DayStatusDto?>(null)
    val status: StateFlow<DayStatusDto?> = _status.asStateFlow()

    private val _ui = MutableStateFlow<FinishUi?>(null)
    val ui: StateFlow<FinishUi?> = _ui.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _celebration = MutableStateFlow<Celebration?>(null)
    val celebration: StateFlow<Celebration?> = _celebration.asStateFlow()

    private var statusFor: String? = null
    private var reload: Job? = null
    private var uploaded: Pair<Uri, String>? = null

    /** Refreshes the button state. Call again whenever the day's sessions change. */
    fun load(competitionId: String) {
        if (statusFor != competitionId) _status.value = null
        statusFor = competitionId
        reload?.cancel()
        reload = viewModelScope.launch {
            // The home screen settles in several steps; only the last of a burst needs an answer.
            if (_status.value != null) delay(RELOAD_SETTLE_MS)
            repository.getDayStatus(competitionId, dayWindow()).onSuccess {
                if (statusFor == competitionId) _status.value = it
            }
        }
    }

    /** After a log: offers the post if this log is what reached today's target. */
    fun offerAfterLog(competitionId: String, reachedBefore: Boolean, userId: String?) {
        if (reachedBefore) return
        viewModelScope.launch {
            val detail = repository.getCompetitionDetail(competitionId).getOrNull()
            if (targetReached(detail, userId)) open(competitionId, optional = true)
        }
    }

    fun dismiss() {
        if (_ui.value?.optional == true) _ui.value = null
    }

    /** [onNothingToPost] hears that the day is already posted, or has nothing in it. */
    fun open(
        competitionId: String,
        optional: Boolean = false,
        window: DayWindowDto = dayWindow(),
        onNothingToPost: () -> Unit = {},
    ) {
        statusFor = competitionId
        viewModelScope.launch {
            repository.getDayStatus(competitionId, window)
                .onSuccess {
                    if (window == dayWindow()) _status.value = it
                    if (it.canFinish) {
                        _ui.value = FinishUi(competitionId, window, it, optional = optional)
                    } else {
                        onNothingToPost()
                    }
                }
                .onFailure { _message.value = it.toUserErrorMessage("Unable to finish right now") }
        }
    }

    fun post(text: String, photo: Uri?, onPosted: () -> Unit = {}) {
        val current = _ui.value ?: return
        if (current.sending) return
        _ui.value = current.copy(sending = true, error = null)
        viewModelScope.launch {
            val imageUrl = photo?.let { uri ->
                uploaded?.takeIf { it.first == uri }?.second
                    ?: repository.uploadPhoto(uri).getOrElse {
                        // The popup stays: the member can retry or remove the photo.
                        keepOpen(current, it)
                        return@launch
                    }.also { url -> uploaded = uri to url }
            }
            repository.finishDay(current.competitionId, current.window, text.trim().ifEmpty { null }, imageUrl)
                .onSuccess { posted ->
                    uploaded = null
                    _ui.value = null
                    if (statusFor == current.competitionId && current.window == dayWindow()) {
                        _status.value = current.status.copy(finished = true, canFinish = false)
                    }
                    onPosted()
                    if (current.window == dayWindow()) celebrate(current, posted.id)
                }
                .onFailure {
                    if (it.isRefusal()) {
                        // Retrying cannot work, and the popup has no close button.
                        _ui.value = null
                        _message.value = it.toUserErrorMessage("Unable to post")
                        load(current.competitionId)
                    } else {
                        keepOpen(current, it)
                    }
                }
        }
    }

    fun closeCelebration() {
        _celebration.value = null
    }

    /** Shows the screen at once, then fills in the figures; any that cannot be loaded stay out. */
    private fun celebrate(posted: FinishUi, postId: String) {
        val first = Celebration(posted.competitionId, postId, posted.status.totals, posted.status.sessionCount)
        _celebration.value = first
        viewModelScope.launch {
            val me = async { repository.getMe().getOrNull()?.user }
            val detail = async { repository.getCompetitionDetail(posted.competitionId).getOrNull() }
            val user = me.await()
            val stats = celebrationStats(detail.await(), user?.id)
            // Closed in the meantime: stay closed.
            if (_celebration.value?.postId != postId) return@launch
            _celebration.value = first.copy(
                name = user?.displayName.orEmpty(),
                streak = user?.currentStreak,
                stats = stats,
                loaded = true,
            )
        }
    }

    fun say(text: String) {
        _message.value = text
    }

    fun clearMessage() {
        _message.value = null
    }

    private fun keepOpen(current: FinishUi, cause: Throwable) {
        _ui.value = current.copy(sending = false, error = cause.toUserErrorMessage("Unable to post"))
    }

    private fun Throwable.isRefusal(): Boolean =
        this is HttpException && code() in setOf(400, 403, 404, 409)
}
