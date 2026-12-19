package com.guildgain.app.ui.auth

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guildgain.app.core.auth.AuthManager
import com.guildgain.app.core.auth.AuthSessionState
import com.guildgain.app.core.auth.ServerConfig
import com.guildgain.app.core.auth.TokenStorage
import com.guildgain.app.core.auth.normalizeServerBaseUrl
import com.guildgain.app.core.network.toUserErrorMessage
import com.guildgain.app.core.prefs.AppSettingsStore
import com.guildgain.app.core.update.AppUpdateManager
import com.guildgain.app.core.update.AppUpdateState
import com.guildgain.app.core.update.ReleaseUpdateInfo
import com.guildgain.app.data.repository.GuildGainRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import javax.inject.Inject

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authManager: AuthManager,
    private val repository: GuildGainRepository,
    private val tokenStorage: TokenStorage,
    private val appSettingsStore: AppSettingsStore,
    private val appUpdateManager: AppUpdateManager,
) : ViewModel() {

    val sessionState: StateFlow<AuthSessionState> = authManager.sessionState
    val updateState: StateFlow<AppUpdateState> = appUpdateManager.state
    val updatePromptVisible: StateFlow<Boolean> = appUpdateManager.promptVisible

    fun maybeAutoCheckForUpdates() {
        if (!appSettingsStore.settings.value.autoCheckUpdates) return
        viewModelScope.launch {
            appUpdateManager.checkForUpdates(manual = false)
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

    fun dismissUpdatePrompt() {
        appUpdateManager.dismissPrompt()
    }

    private val _serverConfig = MutableStateFlow(tokenStorage.getServerConfig())
    val serverConfig: StateFlow<ServerConfig> = _serverConfig.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _onboardingCompleted = MutableStateFlow(tokenStorage.hasCompletedOnboarding())
    val onboardingCompleted: StateFlow<Boolean> = _onboardingCompleted.asStateFlow()

    fun completeOnboarding() {
        tokenStorage.setOnboardingCompleted(true)
        _onboardingCompleted.value = true
    }

    fun resetOnboardingIfNeeded() {
        tokenStorage.setOnboardingCompleted(false)
        _onboardingCompleted.value = false
    }

    fun changeServer() {
        tokenStorage.markServerDisconnected()
        _serverConfig.value = tokenStorage.getServerConfig()
        _error.value = null
    }

    fun connectToServer(rawUrl: String) {
        val normalized = normalizeServerBaseUrl(rawUrl)
        val parsed = normalized.toHttpUrlOrNull()
        if (parsed == null || (parsed.scheme != "http" && parsed.scheme != "https")) {
            _error.value = "Enter a valid server address (e.g. https://guildgain.yourdomain.com)"
            return
        }

        _isLoading.value = true
        _error.value = null
        val previousUrl = tokenStorage.getApiBaseUrl()
        tokenStorage.saveApiBaseUrlOnly(normalized)

        viewModelScope.launch {
            repository.fetchServerConfig()
                .onSuccess { dto ->
                    val resolved = ServerConfig(
                        apiBaseUrl = normalized,
                        serverName = dto.serverName.ifBlank { dto.appName },
                        authMode = dto.authMode,
                        oidcEnabled = dto.oidcEnabled,
                        localAuthEnabled = dto.localAuthEnabled,
                        setupRequired = dto.setupRequired,
                        authentikIssuerUrl = dto.authentikIssuerUrl ?: "",
                        authentikClientId = dto.authentikAndroidClientId ?: dto.authentikClientId ?: "",
                        isConnected = true,
                    )
                    tokenStorage.saveServerConfig(resolved)
                    _serverConfig.value = tokenStorage.getServerConfig()
                    _error.value = null
                }
                .onFailure { ex ->
                    // Restore previous URL on failure so user isn't stuck with a typo
                    if (previousUrl.isNotBlank()) {
                        tokenStorage.saveApiBaseUrlOnly(previousUrl)
                    }
                    _error.value = "Could not connect to $normalized — ${ex.toUserErrorMessage("check URL and network")}"
                }
            _isLoading.value = false
        }
    }

    fun loginLocal(username: String, password: String) {
        if (username.isBlank() || password.isBlank()) {
            _error.value = "Enter your username and password."
            return
        }
        _isLoading.value = true
        _error.value = null
        viewModelScope.launch {
            repository.loginLocal(username, password)
                .onSuccess { res ->
                    authManager.saveLocalSession(res.accessToken, res.refreshToken, res.expiresIn)
                    repository.refreshDashboard()
                    repository.refreshGuilds()
                }
                .onFailure { ex ->
                    _error.value = ex.toUserErrorMessage("Invalid username or password.")
                }
            _isLoading.value = false
        }
    }

    fun registerLocal(username: String, displayName: String, password: String) {
        if (username.trim().length < 3 || password.length < 8) {
            _error.value = "Username must be 3+ chars and password 8+ chars."
            return
        }
        _isLoading.value = true
        _error.value = null
        viewModelScope.launch {
            repository.registerLocal(username, displayName.ifBlank { username }, password)
                .onSuccess { res ->
                    authManager.saveLocalSession(res.accessToken, res.refreshToken, res.expiresIn)
                    repository.refreshDashboard()
                    repository.refreshGuilds()
                }
                .onFailure { ex ->
                    _error.value = ex.toUserErrorMessage("Unable to create account.")
                }
            _isLoading.value = false
        }
    }

    suspend fun prepareLoginIntent(): Result<Intent> {
        _isLoading.value = true
        _error.value = null
        return runCatching { authManager.createAuthorizationIntent() }
            .onFailure {
                _error.value = it.toUserErrorMessage("Unable to reach Authentik server")
                _isLoading.value = false
            }
    }

    fun handleAuthResult(intent: Intent?) {
        if (intent == null) {
            _isLoading.value = false
            _error.value = "Sign-in was cancelled"
            return
        }
        viewModelScope.launch {
            authManager.handleAuthorizationResponse(intent)
                .onSuccess {
                    repository.refreshDashboard()
                    repository.refreshGuilds()
                }
                .onFailure {
                    _error.value = it.toUserErrorMessage("Authentication failed")
                }
            _isLoading.value = false
        }
    }

    fun signOut() {
        viewModelScope.launch {
            authManager.signOut()
            repository.clearLocalCache()
        }
    }

    fun clearError() {
        _error.value = null
    }
}
