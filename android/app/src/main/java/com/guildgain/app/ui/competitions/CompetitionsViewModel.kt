package com.guildgain.app.ui.competitions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guildgain.app.core.network.dto.CompetitionDetailDto
import com.guildgain.app.core.network.dto.CompetitionSummaryDto
import com.guildgain.app.core.network.dto.CompetitionTemplateDto
import com.guildgain.app.core.network.dto.CreateCompetitionRequestDto
import com.guildgain.app.core.network.dto.GuildSummaryDto
import com.guildgain.app.core.network.dto.PreviewXpRequestDto
import com.guildgain.app.core.network.dto.PreviewXpResponseDto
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
        _selectedTemplateForCreate.value = template
    }

    fun loadDetail(competitionId: String) {
        viewModelScope.launch {
            _isLoading.value = true
            repository.getCompetitionDetail(competitionId)
                .onSuccess { _detail.value = it }
                .onFailure { _message.value = it.message ?: "Failed to load competition" }
            _isLoading.value = false
        }
    }

    fun joinCompetition(competitionId: String) {
        viewModelScope.launch {
            repository.joinCompetition(competitionId)
                .onSuccess {
                    _message.value = "Joined competition!"
                    loadDetail(competitionId)
                    refreshAll()
                }
                .onFailure { _message.value = it.message ?: "Unable to join" }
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
                .onFailure { _message.value = it.message ?: "Unable to leave" }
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
            repository.logManualStrengthVolume(competitionId, exerciseName, sets, reps, weightKg)
                .onSuccess {
                    _message.value = "Volume logged!"
                    loadDetail(competitionId)
                    refreshAll()
                }
                .onFailure { _message.value = it.message ?: "Failed to log volume" }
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
                ),
            )
                .onSuccess {
                    _message.value = "Progress logged!"
                    loadDetail(competitionId)
                    refreshAll()
                }
                .onFailure { _message.value = it.message ?: "Failed to log progress" }
        }
    }

    fun previewXp(req: PreviewXpRequestDto) {
        viewModelScope.launch {
            repository.previewXp(req).onSuccess { _xpPreview.value = it }
        }
    }

    fun createCompetition(req: CreateCompetitionRequestDto, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            repository.createCompetition(req)
                .onSuccess { created ->
                    _selectedTemplateForCreate.value = null
                    refreshAll()
                    onCreated(created.id)
                }
                .onFailure { _message.value = it.message ?: "Failed to create competition" }
            _isLoading.value = false
        }
    }

    fun clearMessage() {
        _message.value = null
    }
}
