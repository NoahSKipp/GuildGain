package com.guildgain.app.ui.competitions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guildgain.app.core.network.dto.CompetitionDetailDto
import com.guildgain.app.core.network.dto.CompetitionSummaryDto
import com.guildgain.app.core.network.dto.CompetitionTemplateDto
import com.guildgain.app.core.network.dto.CreateCompetitionRequestDto
import com.guildgain.app.core.network.dto.GuildSummaryDto
import com.guildgain.app.core.network.dto.PreviewXpRequestDto
import com.guildgain.app.core.network.dto.ProgressPhotoDto
import com.guildgain.app.core.network.dto.StakeSuggestionDto
import com.guildgain.app.core.network.dto.PreviewXpResponseDto
import com.guildgain.app.core.network.toUserErrorMessage
import com.guildgain.app.data.repository.GuildGainRepository
import com.guildgain.app.ui.components.LoggedEntry
import com.guildgain.app.ui.components.loggedMetric
import com.guildgain.app.ui.components.loggedStrength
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
class CompetitionsViewModel @Inject constructor(
    private val repository: GuildGainRepository,
) : ViewModel() {

    private val _competitions = MutableStateFlow<List<CompetitionSummaryDto>>(emptyList())
    val competitions: StateFlow<List<CompetitionSummaryDto>> = _competitions.asStateFlow()

    private val _templates = MutableStateFlow<List<CompetitionTemplateDto>>(emptyList())
    val templates: StateFlow<List<CompetitionTemplateDto>> = _templates.asStateFlow()

    private val _guilds = MutableStateFlow<List<GuildSummaryDto>>(emptyList())
    val guilds: StateFlow<List<GuildSummaryDto>> = _guilds.asStateFlow()

    private val _detail = MutableStateFlow<CompetitionDetailDto?>(null)
    val detail: StateFlow<CompetitionDetailDto?> = _detail.asStateFlow()

    private val _xpPreview = MutableStateFlow<PreviewXpResponseDto?>(null)
    val xpPreview: StateFlow<PreviewXpResponseDto?> = _xpPreview.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _logged = MutableStateFlow<LoggedEntry?>(null)
    val logged: StateFlow<LoggedEntry?> = _logged.asStateFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    private val _createError = MutableStateFlow<String?>(null)
    val createError: StateFlow<String?> = _createError.asStateFlow()

    private val _selectedTemplateForCreate = MutableStateFlow<CompetitionTemplateDto?>(null)
    val selectedTemplateForCreate: StateFlow<CompetitionTemplateDto?> = _selectedTemplateForCreate.asStateFlow()

    /** False until the challenge list has been asked for, so the screen doesn't call it empty. */
    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    /** Each screen asks when it opens: nothing loads for a tab nobody has visited. */
    fun refreshAll() {
        refreshLists()
        viewModelScope.launch { repository.getTemplates().onSuccess { _templates.value = it } }
    }

    /** What joining, leaving or logging changes; templates stay as they are. */
    private fun refreshLists() {
        viewModelScope.launch {
            repository.refreshCompetitions().onSuccess { _competitions.value = it }
            _loaded.value = true
        }
        loadGuilds()
    }

    fun loadGuilds() {
        viewModelScope.launch { repository.refreshGuilds().onSuccess { _guilds.value = it } }
    }

    fun selectTemplateForCreate(template: CompetitionTemplateDto?) {
        _createError.value = null
        _selectedTemplateForCreate.value = template
    }

    private val _sessions = MutableStateFlow<List<com.guildgain.app.core.network.dto.ActivityLogDto>>(emptyList())
    val sessions: StateFlow<List<com.guildgain.app.core.network.dto.ActivityLogDto>> = _sessions.asStateFlow()

    private var openId: String? = null

    /** Shows a challenge's page. The previous one's lists go first, so they never show under this name. */
    fun open(competitionId: String) {
        if (openId != competitionId) {
            openId = competitionId
            _sessions.value = emptyList()
            _logged.value = null
            _progressPhotos.value = emptyList()
            _suggestions.value = emptyList()
            // A photo belongs to the challenge it was taken for.
            _pendingPhotoId.value = null
        }
        loadDetail(competitionId)
        loadSocial(competitionId)
    }

    fun deleteSession(competitionId: String, activityId: String) {
        viewModelScope.launch {
            repository.deleteActivity(activityId)
                .onSuccess {
                    _message.value = "Session removed"
                    loadDetail(competitionId)
                    refreshLists()
                }
                .onFailure { _message.value = it.toUserErrorMessage("Unable to remove session") }
        }
    }

    /** The photo went with the entry; one that counted at once also changes the totals. */
    fun lateEntrySent(competitionId: String) {
        _pendingPhotoId.value = null
        loadDetail(competitionId)
        refreshLists()
    }

    fun undoLog(entry: LoggedEntry) {
        viewModelScope.launch {
            repository.deleteActivity(entry.activityId)
                .onSuccess {
                    _message.value = "Removed"
                    entry.competitionId?.let(::loadDetail)
                    refreshLists()
                }
                .onFailure { _message.value = it.toUserErrorMessage("Unable to remove session") }
        }
    }

    fun clearLogged() {
        _logged.value = null
    }

    private fun loadDetail(competitionId: String) {
        if (competitionId != openId) return
        viewModelScope.launch {
            repository.getCompetitionSessions(competitionId)
                .onSuccess { if (competitionId == openId) _sessions.value = it }
        }
        viewModelScope.launch {
            repository.getCompetitionDetail(competitionId)
                .onSuccess { if (competitionId == openId) _detail.value = it }
                .onFailure {
                    if (competitionId == openId) _message.value = it.toUserErrorMessage("Failed to load competition")
                }
        }
    }

    fun joinCompetition(competitionId: String, acceptStake: Boolean = false) {
        viewModelScope.launch {
            repository.joinCompetition(competitionId, acceptStake)
                .onSuccess {
                    _message.value = "Joined competition!"
                    loadDetail(competitionId)
                    refreshLists()
                }
                .onFailure { _message.value = it.toUserErrorMessage("Unable to join") }
        }
    }

    fun leaveCompetition(competitionId: String) {
        viewModelScope.launch {
            repository.leaveCompetition(competitionId)
                .onSuccess {
                    _message.value = "Left competition"
                    loadDetail(competitionId)
                    refreshLists()
                }
                .onFailure { _message.value = it.toUserErrorMessage("Unable to leave") }
        }
    }

    fun setTiebreakerEnabled(competitionId: String, enabled: Boolean) = changeTiebreaker(
        competitionId,
        if (enabled) "Tiebreaker on" else "Tiebreaker off",
    ) { repository.setTiebreakerEnabled(competitionId, enabled) }

    fun answerTiebreaker(competitionId: String, phase: String, round: Int, choices: List<String>) =
        changeTiebreaker(competitionId, "Answer saved") {
            repository.answerTiebreaker(competitionId, phase, round, choices)
        }

    /** Null means no idea of your own. */
    fun suggestTiebreaker(competitionId: String, rule: com.guildgain.app.core.network.dto.TiebreakerRuleDto?) =
        changeTiebreaker(competitionId, if (rule == null) "Skipped" else "Suggestion added") {
            repository.suggestTiebreaker(competitionId, rule)
        }

    private fun changeTiebreaker(competitionId: String, done: String, change: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            change()
                .onSuccess { _message.value = done }
                .onFailure { _message.value = it.toUserErrorMessage("Unable to save") }
            // Also after a refusal: it usually means the tiebreaker has moved on.
            loadDetail(competitionId)
            refreshLists()
        }
    }

    fun deleteCompetition(competitionId: String, onDeleted: () -> Unit) {
        viewModelScope.launch {
            repository.deleteCompetition(competitionId)
                .onSuccess {
                    if (_detail.value?.id == competitionId) {
                        _detail.value = null
                    }
                    _message.value = "Challenge deleted"
                    refreshLists()
                    onDeleted()
                }
                .onFailure { _message.value = it.toUserErrorMessage("Unable to delete challenge") }
        }
    }

    fun logVolumeForCompetition(
        competitionId: String,
        exerciseName: String,
        sets: Int,
        reps: Int,
        weightKg: Double,
        onLogged: () -> Unit = {},
    ) {
        viewModelScope.launch {
            val photoId = _pendingPhotoId.value
            repository.logManualStrengthVolume(competitionId, exerciseName, sets, reps, weightKg, photoId)
                .onSuccess { id ->
                    _pendingPhotoId.value = null
                    _logged.value = LoggedEntry(id, loggedStrength(exerciseName, sets, reps, weightKg), competitionId)
                    loadDetail(competitionId)
                    refreshLists()
                    onLogged()
                }
                .onFailure { _message.value = it.toUserErrorMessage("Failed to log volume") }
        }
    }

    fun logManualMetricForCompetition(
        competitionId: String,
        metricType: String,
        value: Double?,
        exerciseName: String? = null,
        sets: Int? = null,
        reps: Int? = null,
        weightKg: Double? = null,
        unitLabel: String? = null,
        onLogged: () -> Unit = {},
    ) {
        viewModelScope.launch {
            repository.logManualActivity(
                com.guildgain.app.core.network.dto.ManualActivityRequestDto(
                    competitionId = competitionId,
                    metricType = metricType,
                    value = value,
                    exerciseName = exerciseName,
                    sets = sets,
                    reps = reps,
                    weightKg = weightKg,
                    progressPhotoId = _pendingPhotoId.value,
                ),
            )
                .onSuccess { id ->
                    _pendingPhotoId.value = null
                    _logged.value = LoggedEntry(id, loggedMetric(value, metricType, unitLabel), competitionId)
                    loadDetail(competitionId)
                    refreshLists()
                    onLogged()
                }
                .onFailure { _message.value = it.toUserErrorMessage("Failed to log progress") }
        }
    }

    private var previewJob: Job? = null

    /** Called on every change to the form: waits for a pause, and only the last one counts. */
    fun previewXp(req: PreviewXpRequestDto) {
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            delay(TYPING_PAUSE_MS)
            repository.previewXp(req).onSuccess { _xpPreview.value = it }
        }
    }

    fun createCompetition(req: CreateCompetitionRequestDto, onCreated: (String) -> Unit) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            _createError.value = null
            try {
                repository.createCompetition(req)
                    .onSuccess { created ->
                        _selectedTemplateForCreate.value = null
                        _message.value = "Started ${created.name}!"
                        refreshLists()
                        onCreated(created.id)
                    }
                    .onFailure { err ->
                        val msg = err.toUserErrorMessage("Failed to create competition")
                        _createError.value = msg
                        _message.value = msg
                    }
            } finally {
                _isSubmitting.value = false
            }
        }
    }

    // ---- Progress photos & stake suggestions ----
    private val _pendingPhotoId = MutableStateFlow<String?>(null)
    val pendingPhotoId: StateFlow<String?> = _pendingPhotoId.asStateFlow()

    private val _progressPhotos = MutableStateFlow<List<ProgressPhotoDto>>(emptyList())
    val progressPhotos: StateFlow<List<ProgressPhotoDto>> = _progressPhotos.asStateFlow()

    private val _suggestions = MutableStateFlow<List<StakeSuggestionDto>>(emptyList())
    val suggestions: StateFlow<List<StakeSuggestionDto>> = _suggestions.asStateFlow()

    private val _isUploadingPhoto = MutableStateFlow(false)
    val isUploadingPhoto: StateFlow<Boolean> = _isUploadingPhoto.asStateFlow()

    private fun loadSocial(competitionId: String) {
        if (competitionId != openId) return
        viewModelScope.launch {
            repository.getProgressPhotos(competitionId)
                .onSuccess { if (competitionId == openId) _progressPhotos.value = it }
        }
        viewModelScope.launch {
            repository.getSuggestions(competitionId)
                .onSuccess { if (competitionId == openId) _suggestions.value = it }
        }
    }

    fun uploadProgressPhoto(competitionId: String, uri: android.net.Uri, caption: String?) {
        if (_isUploadingPhoto.value) return
        viewModelScope.launch {
            _isUploadingPhoto.value = true
            repository.uploadPhoto(uri)
                .onSuccess { url ->
                    repository.createProgressPhoto(competitionId, url, caption)
                        .onSuccess {
                            if (competitionId == openId) _pendingPhotoId.value = it.id
                            _message.value = "Progress photo added"
                            loadDetail(competitionId)
                            loadSocial(competitionId)
                        }
                        .onFailure { _message.value = it.toUserErrorMessage("Unable to save photo") }
                }
                .onFailure { _message.value = it.toUserErrorMessage("Unable to upload photo") }
            _isUploadingPhoto.value = false
        }
    }

    fun suggestStake(competitionId: String, kind: String, text: String) {
        viewModelScope.launch {
            repository.createSuggestion(competitionId, kind, text)
                .onSuccess {
                    _message.value = "Suggestion sent to the creator"
                    loadSocial(competitionId)
                }
                .onFailure { _message.value = it.toUserErrorMessage("Unable to send suggestion") }
        }
    }

    fun resolveSuggestion(competitionId: String, suggestionId: String, accept: Boolean) {
        viewModelScope.launch {
            repository.resolveSuggestion(competitionId, suggestionId, accept)
                .onSuccess {
                    _message.value = if (accept) "Suggestion added" else "Suggestion declined"
                    loadDetail(competitionId)
                    loadSocial(competitionId)
                }
                .onFailure { _message.value = it.toUserErrorMessage("Unable to respond") }
        }
    }

    fun clearCreateError() {
        _createError.value = null
    }

    fun clearMessage() {
        _message.value = null
    }
}
