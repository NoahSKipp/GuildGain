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
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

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

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    private val _createError = MutableStateFlow<String?>(null)
    val createError: StateFlow<String?> = _createError.asStateFlow()

    private val _selectedTemplateForCreate = MutableStateFlow<CompetitionTemplateDto?>(null)
    val selectedTemplateForCreate: StateFlow<CompetitionTemplateDto?> = _selectedTemplateForCreate.asStateFlow()

    init {
        refreshAll()
    }

    fun refreshAll() {
        viewModelScope.launch {
            _isLoading.value = true
            repository.refreshCompetitions().onSuccess { _competitions.value = it }
            repository.getTemplates().onSuccess { _templates.value = it }
            repository.refreshGuilds().onSuccess { _guilds.value = it }
            _isLoading.value = false
        }
    }

    fun selectTemplateForCreate(template: CompetitionTemplateDto?) {
        _createError.value = null
        _selectedTemplateForCreate.value = template
    }

    private val _sessions = MutableStateFlow<List<com.guildgain.app.core.network.dto.ActivityLogDto>>(emptyList())
    val sessions: StateFlow<List<com.guildgain.app.core.network.dto.ActivityLogDto>> = _sessions.asStateFlow()

    fun loadSessions(competitionId: String) {
        viewModelScope.launch {
            repository.getCompetitionSessions(competitionId).onSuccess { _sessions.value = it }
        }
    }

    fun deleteSession(competitionId: String, activityId: String) {
        viewModelScope.launch {
            repository.deleteActivity(activityId)
                .onSuccess {
                    _message.value = "Session removed"
                    loadSessions(competitionId)
                    loadDetail(competitionId)
                    refreshAll()
                }
                .onFailure { _message.value = it.toUserErrorMessage("Unable to remove session") }
        }
    }

    fun loadDetail(competitionId: String) {
        loadSessions(competitionId)
        viewModelScope.launch {
            _isLoading.value = true
            repository.getCompetitionDetail(competitionId)
                .onSuccess { _detail.value = it }
                .onFailure { _message.value = it.toUserErrorMessage("Failed to load competition") }
            _isLoading.value = false
        }
    }

    fun joinCompetition(competitionId: String, acceptStake: Boolean = false) {
        viewModelScope.launch {
            repository.joinCompetition(competitionId, acceptStake)
                .onSuccess {
                    _message.value = "Joined competition!"
                    loadDetail(competitionId)
                    refreshAll()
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
                    refreshAll()
                }
                .onFailure { _message.value = it.toUserErrorMessage("Unable to leave") }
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
                    refreshAll()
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
    ) {
        viewModelScope.launch {
            val photoId = _pendingPhotoId.value
            repository.logManualStrengthVolume(competitionId, exerciseName, sets, reps, weightKg, photoId)
                .onSuccess {
                    _pendingPhotoId.value = null
                    _message.value = "Volume logged!"
                    loadDetail(competitionId)
                    refreshAll()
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
                .onSuccess {
                    _pendingPhotoId.value = null
                    _message.value = "Progress logged!"
                    loadDetail(competitionId)
                    refreshAll()
                }
                .onFailure { _message.value = it.toUserErrorMessage("Failed to log progress") }
        }
    }

    fun previewXp(req: PreviewXpRequestDto) {
        viewModelScope.launch {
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
                        refreshAll()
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

    fun loadSocial(competitionId: String) {
        viewModelScope.launch {
            repository.getProgressPhotos(competitionId).onSuccess { _progressPhotos.value = it }
            repository.getSuggestions(competitionId).onSuccess { _suggestions.value = it }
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
                            _pendingPhotoId.value = it.id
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
