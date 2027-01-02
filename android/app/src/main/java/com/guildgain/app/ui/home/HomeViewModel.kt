package com.guildgain.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guildgain.app.core.database.CachedCompetitionEntity
import com.guildgain.app.core.database.CachedGuildEntity
import com.guildgain.app.core.database.CachedUserEntity
import com.guildgain.app.core.health.HealthConnectAvailability
import com.guildgain.app.core.network.dto.CompetitionDetailDto
import com.guildgain.app.core.network.dto.GuildLeaderboardEntryDto
import com.guildgain.app.core.network.toUserErrorMessage
import com.guildgain.app.core.prefs.AppSettingsState
import com.guildgain.app.core.prefs.AppSettingsStore
import com.guildgain.app.data.repository.GuildGainRepository
import com.guildgain.app.ui.components.LoggedEntry
import com.guildgain.app.ui.components.loggedMetric
import com.guildgain.app.ui.components.loggedStrength
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: GuildGainRepository,
    private val appSettingsStore: AppSettingsStore,
) : ViewModel() {

    val appSettings: StateFlow<AppSettingsState> = appSettingsStore.settings

    val user: StateFlow<CachedUserEntity?> = repository.cachedUser
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val activeCompetitions: StateFlow<List<CachedCompetitionEntity>> = repository.cachedCompetitions
        .map { list -> list.filter { it.status == "ACTIVE" } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dailyHealthSummary: StateFlow<DailyHealthSummary> = combine(
        repository.cachedActivities,
        appSettingsStore.settings.map { it.weekStartsOn }.distinctUntilChanged(),
    ) { activities, weekStartsOn ->
        computeDailyHealthSummary(activities, weekStartsOn = weekStartsOn)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DailyHealthSummary())

    val primaryGuild: StateFlow<CachedGuildEntity?> = repository.cachedGuilds
        .map { list -> list.firstOrNull() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _selectedCompetitionId = MutableStateFlow<String?>(null)
    val selectedCompetitionId: StateFlow<String?> = _selectedCompetitionId.asStateFlow()

    private val _featuredDetail = MutableStateFlow<CompetitionDetailDto?>(null)
    val featuredDetail: StateFlow<CompetitionDetailDto?> = _featuredDetail.asStateFlow()

    private val _guildLeaderboardScope = MutableStateFlow(appSettingsStore.settings.value.defaultLeaderboardScope)
    val guildLeaderboardScope: StateFlow<String> = _guildLeaderboardScope.asStateFlow()

    private val _guildLeaderboard = MutableStateFlow<List<GuildLeaderboardEntryDto>>(emptyList())
    val guildLeaderboard: StateFlow<List<GuildLeaderboardEntryDto>> = _guildLeaderboard.asStateFlow()

    private val _isInitialLoading = MutableStateFlow(true)
    val isInitialLoading: StateFlow<Boolean> = _isInitialLoading.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _syncMessage = MutableStateFlow<String?>(null)
    val syncMessage: StateFlow<String?> = _syncMessage.asStateFlow()

    private val _logged = MutableStateFlow<LoggedEntry?>(null)
    val logged: StateFlow<LoggedEntry?> = _logged.asStateFlow()

    private val _hasHealthPermissions = MutableStateFlow(false)
    val hasHealthPermissions: StateFlow<Boolean> = _hasHealthPermissions.asStateFlow()

    private val _lastSyncLabel = MutableStateFlow("Not synced yet")
    val lastSyncLabel: StateFlow<String> = _lastSyncLabel.asStateFlow()

    val requiredHealthPermissions: Set<String> = repository.requiredHealthPermissions()

    val healthConnectAvailability: HealthConnectAvailability
        get() = repository.checkHealthConnectAvailability()

    private var detailJob: Job? = null

    /** The challenge, and its score, that the detail was last asked for. Null asks again. */
    private var detailAskedFor: Pair<String, Double?>? = null
    private var leaderboardJob: Job? = null

    init {
        refresh(syncHealth = appSettingsStore.settings.value.autoSyncOnOpen)
    }

    /** The card calls this when it shows and when the score changes; repeats are ignored. */
    fun refreshDetail(id: String) {
        viewModelScope.launch { requestDetail(id) }
    }

    /** Anything can happen while the member is on another screen, so coming back asks again. */
    fun screenClosed() {
        detailAskedFor = null
    }

    /** The screen loads the detail once the choice shows. */
    fun selectCompetition(id: String) {
        _selectedCompetitionId.value = id
    }

    fun setGuildLeaderboardScope(scope: String) {
        if (_guildLeaderboardScope.value == scope) return
        _guildLeaderboardScope.value = scope
        viewModelScope.launch {
            val guildId = primaryGuild.value?.id ?: repository.cachedGuilds.firstOrNull()?.firstOrNull()?.id
            if (guildId != null) {
                requestLeaderboard(guildId)
            }
        }
    }

    fun checkPermissions() {
        viewModelScope.launch {
            _hasHealthPermissions.value = repository.hasAllHealthPermissions()
            updateLastSyncLabel()
        }
    }

    fun refresh(syncHealth: Boolean = true) {
        viewModelScope.launch {
            _isRefreshing.value = true
            detailAskedFor = null
            _hasHealthPermissions.value = repository.hasAllHealthPermissions()

            if (syncHealth && _hasHealthPermissions.value) {
                repository.syncHealthConnect(refreshAfter = false)
                    .onSuccess { res ->
                        // The card may have loaded before these arrived.
                        if (res.inserted > 0) detailAskedFor = null
                    }
                    .onFailure {
                        _syncMessage.value = it.toUserErrorMessage("Unable to sync Health Connect")
                    }
            }

            // Independent requests go out together, so the wait is the slowest one, not the sum.
            coroutineScope {
                launch { repository.refreshDashboard() }
                launch { repository.refreshGuilds() }
            }

            val activeList = repository.cachedCompetitions.firstOrNull()?.filter { it.status == "ACTIVE" }.orEmpty()
            val featuredId = _selectedCompetitionId.value?.takeIf { id -> activeList.any { it.id == id } }
                ?: activeList.firstOrNull()?.id
            val guildId = repository.cachedGuilds.firstOrNull()?.firstOrNull()?.id
            if (featuredId != null) {
                _selectedCompetitionId.value = featuredId
                requestDetail(featuredId)
            } else {
                detailJob?.cancel()
                _featuredDetail.value = null
            }
            if (guildId != null) {
                requestLeaderboard(guildId)
            } else {
                leaderboardJob?.cancel()
                _guildLeaderboard.value = emptyList()
            }
            joinAll(*listOfNotNull(detailJob, leaderboardJob).toTypedArray())

            updateLastSyncLabel()
            _isRefreshing.value = false
            _isInitialLoading.value = false
        }
    }

    fun logStrengthVolume(exerciseName: String, sets: Int, reps: Int, weightKg: Double, competitionId: String? = null, onLogged: () -> Unit = {}) {
        viewModelScope.launch {
            detailAskedFor = null
            repository.logManualStrengthVolume(competitionId, exerciseName, sets, reps, weightKg)
                .onSuccess { id ->
                    _logged.value = LoggedEntry(
                        id,
                        loggedStrength(exerciseName, sets, reps, weightKg, appSettings.value.unitSystem),
                        competitionId ?: _selectedCompetitionId.value,
                    )
                    (competitionId ?: _selectedCompetitionId.value)?.let { requestDetail(it) }
                    onLogged()
                }
                .onFailure { _syncMessage.value = it.toUserErrorMessage("Failed to log workout") }
        }
    }

    fun logCompetitionMetric(
        competitionId: String,
        metricType: String,
        value: Double,
        exerciseName: String?,
        unitLabel: String? = null,
        onLogged: () -> Unit = {},
    ) {
        viewModelScope.launch {
            val req = com.guildgain.app.core.network.dto.ManualActivityRequestDto(
                competitionId = competitionId,
                metricType = metricType,
                value = value,
                exerciseName = exerciseName,
                recordedAt = Instant.now().toString(),
            )
            detailAskedFor = null
            repository.logManualActivity(req)
                .onSuccess { id ->
                    _logged.value = LoggedEntry(id, loggedMetric(value, metricType, unitLabel), competitionId)
                    requestDetail(competitionId)
                    onLogged()
                }
                .onFailure { _syncMessage.value = it.toUserErrorMessage("Failed to log progress") }
        }
    }

    fun undoLog(entry: LoggedEntry) {
        viewModelScope.launch {
            detailAskedFor = null
            repository.deleteActivity(entry.activityId)
                .onSuccess {
                    _syncMessage.value = "Removed"
                    entry.competitionId?.let { requestDetail(it) }
                }
                .onFailure { _syncMessage.value = it.toUserErrorMessage("Unable to remove session") }
        }
    }

    fun clearLogged() {
        _logged.value = null
    }

    fun clearSyncMessage() {
        _syncMessage.value = null
    }

    /** A newer request replaces the one in flight, so a slow old answer can never win. */
    private suspend fun requestDetail(competitionId: String) {
        val score = repository.cachedCompetitions.firstOrNull()?.find { it.id == competitionId }?.myCurrentValue
        val asking = competitionId to score
        if (asking == detailAskedFor) return
        detailAskedFor = asking
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            repository.getCompetitionDetail(competitionId)
                .onSuccess { _featuredDetail.value = it }
                .onFailure { if (detailAskedFor == asking) detailAskedFor = null }
        }
    }

    private fun requestLeaderboard(guildId: String) {
        leaderboardJob?.cancel()
        leaderboardJob = viewModelScope.launch {
            repository.getGuildLeaderboard(guildId, _guildLeaderboardScope.value)
                .onSuccess { _guildLeaderboard.value = it }
        }
    }

    private fun updateLastSyncLabel() {
        _lastSyncLabel.value = repository.lastSyncLabel()
    }
}
