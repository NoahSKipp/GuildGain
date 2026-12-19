package com.guildgain.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guildgain.app.core.database.CachedActivityEntity
import com.guildgain.app.core.database.CachedCompetitionEntity
import com.guildgain.app.core.database.CachedUserEntity
import com.guildgain.app.core.health.HealthConnectAvailability
import com.guildgain.app.data.repository.GuildGainRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: GuildGainRepository,
) : ViewModel() {

    val user: StateFlow<CachedUserEntity?> = repository.cachedUser
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val activeCompetitions: StateFlow<List<CachedCompetitionEntity>> = repository.cachedCompetitions
        .map { list -> list.filter { it.status == "ACTIVE" } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentActivities: StateFlow<List<CachedActivityEntity>> = repository.cachedActivities
        .map { list -> list.sortedByDescending { it.recordedAt }.take(6) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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
        refresh(syncHealth = false)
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
                        _syncMessage.value = it.message ?: "Unable to sync Health Connect"
                    }
            }

            repository.refreshDashboard()
            updateLastSyncLabel()
            _isRefreshing.value = false
            _isInitialLoading.value = false
        }
    }

    fun logStrengthVolume(exerciseName: String, sets: Int, reps: Int, weightKg: Double) {
        viewModelScope.launch {
            repository.logManualStrengthVolume(null, exerciseName, sets, reps, weightKg)
                .onSuccess { _syncMessage.value = "Logged $exerciseName" }
                .onFailure { _syncMessage.value = it.message ?: "Failed to log workout" }
        }
    }

    fun clearSyncMessage() {
        _syncMessage.value = null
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
