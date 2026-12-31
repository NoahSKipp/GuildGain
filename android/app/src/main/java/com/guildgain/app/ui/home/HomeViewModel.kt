package com.guildgain.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guildgain.app.core.database.CachedActivityEntity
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
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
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

    val allCachedActivities: StateFlow<List<CachedActivityEntity>> = repository.cachedActivities
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentActivities: StateFlow<List<CachedActivityEntity>> = repository.cachedActivities
        .map { list -> list.filter { it.metricType != "WORKOUT_COUNT" }.sortedByDescending { it.recordedAt }.take(8) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dailyHealthSummary: StateFlow<DailyHealthSummary> = combine(
        repository.cachedActivities,
        appSettingsStore.settings.map { it.weekStartsOn }.distinctUntilChanged(),
    ) { activities, weekStartsOn ->
        computeDailyHealthSummary(activities, weekStartsOn = weekStartsOn)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DailyHealthSummary())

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

    private val _hasHealthPermissions = MutableStateFlow(false)
    val hasHealthPermissions: StateFlow<Boolean> = _hasHealthPermissions.asStateFlow()

    private val _lastSyncLabel = MutableStateFlow("Not synced yet")
    val lastSyncLabel: StateFlow<String> = _lastSyncLabel.asStateFlow()

    val requiredHealthPermissions: Set<String> = repository.requiredHealthPermissions()

    val healthConnectAvailability: HealthConnectAvailability
        get() = repository.checkHealthConnectAvailability()

    init {
        refresh(syncHealth = appSettingsStore.settings.value.autoSyncOnOpen)
    }

    /** After a log made elsewhere, today's quota on the card is only current once reloaded. */
    fun refreshDetail(id: String) {
        viewModelScope.launch { loadCompetitionDetail(id) }
    }

    fun selectCompetition(id: String) {
        _selectedCompetitionId.value = id
        viewModelScope.launch {
            loadCompetitionDetail(id)
        }
    }

    fun setGuildLeaderboardScope(scope: String) {
        if (_guildLeaderboardScope.value == scope) return
        _guildLeaderboardScope.value = scope
        viewModelScope.launch {
            val guildId = primaryGuild.value?.id ?: repository.cachedGuilds.firstOrNull()?.firstOrNull()?.id
            if (guildId != null) {
                loadGuildLeaderboard(guildId, scope)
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
            _hasHealthPermissions.value = repository.hasAllHealthPermissions()

            if (syncHealth && _hasHealthPermissions.value) {
                repository.syncHealthConnect()
                    .onSuccess { res ->
                        _syncMessage.value = if (res.inserted > 0) {
                            "Synced ${res.inserted} new records"
                        } else {
                            "Up to date (${res.skippedDuplicates} skipped)"
                        }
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
            coroutineScope {
                if (featuredId != null) {
                    _selectedCompetitionId.value = featuredId
                    launch { loadCompetitionDetail(featuredId) }
                } else {
                    _featuredDetail.value = null
                }
                if (guildId != null) {
                    launch { loadGuildLeaderboard(guildId, _guildLeaderboardScope.value) }
                } else {
                    _guildLeaderboard.value = emptyList()
                }
            }

            updateLastSyncLabel()
            _isRefreshing.value = false
            _isInitialLoading.value = false
        }
    }

    fun logStrengthVolume(exerciseName: String, sets: Int, reps: Int, weightKg: Double, competitionId: String? = null) {
        viewModelScope.launch {
            repository.logManualStrengthVolume(competitionId, exerciseName, sets, reps, weightKg)
                .onSuccess {
                    _syncMessage.value = "Logged $exerciseName"
                    (competitionId ?: _selectedCompetitionId.value)?.let { loadCompetitionDetail(it) }
                }
                .onFailure { _syncMessage.value = it.toUserErrorMessage("Failed to log workout") }
        }
    }

    fun logCompetitionMetric(competitionId: String, metricType: String, value: Double, exerciseName: String?) {
        viewModelScope.launch {
            val req = com.guildgain.app.core.network.dto.ManualActivityRequestDto(
                competitionId = competitionId,
                metricType = metricType,
                value = value,
                exerciseName = exerciseName,
                recordedAt = Instant.now().toString(),
            )
            repository.logManualActivity(req)
                .onSuccess {
                    _syncMessage.value = "Progress logged"
                    loadCompetitionDetail(competitionId)
                }
                .onFailure { _syncMessage.value = it.toUserErrorMessage("Failed to log progress") }
        }
    }

    fun clearSyncMessage() {
        _syncMessage.value = null
    }

    private suspend fun loadCompetitionDetail(competitionId: String) {
        repository.getCompetitionDetail(competitionId)
            .onSuccess { detail -> _featuredDetail.value = detail }
    }

    private suspend fun loadGuildLeaderboard(guildId: String, scope: String) {
        repository.getGuildLeaderboard(guildId, scope)
            .onSuccess { entries -> _guildLeaderboard.value = entries }
    }

    private fun updateLastSyncLabel() {
        val last = repository.getLastHealthSync()
        _lastSyncLabel.value = if (last == null) {
            "Not synced yet"
        } else {
            val minutesAgo = ((Instant.now().epochSecond - last.epochSecond) / 60).coerceAtLeast(0)
            when {
                minutesAgo < 1 -> "Synced just now"
                minutesAgo < 60 -> "Synced ${minutesAgo}m ago"
                else -> "Synced ${minutesAgo / 60}h ago"
            }
        }
    }
}
