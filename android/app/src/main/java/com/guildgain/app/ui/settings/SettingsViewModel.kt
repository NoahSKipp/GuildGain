package com.guildgain.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guildgain.app.core.auth.AuthManager
import com.guildgain.app.core.auth.AuthSessionState
import com.guildgain.app.core.auth.ServerConfig
import com.guildgain.app.core.auth.TokenStorage
import com.guildgain.app.core.health.HealthSyncScheduler
import com.guildgain.app.core.network.dto.MeResponseDto
import com.guildgain.app.core.network.dto.UpdateUserPreferencesRequestDto
import com.guildgain.app.core.network.toUserErrorMessage
import com.guildgain.app.core.prefs.AppSettingsState
import com.guildgain.app.core.prefs.AppSettingsStore
import com.guildgain.app.core.prefs.ThemeMode
import com.guildgain.app.core.prefs.UnitSystem
import com.guildgain.app.core.prefs.WeekStartDay
import com.guildgain.app.core.update.AppUpdateManager
import com.guildgain.app.core.update.AppUpdateState
import com.guildgain.app.core.update.ReleaseUpdateInfo
import com.guildgain.app.data.repository.GuildGainRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: GuildGainRepository,
    private val appSettingsStore: AppSettingsStore,
    private val authManager: AuthManager,
    private val tokenStorage: TokenStorage,
    private val healthSyncScheduler: HealthSyncScheduler,
    private val appUpdateManager: AppUpdateManager,
) : ViewModel() {

    val settings: StateFlow<AppSettingsState> = appSettingsStore.settings
    val sessionState: StateFlow<AuthSessionState> = authManager.sessionState
    val updateState: StateFlow<AppUpdateState> = appUpdateManager.state
    val requiredHealthPermissions: Set<String> = repository.requiredHealthPermissions()

    fun setDailyRecap(enabled: Boolean) {
        appSettingsStore.setDailyRecap(enabled)
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        appSettingsStore.setAutoCheckUpdates(enabled)
    }

    fun checkForUpdatesNow() {
        viewModelScope.launch {
            appUpdateManager.checkForUpdates(manual = true)
            when (val s = appUpdateManager.state.value) {
                is AppUpdateState.UpToDate -> _message.value = "You're on the latest version"
                is AppUpdateState.Error -> _message.value = s.message
                else -> Unit
            }
        }
    }

    fun downloadUpdate(info: ReleaseUpdateInfo) {
        viewModelScope.launch {
            appUpdateManager.downloadUpdate(info)
        }
    }

    fun installReadyApk() {
        appUpdateManager.installReadyApk()
    }

    private val _serverConfig = MutableStateFlow(tokenStorage.getServerConfig())
    val serverConfig: StateFlow<ServerConfig> = _serverConfig.asStateFlow()

    private val _me = MutableStateFlow<MeResponseDto?>(null)
    val me: StateFlow<MeResponseDto?> = _me.asStateFlow()

    private val _hasHealthPermissions = MutableStateFlow(false)
    val hasHealthPermissions: StateFlow<Boolean> = _hasHealthPermissions.asStateFlow()

    private val _lastSyncLabel = MutableStateFlow("Not synced yet")
    val lastSyncLabel: StateFlow<String> = _lastSyncLabel.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        refresh()
    }

    private val _showGuildBoard = MutableStateFlow(true)
    val showGuildBoard: StateFlow<Boolean> = _showGuildBoard.asStateFlow()

    private val _shareProgressPhotos = MutableStateFlow(true)
    val shareProgressPhotos: StateFlow<Boolean> = _shareProgressPhotos.asStateFlow()

    fun setShowGuildBoard(show: Boolean) {
        _showGuildBoard.value = show
        viewModelScope.launch {
            repository.updateUserPreferences(UpdateUserPreferencesRequestDto(showGuildBoard = show))
                .onSuccess { _message.value = if (show) "Guild board is on" else "Guild board hidden" }
                .onFailure { _message.value = it.toUserErrorMessage("Unable to save preference") }
        }
    }

    fun setShareProgressPhotos(share: Boolean) {
        _shareProgressPhotos.value = share
        viewModelScope.launch {
            repository.updateUserPreferences(UpdateUserPreferencesRequestDto(shareProgressPhotos = share))
                .onSuccess {
                    _message.value = if (share) "Progress photos are shared to your guild by default" else "Progress photos stay private by default"
                }
                .onFailure { _message.value = it.toUserErrorMessage("Unable to save preference") }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _serverConfig.value = tokenStorage.getServerConfig()
            repository.getMe().onSuccess {
                _me.value = it
                it.user.preferences?.let { prefs ->
                    _showGuildBoard.value = prefs.showGuildBoard
                    _shareProgressPhotos.value = prefs.shareProgressPhotos
                }
            }
            _hasHealthPermissions.value = repository.hasAllHealthPermissions()
            updateLastSyncLabel()
        }
    }

    fun setWeekStartsOn(day: WeekStartDay) {
        appSettingsStore.setWeekStartsOn(day)
        viewModelScope.launch {
            repository.updateUserPreferences(
                UpdateUserPreferencesRequestDto(weekStartsOn = day.name),
            ).onSuccess {
                _message.value = "Weeks now start on ${if (day == WeekStartDay.SUNDAY) "Sunday" else "Monday"}"
            }.onFailure {
                _message.value = it.toUserErrorMessage("Saved locally — unable to sync preference")
            }
        }
    }

    fun setUnitSystem(system: UnitSystem) {
        appSettingsStore.setUnitSystem(system)
        viewModelScope.launch {
            repository.updateUserPreferences(
                UpdateUserPreferencesRequestDto(unitSystem = system.name),
            ).onSuccess {
                _message.value = "Units set to ${if (system == UnitSystem.IMPERIAL) "Imperial (mi, lb)" else "Metric (km, kg)"}"
            }.onFailure {
                _message.value = it.toUserErrorMessage("Saved locally — unable to sync preference")
            }
        }
    }

    fun setDefaultLeaderboardScope(scope: String) {
        appSettingsStore.setDefaultLeaderboardScope(scope)
        val label = when (scope) {
            "all_time" -> "All-time"
            "streaks" -> "Streaks"
            else -> "Monthly"
        }
        viewModelScope.launch {
            repository.updateUserPreferences(
                UpdateUserPreferencesRequestDto(defaultLeaderboardScope = scope),
            ).onSuccess {
                _message.value = "Default leaderboard set to $label"
            }.onFailure {
                _message.value = it.toUserErrorMessage("Saved locally — unable to sync preference")
            }
        }
    }

    fun saveDailyGoals(steps: Int, activeMinutes: Int) {
        if (steps !in 1_000..100_000) {
            _message.value = "Daily steps goal must be between 1,000 and 100,000."
            return
        }
        if (activeMinutes !in 5..600) {
            _message.value = "Active minutes goal must be between 5 and 600."
            return
        }
        appSettingsStore.setDailyGoals(steps, activeMinutes)
        viewModelScope.launch {
            _isSaving.value = true
            repository.updateUserPreferences(
                UpdateUserPreferencesRequestDto(
                    dailyStepsGoal = steps,
                    dailyActiveMinutesGoal = activeMinutes,
                ),
            ).onSuccess {
                _message.value = "Daily goals saved"
            }.onFailure {
                _message.value = it.toUserErrorMessage("Saved locally — unable to sync daily goals")
            }
            _isSaving.value = false
        }
    }

    fun setUseSystemAccent(enabled: Boolean) {
        appSettingsStore.setUseSystemAccent(enabled)
    }

    fun setThemeMode(mode: ThemeMode) {
        appSettingsStore.setThemeMode(mode)
    }

    fun setBackgroundSyncEnabled(enabled: Boolean) {
        appSettingsStore.setBackgroundSyncEnabled(enabled)
        healthSyncScheduler.applySchedule(
            enabled = enabled,
            intervalHours = settings.value.backgroundSyncIntervalHours,
        )
        _message.value = if (enabled) "Background sync enabled" else "Background sync paused"
    }

    fun setBackgroundSyncIntervalHours(hours: Int) {
        appSettingsStore.setBackgroundSyncIntervalHours(hours)
        healthSyncScheduler.applySchedule(
            enabled = settings.value.backgroundSyncEnabled,
            intervalHours = hours,
        )
        _message.value = "Sync frequency set to every ${hours}h"
    }

    fun setAutoSyncOnOpen(enabled: Boolean) {
        appSettingsStore.setAutoSyncOnOpen(enabled)
    }

    fun syncHealthNow() {
        viewModelScope.launch {
            _isSaving.value = true
            repository.syncHealthConnect()
                .onSuccess { res ->
                    _message.value = if (res.inserted > 0) {
                        "Synced ${res.inserted} new records"
                    } else {
                        "Up to date (${res.skippedDuplicates} skipped)"
                    }
                    updateLastSyncLabel()
                }
                .onFailure {
                    _message.value = it.toUserErrorMessage("Health Connect sync failed")
                }
            _isSaving.value = false
        }
    }

    fun saveProfile(displayName: String, username: String) {
        val cleanName = displayName.trim()
        val cleanUsername = username.trim()
        if (cleanName.isEmpty() || cleanUsername.length < 3) {
            _message.value = "Display name is required and username must be 3+ characters."
            return
        }
        viewModelScope.launch {
            _isSaving.value = true
            repository.updateProfile(cleanName, cleanUsername)
                .onSuccess {
                    _message.value = "Profile updated"
                    refresh()
                }
                .onFailure {
                    _message.value = it.toUserErrorMessage("Failed to update profile")
                }
            _isSaving.value = false
        }
    }

    fun clearOfflineCache() {
        viewModelScope.launch {
            _isSaving.value = true
            repository.clearLocalCache()
            repository.refreshDashboard()
            repository.refreshGuilds()
            _message.value = "Cache cleared and refreshed"
            _isSaving.value = false
        }
    }

    fun clearMessage() {
        _message.value = null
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
