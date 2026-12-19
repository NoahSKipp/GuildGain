package com.guildgain.app.ui.auth

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guildgain.app.core.auth.AuthManager
import com.guildgain.app.core.auth.AuthSessionState
import com.guildgain.app.core.auth.ServerConfig
import com.guildgain.app.core.auth.TokenStorage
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
) : ViewModel() {

    val sessionState: StateFlow<AuthSessionState> = authManager.sessionState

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

    fun saveServerConfig(
        apiBaseUrl: String,
        authentikIssuerUrl: String,
        authentikClientId: String,
    ): Result<Unit> = runCatching {
        val trimmedApi = apiBaseUrl.trim()
        val trimmedIssuer = authentikIssuerUrl.trim()
        val trimmedClientId = authentikClientId.trim()

        val parsedApi = trimmedApi.toHttpUrlOrNull()
        require(parsedApi != null && (parsedApi.scheme == "http" || parsedApi.scheme == "https")) {
            "API Server URL must start with http:// or https://"
        }
        val parsedIssuer = trimmedIssuer.toHttpUrlOrNull()
        require(parsedIssuer != null && (parsedIssuer.scheme == "http" || parsedIssuer.scheme == "https")) {
            "Authentik Issuer URL must start with http:// or https://"
        }
        require(trimmedClientId.isNotBlank()) {
            "Authentik Client ID cannot be empty"
        }

        val updated = ServerConfig(
            apiBaseUrl = trimmedApi,
            authentikIssuerUrl = trimmedIssuer,
            authentikClientId = trimmedClientId,
        )
        tokenStorage.saveServerConfig(updated)
        _serverConfig.value = tokenStorage.getServerConfig()
        _error.value = null
    }.onFailure {
        _error.value = it.message ?: "Invalid server configuration"
    }

    suspend fun prepareLoginIntent(): Result<Intent> {
        _isLoading.value = true
        _error.value = null
        return runCatching { authManager.createAuthorizationIntent() }
            .onFailure {
                _error.value = it.message ?: "Unable to reach Authentik server"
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
                    _error.value = it.message ?: "Authentication failed"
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
