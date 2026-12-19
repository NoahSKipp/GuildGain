package com.guildgain.app.core.auth

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.guildgain.app.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import net.openid.appauth.AuthState
import net.openid.appauth.AuthorizationException
import net.openid.appauth.AuthorizationRequest
import net.openid.appauth.AuthorizationResponse
import net.openid.appauth.AuthorizationService
import net.openid.appauth.AuthorizationServiceConfiguration
import net.openid.appauth.ResponseTypeValues
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed class AuthSessionState {
    data object Unauthenticated : AuthSessionState()
    data class Authenticated(
        val accessToken: String?,
        val issuerUrl: String,
        val tokenExpiresAtMillis: Long?,
    ) : AuthSessionState()
}

@Singleton
class AuthManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val tokenStorage: TokenStorage,
) {
    private val authService = AuthorizationService(context)
    private var currentAuthState: AuthState? = tokenStorage.loadAuthState()

    private val _sessionState = MutableStateFlow(computeSessionState())
    val sessionState: StateFlow<AuthSessionState> = _sessionState.asStateFlow()

    val isAuthenticated: Boolean
        get() = _sessionState.value is AuthSessionState.Authenticated

    private fun computeSessionState(): AuthSessionState {
        val localToken = tokenStorage.getLocalAccessToken()
        val localExp = tokenStorage.getLocalExpiresAtMillis()
        if (!localToken.isNullOrBlank() && localExp > System.currentTimeMillis() + 30_000L) {
            return AuthSessionState.Authenticated(
                accessToken = localToken,
                issuerUrl = tokenStorage.getApiBaseUrl(),
                tokenExpiresAtMillis = localExp,
            )
        }
        val state = currentAuthState
        return if (state != null && state.isAuthorized) {
            AuthSessionState.Authenticated(
                accessToken = state.accessToken,
                issuerUrl = tokenStorage.getAuthentikIssuerUrl(),
                tokenExpiresAtMillis = state.accessTokenExpirationTime,
            )
        } else {
            AuthSessionState.Unauthenticated
        }
    }

    fun saveLocalSession(accessToken: String, refreshToken: String?, expiresInSeconds: Long) {
        val expiresAtMillis = System.currentTimeMillis() + (expiresInSeconds * 1000L)
        currentAuthState = null
        tokenStorage.saveLocalTokens(accessToken, refreshToken, expiresAtMillis)
        _sessionState.value = AuthSessionState.Authenticated(
            accessToken = accessToken,
            issuerUrl = tokenStorage.getApiBaseUrl(),
            tokenExpiresAtMillis = expiresAtMillis,
        )
    }

    suspend fun createAuthorizationIntent(): Intent {
        val issuerUrl = tokenStorage.getAuthentikIssuerUrl()
        val clientId = tokenStorage.getAuthentikClientId()
        require(issuerUrl.isNotBlank() && clientId.isNotBlank()) {
            "Authentik OIDC is not configured on this server."
        }
        val serviceConfig = suspendCancellableCoroutine { cont ->
            AuthorizationServiceConfiguration.fetchFromIssuer(
                Uri.parse(issuerUrl),
            ) { config, ex ->
                if (config != null) {
                    cont.resume(config)
                } else {
                    cont.resumeWithException(
                        ex ?: IllegalStateException("Failed to discover Authentik OIDC configuration"),
                    )
                }
            }
        }

        val request = AuthorizationRequest.Builder(
            serviceConfig,
            clientId,
            ResponseTypeValues.CODE,
            Uri.parse(BuildConfig.AUTHENTIK_REDIRECT_URI),
        )
            .setScopes("openid", "profile", "email", "offline_access")
            .build()

        return authService.getAuthorizationRequestIntent(request)
    }

    suspend fun handleAuthorizationResponse(data: Intent): Result<Unit> = runCatching {
        val response = AuthorizationResponse.fromIntent(data)
        val exception = AuthorizationException.fromIntent(data)
        if (exception != null) throw exception
        if (response == null) throw IllegalStateException("Missing OIDC authorization response")

        val state = AuthState(response, exception)
        val tokenResponse = suspendCancellableCoroutine { cont ->
            authService.performTokenRequest(response.createTokenExchangeRequest()) { tokenResp, tokenEx ->
                if (tokenResp != null) {
                    cont.resume(tokenResp)
                } else {
                    cont.resumeWithException(
                        tokenEx ?: IllegalStateException("Token exchange failed"),
                    )
                }
            }
        }

        state.update(tokenResponse, null)
        currentAuthState = state
        tokenStorage.saveAuthState(state)
        _sessionState.value = computeSessionState()
    }

    suspend fun getFreshAccessToken(): String? {
        val localToken = tokenStorage.getLocalAccessToken()
        val localExp = tokenStorage.getLocalExpiresAtMillis()
        if (!localToken.isNullOrBlank() && localExp > System.currentTimeMillis() + 30_000L) {
            return localToken
        }

        val state = currentAuthState ?: return null
        if (!state.isAuthorized) return null

        return runCatching {
            suspendCancellableCoroutine { cont ->
                state.performActionWithFreshTokens(authService) { accessToken, _, ex ->
                    if (ex != null) {
                        cont.resumeWithException(ex)
                    } else {
                        tokenStorage.saveAuthState(state)
                        _sessionState.value = computeSessionState()
                        cont.resume(accessToken)
                    }
                }
            }
        }.getOrNull()
    }

    fun signOut() {
        currentAuthState = null
        tokenStorage.clearAuthState()
        tokenStorage.clearLocalTokens()
        _sessionState.value = AuthSessionState.Unauthenticated
    }
}
