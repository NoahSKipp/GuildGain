package com.guildgain.app.core.auth

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.guildgain.app.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import net.openid.appauth.AuthState
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

data class ServerConfig(
    val apiBaseUrl: String,
    val authentikIssuerUrl: String,
    val authentikClientId: String,
)

object RuntimeServerConfig {
    @Volatile
    var apiBaseUrl: String = BuildConfig.API_BASE_URL
}

@Singleton
class TokenStorage @Inject constructor(
    @ApplicationContext context: Context,
) {
    @Suppress("DEPRECATION")
    private val prefs: SharedPreferences = run {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            PREFS_FILE,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    init {
        RuntimeServerConfig.apiBaseUrl = getApiBaseUrl()
    }

    fun getServerConfig(): ServerConfig = ServerConfig(
        apiBaseUrl = getApiBaseUrl(),
        authentikIssuerUrl = getAuthentikIssuerUrl(),
        authentikClientId = getAuthentikClientId(),
    )

    fun saveServerConfig(config: ServerConfig) {
        val normalizedApi = normalizeBaseUrl(config.apiBaseUrl)
        val normalizedIssuer = normalizeBaseUrl(config.authentikIssuerUrl)
        val trimmedClientId = config.authentikClientId.trim()
        prefs.edit()
            .putString(KEY_API_BASE_URL, normalizedApi)
            .putString(KEY_AUTHENTIK_ISSUER_URL, normalizedIssuer)
            .putString(KEY_AUTHENTIK_CLIENT_ID, trimmedClientId)
            .apply()
        RuntimeServerConfig.apiBaseUrl = normalizedApi
    }

    fun getApiBaseUrl(): String =
        normalizeBaseUrl(prefs.getString(KEY_API_BASE_URL, null)?.takeIf { it.isNotBlank() } ?: BuildConfig.API_BASE_URL)

    fun getAuthentikIssuerUrl(): String =
        normalizeBaseUrl(prefs.getString(KEY_AUTHENTIK_ISSUER_URL, null)?.takeIf { it.isNotBlank() } ?: BuildConfig.AUTHENTIK_ISSUER_URL)

    fun getAuthentikClientId(): String =
        prefs.getString(KEY_AUTHENTIK_CLIENT_ID, null)?.takeIf { it.isNotBlank() } ?: BuildConfig.AUTHENTIK_CLIENT_ID

    private fun normalizeBaseUrl(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
    }

    fun saveAuthState(authState: AuthState) {
        prefs.edit()
            .putString(KEY_AUTH_STATE, authState.jsonSerializeString())
            .apply()
    }

    fun loadAuthState(): AuthState? {
        val raw = prefs.getString(KEY_AUTH_STATE, null) ?: return null
        return runCatching { AuthState.jsonDeserialize(raw) }.getOrNull()
    }

    fun clearAuthState() {
        prefs.edit().remove(KEY_AUTH_STATE).apply()
    }

    fun getLastHealthSync(): Instant? {
        val raw = prefs.getString(KEY_LAST_HEALTH_SYNC, null) ?: return null
        return runCatching { Instant.parse(raw) }.getOrNull()
    }

    fun setLastHealthSync(instant: Instant) {
        prefs.edit().putString(KEY_LAST_HEALTH_SYNC, instant.toString()).apply()
    }

    fun isDarkThemePreferred(): Boolean? {
        if (!prefs.contains(KEY_DARK_THEME)) return null
        return prefs.getBoolean(KEY_DARK_THEME, true)
    }

    fun setDarkThemePreferred(dark: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_THEME, dark).apply()
    }

    fun hasCompletedOnboarding(): Boolean =
        prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)

    fun setOnboardingCompleted(completed: Boolean) {
        prefs.edit().putBoolean(KEY_ONBOARDING_COMPLETED, completed).apply()
    }

    private companion object {
        const val PREFS_FILE = "guildgain_secure_store"
        const val KEY_AUTH_STATE = "oidc_auth_state"
        const val KEY_LAST_HEALTH_SYNC = "last_health_sync_iso"
        const val KEY_DARK_THEME = "dark_theme_preferred"
        const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        const val KEY_API_BASE_URL = "server_api_base_url"
        const val KEY_AUTHENTIK_ISSUER_URL = "server_authentik_issuer_url"
        const val KEY_AUTHENTIK_CLIENT_ID = "server_authentik_client_id"
    }
}
