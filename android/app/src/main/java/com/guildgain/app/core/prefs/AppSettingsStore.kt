package com.guildgain.app.core.prefs

import com.guildgain.app.core.auth.TokenStorage
import com.guildgain.app.core.network.dto.UserPreferencesDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

enum class WeekStartDay {
    MONDAY,
    SUNDAY,
    ;

    companion object {
        fun fromRaw(raw: String?): WeekStartDay =
            if (raw.equals("SUNDAY", ignoreCase = true)) SUNDAY else MONDAY
    }
}

enum class UnitSystem {
    METRIC,
    IMPERIAL,
    ;

    companion object {
        fun fromRaw(raw: String?): UnitSystem =
            if (raw.equals("IMPERIAL", ignoreCase = true)) IMPERIAL else METRIC
    }
}

enum class ThemeMode {
    SYSTEM,
    DARK,
    LIGHT,
    ;

    companion object {
        fun fromRaw(raw: String?): ThemeMode = when (raw?.uppercase()) {
            "SYSTEM" -> SYSTEM
            "LIGHT" -> LIGHT
            else -> DARK
        }
    }
}

/** Colours, font and corners: today's black look, or the slate one from before v0.5. */
enum class AppLook {
    MONO,
    SLATE,
    ;

    companion object {
        fun fromRaw(raw: String?): AppLook = if (raw.equals("SLATE", ignoreCase = true)) SLATE else MONO
    }
}

data class AppSettingsState(
    val weekStartsOn: WeekStartDay = WeekStartDay.MONDAY,
    val unitSystem: UnitSystem = UnitSystem.METRIC,
    val dailyStepsGoal: Int = 10_000,
    val dailyActiveMinutesGoal: Int = 45,
    val defaultLeaderboardScope: String = "monthly",
    val themeMode: ThemeMode = ThemeMode.DARK,
    val look: AppLook = AppLook.MONO,
    val useSystemAccent: Boolean = false,
    val backgroundSyncEnabled: Boolean = true,
    val backgroundSyncIntervalHours: Int = 1,
    val autoSyncOnOpen: Boolean = true,
    val autoCheckUpdates: Boolean = true,
    val dailyRecap: Boolean = true,
    val challengeReminders: Boolean = true,
)

