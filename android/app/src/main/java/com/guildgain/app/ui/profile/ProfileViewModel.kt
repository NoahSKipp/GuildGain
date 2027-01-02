package com.guildgain.app.ui.profile

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guildgain.app.core.network.dto.NotificationDto
import com.guildgain.app.core.database.CachedActivityEntity
import com.guildgain.app.core.network.dto.MeResponseDto
import com.guildgain.app.core.network.dto.XpLedgerEntryDto
import com.guildgain.app.core.network.toUserErrorMessage
import com.guildgain.app.core.prefs.AppSettingsState
import com.guildgain.app.core.prefs.AppSettingsStore
import com.guildgain.app.data.repository.GuildGainRepository
import com.guildgain.app.ui.components.LoggedEntry
import com.guildgain.app.ui.components.loggedStrength
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val repository: GuildGainRepository,
    appSettingsStore: AppSettingsStore,
) : ViewModel() {

    val appSettings: StateFlow<AppSettingsState> = appSettingsStore.settings
    val cachedActivities: StateFlow<List<CachedActivityEntity>> = repository.cachedActivities
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _me = MutableStateFlow<MeResponseDto?>(null)
    val me: StateFlow<MeResponseDto?> = _me.asStateFlow()

    private val _xpHistory = MutableStateFlow<List<XpLedgerEntryDto>>(emptyList())
    val xpHistory: StateFlow<List<XpLedgerEntryDto>> = _xpHistory.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _logged = MutableStateFlow<LoggedEntry?>(null)
    val logged: StateFlow<LoggedEntry?> = _logged.asStateFlow()

    private val _notifications = MutableStateFlow<List<NotificationDto>>(emptyList())
    val notifications: StateFlow<List<NotificationDto>> = _notifications.asStateFlow()

    private val _unreadCount = MutableStateFlow(0)
    val unreadCount: StateFlow<Int> = _unreadCount.asStateFlow()

    fun markNotificationsRead() {
        viewModelScope.launch {
            repository.markNotificationsRead().onSuccess {
                _unreadCount.value = 0
                _notifications.value = _notifications.value.map { it.copy(read = true) }
            }
        }
    }

    /** Separate from [refresh]: likes and comments arrive while the member is elsewhere. */
    fun refreshNotifications() {
        viewModelScope.launch {
            repository.getNotifications().onSuccess {
                _notifications.value = it.notifications
                _unreadCount.value = it.unreadCount
            }
        }
    }

    /** Called each time Profile shows: the name, XP and streak change on other screens. */
    fun refresh() {
        viewModelScope.launch { repository.getMe().onSuccess { _me.value = it } }
        viewModelScope.launch { repository.getXpHistory().onSuccess { _xpHistory.value = it } }
    }

    /** A lift logged from Recent logs, not tied to a challenge. */
    fun logStrengthVolume(exerciseName: String, sets: Int, reps: Int, weightKg: Double) {
        viewModelScope.launch {
            repository.logManualStrengthVolume(null, exerciseName, sets, reps, weightKg)
                .onSuccess { id ->
                    _logged.value = LoggedEntry(
                        id,
                        loggedStrength(exerciseName, sets, reps, weightKg, appSettings.value.unitSystem),
                    )
                }
                .onFailure { _message.value = it.toUserErrorMessage("Failed to log workout") }
        }
    }

    fun undoLog(entry: LoggedEntry) {
        viewModelScope.launch {
            repository.deleteActivity(entry.activityId)
                .onSuccess { _message.value = "Removed" }
                .onFailure { _message.value = it.toUserErrorMessage("Unable to remove session") }
        }
    }

    fun clearLogged() {
        _logged.value = null
    }

    fun uploadAvatar(uri: Uri) {
        viewModelScope.launch {
            repository.uploadUserAvatar(uri)
                .onSuccess {
                    _message.value = "Avatar updated!"
                    refresh()
                }
                .onFailure { _message.value = it.toUserErrorMessage("Avatar upload failed") }
        }
    }

    fun clearMessage() {
        _message.value = null
    }
}
