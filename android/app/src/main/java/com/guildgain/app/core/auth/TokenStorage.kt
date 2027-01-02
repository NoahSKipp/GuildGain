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
    val serverName: String = "GuildGain",
    val authMode: String = "LOCAL_AND_OIDC",
    val oidcEnabled: Boolean = false,
    val localAuthEnabled: Boolean = true,
    val setupRequired: Boolean = false,
    val authentikIssuerUrl: String = "",
    val authentikClientId: String = "",
    val isConnected: Boolean = false,
)

object RuntimeServerConfig {
    @Volatile
    var apiBaseUrl: String = BuildConfig.API_BASE_URL
}

/**
 * Pure helper normalizing a user-entered GuildGain web server URL.
 * - Trims whitespace and guarantees trailing `/`.
 * - Adds `http://` for localhost/LAN IP literals, `https://` for domain names.
 */
fun normalizeServerBaseUrl(raw: String): String {
    var trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    if (!trimmed.startsWith("http://", ignoreCase = true) && !trimmed.startsWith("https://", ignoreCase = true)) {
        val hostPart = trimmed.substringBefore("/").substringBefore(":").lowercase()
        val isLocal = hostPart == "localhost" ||
            hostPart == "127.0.0.1" ||
            hostPart == "10.0.2.2" ||
            hostPart.startsWith("192.168.") ||
            hostPart.startsWith("10.") ||
            hostPart.endsWith(".local") ||
            Regex("^172\\.(1[6-9]|2[0-9]|3[0-1])\\.").containsMatchIn(hostPart)
        trimmed = if (isLocal) "http://$trimmed" else "https://$trimmed"
    }
    return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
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
        RuntimeServerConfig.apiBaseUrl = normalizeServerBaseUrl(
            prefs.getString(KEY_API_BASE_URL, null)?.takeIf { it.isNotBlank() } ?: BuildConfig.API_BASE_URL,
        )
    }

    fun getServerConfig(): ServerConfig = ServerConfig(
        apiBaseUrl = getApiBaseUrl(),
        serverName = prefs.getString(KEY_SERVER_NAME, null)?.takeIf { it.isNotBlank() } ?: "GuildGain",
        authMode = prefs.getString(KEY_AUTH_MODE, null) ?: "LOCAL_AND_OIDC",
        oidcEnabled = prefs.getBoolean(KEY_OIDC_ENABLED, false),
        localAuthEnabled = prefs.getBoolean(KEY_LOCAL_AUTH_ENABLED, true),
        setupRequired = prefs.getBoolean(KEY_SETUP_REQUIRED, false),
        authentikIssuerUrl = getAuthentikIssuerUrl(),
        authentikClientId = getAuthentikClientId(),
        isConnected = prefs.getBoolean(KEY_SERVER_CONNECTED, false),
    )

    fun saveApiBaseUrlOnly(rawUrl: String): String {
        val normalized = normalizeServerBaseUrl(rawUrl)
        prefs.edit().putString(KEY_API_BASE_URL, normalized).apply()
        RuntimeServerConfig.apiBaseUrl = normalized
        return normalized
    }

    fun saveServerConfig(config: ServerConfig) {
        val normalizedApi = normalizeServerBaseUrl(config.apiBaseUrl)
        val normalizedIssuer = if (config.authentikIssuerUrl.isNotBlank()) {
            normalizeServerBaseUrl(config.authentikIssuerUrl)
        } else {
            ""
        }
        val trimmedClientId = config.authentikClientId.trim()
        prefs.edit()
            .putString(KEY_API_BASE_URL, normalizedApi)
            .putString(KEY_SERVER_NAME, config.serverName.ifBlank { "GuildGain" })
            .putString(KEY_AUTH_MODE, config.authMode)
            .putBoolean(KEY_OIDC_ENABLED, config.oidcEnabled)
            .putBoolean(KEY_LOCAL_AUTH_ENABLED, config.localAuthEnabled)
            .putBoolean(KEY_SETUP_REQUIRED, config.setupRequired)
            .putString(KEY_AUTHENTIK_ISSUER_URL, normalizedIssuer)
            .putString(KEY_AUTHENTIK_CLIENT_ID, trimmedClientId)
            .putBoolean(KEY_SERVER_CONNECTED, config.isConnected)
            .apply()
        RuntimeServerConfig.apiBaseUrl = normalizedApi
    }

    fun markServerDisconnected() {
        prefs.edit().putBoolean(KEY_SERVER_CONNECTED, false).apply()
    }

    /** Every request asks for this, so it comes from memory instead of being decrypted each time. */
    fun getApiBaseUrl(): String = RuntimeServerConfig.apiBaseUrl

    fun getAuthentikIssuerUrl(): String =
        prefs.getString(KEY_AUTHENTIK_ISSUER_URL, null)?.takeIf { it.isNotBlank() }
            ?.let { normalizeServerBaseUrl(it) }
            ?: BuildConfig.AUTHENTIK_ISSUER_URL.takeIf { it.isNotBlank() }?.let { normalizeServerBaseUrl(it) }
            ?: ""

    fun getAuthentikClientId(): String =
        prefs.getString(KEY_AUTHENTIK_CLIENT_ID, null)?.takeIf { it.isNotBlank() }
            ?: BuildConfig.AUTHENTIK_CLIENT_ID

    fun saveAuthState(authState: AuthState) {
        clearLocalTokens()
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

    fun saveLocalTokens(accessToken: String, refreshToken: String?, expiresAtMillis: Long) {
        clearAuthState()
        prefs.edit()
            .putString(KEY_LOCAL_ACCESS_TOKEN, accessToken)
            .putString(KEY_LOCAL_REFRESH_TOKEN, refreshToken)
            .putLong(KEY_LOCAL_EXPIRES_AT, expiresAtMillis)
            .apply()
    }

    fun getLocalAccessToken(): String? = prefs.getString(KEY_LOCAL_ACCESS_TOKEN, null)
    fun getLocalExpiresAtMillis(): Long = prefs.getLong(KEY_LOCAL_EXPIRES_AT, 0L)

    fun clearLocalTokens() {
        prefs.edit()
            .remove(KEY_LOCAL_ACCESS_TOKEN)
            .remove(KEY_LOCAL_REFRESH_TOKEN)
            .remove(KEY_LOCAL_EXPIRES_AT)
            .apply()
    }

    fun getLastHealthSync(): Instant? {
        val raw = prefs.getString(KEY_LAST_HEALTH_SYNC, null) ?: return null
        return runCatching { Instant.parse(raw) }.getOrNull()
    }

    fun setLastHealthSync(instant: Instant) {
        prefs.edit().putString(KEY_LAST_HEALTH_SYNC, instant.toString()).apply()
    }

    fun getThemeMode(): String {
        prefs.getString(KEY_THEME_MODE, null)?.let { return it }
        return if (prefs.contains(KEY_DARK_THEME)) {
            if (prefs.getBoolean(KEY_DARK_THEME, true)) "DARK" else "LIGHT"
        } else {
            "DARK"
        }
    }

    fun setThemeMode(mode: String) {
        val editor = prefs.edit().putString(KEY_THEME_MODE, mode)
        if (mode == "DARK") editor.putBoolean(KEY_DARK_THEME, true)
        if (mode == "LIGHT") editor.putBoolean(KEY_DARK_THEME, false)
        editor.apply()
    }

    fun getLook(): String? = prefs.getString(KEY_LOOK, null)

    fun setLook(look: String) {
        prefs.edit().putString(KEY_LOOK, look).apply()
    }

    fun isSystemAccentEnabled(): Boolean = prefs.getBoolean(KEY_SYSTEM_ACCENT, false)

    fun setSystemAccentEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SYSTEM_ACCENT, enabled).apply()
    }

    fun getWeekStartsOn(): String =
        prefs.getString(KEY_WEEK_STARTS_ON, null)?.takeIf { it == "SUNDAY" || it == "MONDAY" } ?: "MONDAY"

    fun setWeekStartsOn(value: String) {
        prefs.edit().putString(KEY_WEEK_STARTS_ON, if (value == "SUNDAY") "SUNDAY" else "MONDAY").apply()
    }

    fun getUnitSystem(): String =
        prefs.getString(KEY_UNIT_SYSTEM, null)?.takeIf { it == "IMPERIAL" || it == "METRIC" } ?: "METRIC"

    fun setUnitSystem(value: String) {
        prefs.edit().putString(KEY_UNIT_SYSTEM, if (value == "IMPERIAL") "IMPERIAL" else "METRIC").apply()
    }

    fun getDailyStepsGoal(): Int = prefs.getInt(KEY_DAILY_STEPS_GOAL, 10_000).coerceIn(1_000, 100_000)

    fun setDailyStepsGoal(value: Int) {
        prefs.edit().putInt(KEY_DAILY_STEPS_GOAL, value.coerceIn(1_000, 100_000)).apply()
    }

    fun getDailyActiveMinutesGoal(): Int = prefs.getInt(KEY_DAILY_ACTIVE_MINUTES_GOAL, 45).coerceIn(5, 600)

    fun setDailyActiveMinutesGoal(value: Int) {
        prefs.edit().putInt(KEY_DAILY_ACTIVE_MINUTES_GOAL, value.coerceIn(5, 600)).apply()
    }

    fun getDefaultLeaderboardScope(): String =
        prefs.getString(KEY_DEFAULT_LB_SCOPE, null)?.takeIf {
            it == "monthly" || it == "all_time" || it == "streaks"
        } ?: "monthly"

    fun setDefaultLeaderboardScope(value: String) {
        val normalized = if (value == "all_time" || value == "streaks") value else "monthly"
        prefs.edit().putString(KEY_DEFAULT_LB_SCOPE, normalized).apply()
    }

    fun isBackgroundSyncEnabled(): Boolean = prefs.getBoolean(KEY_BG_SYNC_ENABLED, true)

    fun setBackgroundSyncEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BG_SYNC_ENABLED, enabled).apply()
    }

    fun getBackgroundSyncIntervalHours(): Int =
        prefs.getInt(KEY_BG_SYNC_INTERVAL_HOURS, 1).let { if (it in setOf(1, 2, 4, 6)) it else 1 }

    fun setBackgroundSyncIntervalHours(hours: Int) {
        val safe = if (hours in setOf(1, 2, 4, 6)) hours else 1
        prefs.edit().putInt(KEY_BG_SYNC_INTERVAL_HOURS, safe).apply()
    }

    fun isAutoSyncOnOpenEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_SYNC_ON_OPEN, true)

    fun setAutoSyncOnOpenEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SYNC_ON_OPEN, enabled).apply()
    }

    fun isAutoCheckUpdatesEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_CHECK_UPDATES, true)

    fun setAutoCheckUpdatesEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_CHECK_UPDATES, enabled).apply()
    }

    fun isChallengeRemindersEnabled(): Boolean = prefs.getBoolean(KEY_CHALLENGE_REMINDERS, true)

    fun setChallengeRemindersEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CHALLENGE_REMINDERS, enabled).apply()
    }

    fun isDailyRecapEnabled(): Boolean = prefs.getBoolean(KEY_DAILY_RECAP, true)

    fun setDailyRecapEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DAILY_RECAP, enabled).apply()
    }

    fun getRecapShownDate(userId: String): String? = prefs.getString(KEY_RECAP_SHOWN + userId, null)

    fun setRecapShownDate(userId: String, date: String) {
        prefs.edit().putString(KEY_RECAP_SHOWN + userId, date).apply()
    }

    fun getDismissedUpdateKey(): String? = prefs.getString(KEY_DISMISSED_UPDATE_KEY, null)

    fun setDismissedUpdateKey(key: String?) {
        prefs.edit().putString(KEY_DISMISSED_UPDATE_KEY, key).apply()
    }

    fun hasCompletedOnboarding(): Boolean =
        prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)

    fun setOnboardingCompleted(completed: Boolean) {
        prefs.edit().putBoolean(KEY_ONBOARDING_COMPLETED, completed).apply()
    }

    private companion object {
        const val PREFS_FILE = "guildgain_secure_store"
        const val KEY_AUTH_STATE = "oidc_auth_state"
        const val KEY_LOCAL_ACCESS_TOKEN = "local_access_token"
        const val KEY_LOCAL_REFRESH_TOKEN = "local_refresh_token"
        const val KEY_LOCAL_EXPIRES_AT = "local_expires_at_ms"
        const val KEY_LAST_HEALTH_SYNC = "last_health_sync_iso"
        const val KEY_DARK_THEME = "dark_theme_preferred"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_LOOK = "look"
        const val KEY_SYSTEM_ACCENT = "system_accent"
        const val KEY_WEEK_STARTS_ON = "pref_week_starts_on"
        const val KEY_UNIT_SYSTEM = "pref_unit_system"
        const val KEY_DAILY_STEPS_GOAL = "pref_daily_steps_goal"
        const val KEY_DAILY_ACTIVE_MINUTES_GOAL = "pref_daily_active_minutes_goal"
        const val KEY_DEFAULT_LB_SCOPE = "pref_default_leaderboard_scope"
        const val KEY_BG_SYNC_ENABLED = "pref_bg_sync_enabled"
        const val KEY_BG_SYNC_INTERVAL_HOURS = "pref_bg_sync_interval_hours"
        const val KEY_AUTO_SYNC_ON_OPEN = "pref_auto_sync_on_open"
        const val KEY_AUTO_CHECK_UPDATES = "pref_auto_check_updates"
        const val KEY_DAILY_RECAP = "pref_daily_recap"
        const val KEY_CHALLENGE_REMINDERS = "pref_challenge_reminders"
        const val KEY_RECAP_SHOWN = "recap_shown_"
        const val KEY_DISMISSED_UPDATE_KEY = "dismissed_update_key"
        const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        const val KEY_API_BASE_URL = "server_api_base_url"
        const val KEY_SERVER_NAME = "server_display_name"
        const val KEY_AUTH_MODE = "server_auth_mode"
        const val KEY_OIDC_ENABLED = "server_oidc_enabled"
        const val KEY_LOCAL_AUTH_ENABLED = "server_local_auth_enabled"
        const val KEY_SETUP_REQUIRED = "server_setup_required"
        const val KEY_SERVER_CONNECTED = "server_connected"
        const val KEY_AUTHENTIK_ISSUER_URL = "server_authentik_issuer_url"
        const val KEY_AUTHENTIK_CLIENT_ID = "server_authentik_client_id"
    }
}