@Singleton
class AppSettingsStore @Inject constructor(
    private val tokenStorage: TokenStorage,
) {
    private val _settings = MutableStateFlow(loadFromStorage())
    val settings: StateFlow<AppSettingsState> = _settings.asStateFlow()

    private fun loadFromStorage(): AppSettingsState = AppSettingsState(
        weekStartsOn = WeekStartDay.fromRaw(tokenStorage.getWeekStartsOn()),
        unitSystem = UnitSystem.fromRaw(tokenStorage.getUnitSystem()),
        dailyStepsGoal = tokenStorage.getDailyStepsGoal(),
        dailyActiveMinutesGoal = tokenStorage.getDailyActiveMinutesGoal(),
        defaultLeaderboardScope = tokenStorage.getDefaultLeaderboardScope(),
        themeMode = ThemeMode.fromRaw(tokenStorage.getThemeMode()),
        look = AppLook.fromRaw(tokenStorage.getLook()),
        useSystemAccent = tokenStorage.isSystemAccentEnabled(),
        backgroundSyncEnabled = tokenStorage.isBackgroundSyncEnabled(),
        backgroundSyncIntervalHours = tokenStorage.getBackgroundSyncIntervalHours(),
        autoSyncOnOpen = tokenStorage.isAutoSyncOnOpenEnabled(),
        autoCheckUpdates = tokenStorage.isAutoCheckUpdatesEnabled(),
        dailyRecap = tokenStorage.isDailyRecapEnabled(),
        challengeReminders = tokenStorage.isChallengeRemindersEnabled(),
    )

    fun applyServerPreferences(dto: UserPreferencesDto) {
        val week = WeekStartDay.fromRaw(dto.weekStartsOn)
        val unit = UnitSystem.fromRaw(dto.unitSystem)
        val steps = dto.dailyStepsGoal.coerceIn(1_000, 100_000)
        val activeMin = dto.dailyActiveMinutesGoal.coerceIn(5, 600)
        val scope = if (dto.defaultLeaderboardScope == "all_time" || dto.defaultLeaderboardScope == "streaks") {
            dto.defaultLeaderboardScope
        } else {
            "monthly"
        }

        val updated = _settings.value.copy(
            weekStartsOn = week,
            unitSystem = unit,
            dailyStepsGoal = steps,
            dailyActiveMinutesGoal = activeMin,
            defaultLeaderboardScope = scope,
        )
        // Every profile load lands here, and each write below is encrypted on the main thread.
        if (updated == _settings.value) return

        tokenStorage.setWeekStartsOn(week.name)
        tokenStorage.setUnitSystem(unit.name)
        tokenStorage.setDailyStepsGoal(steps)
        tokenStorage.setDailyActiveMinutesGoal(activeMin)
        tokenStorage.setDefaultLeaderboardScope(scope)
        _settings.value = updated
    }

    fun setWeekStartsOn(day: WeekStartDay) {
        tokenStorage.setWeekStartsOn(day.name)
        _settings.value = _settings.value.copy(weekStartsOn = day)
    }

    fun setUnitSystem(system: UnitSystem) {
        tokenStorage.setUnitSystem(system.name)
        _settings.value = _settings.value.copy(unitSystem = system)
    }

    fun setDailyGoals(steps: Int, activeMinutes: Int) {
        val safeSteps = steps.coerceIn(1_000, 100_000)
        val safeMinutes = activeMinutes.coerceIn(5, 600)
        tokenStorage.setDailyStepsGoal(safeSteps)
        tokenStorage.setDailyActiveMinutesGoal(safeMinutes)
        _settings.value = _settings.value.copy(
            dailyStepsGoal = safeSteps,
            dailyActiveMinutesGoal = safeMinutes,
        )
    }

    fun setDefaultLeaderboardScope(scope: String) {
        val normalized = if (scope == "all_time" || scope == "streaks") scope else "monthly"
        tokenStorage.setDefaultLeaderboardScope(normalized)
        _settings.value = _settings.value.copy(defaultLeaderboardScope = normalized)
    }

    fun setThemeMode(mode: ThemeMode) {
        tokenStorage.setThemeMode(mode.name)
        _settings.value = _settings.value.copy(themeMode = mode)
    }

    fun setLook(look: AppLook) {
        tokenStorage.setLook(look.name)
        _settings.value = _settings.value.copy(look = look)
    }

    fun setChallengeReminders(enabled: Boolean) {
        tokenStorage.setChallengeRemindersEnabled(enabled)
        _settings.value = _settings.value.copy(challengeReminders = enabled)
    }

    fun setDailyRecap(enabled: Boolean) {
        tokenStorage.setDailyRecapEnabled(enabled)
        _settings.value = _settings.value.copy(dailyRecap = enabled)
    }

    /** The last day this account saw the recap pop-up on this phone. */
    fun recapLastShown(userId: String): String? = tokenStorage.getRecapShownDate(userId)

    fun markRecapShown(userId: String, date: String) = tokenStorage.setRecapShownDate(userId, date)

    fun setUseSystemAccent(enabled: Boolean) {
        tokenStorage.setSystemAccentEnabled(enabled)
        _settings.value = _settings.value.copy(useSystemAccent = enabled)
    }

    fun setBackgroundSyncEnabled(enabled: Boolean) {
        tokenStorage.setBackgroundSyncEnabled(enabled)
        _settings.value = _settings.value.copy(backgroundSyncEnabled = enabled)
    }

    fun setBackgroundSyncIntervalHours(hours: Int) {
        val safe = if (hours in setOf(1, 2, 4, 6)) hours else 1
        tokenStorage.setBackgroundSyncIntervalHours(safe)
        _settings.value = _settings.value.copy(backgroundSyncIntervalHours = safe)
    }

    fun setAutoSyncOnOpen(enabled: Boolean) {
        tokenStorage.setAutoSyncOnOpenEnabled(enabled)
        _settings.value = _settings.value.copy(autoSyncOnOpen = enabled)
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        tokenStorage.setAutoCheckUpdatesEnabled(enabled)
        _settings.value = _settings.value.copy(autoCheckUpdates = enabled)
    }
}
