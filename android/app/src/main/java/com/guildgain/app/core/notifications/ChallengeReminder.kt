package com.guildgain.app.core.notifications

import android.content.Context
import com.guildgain.app.core.auth.AuthManager
import com.guildgain.app.core.network.dto.NotificationDto
import com.guildgain.app.core.prefs.AppSettingsStore
import com.guildgain.app.data.repository.GuildGainRepository
import com.guildgain.app.ui.feed.dayWindow
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

/** "Did you finish these?" for the daily quotas still short as midnight nears. */
@Singleton
class ChallengeReminder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val authManager: AuthManager,
    private val repository: GuildGainRepository,
    private val settingsStore: AppSettingsStore,
) {
    /** The alarm and the background check can arrive together. */
    private val lock = Mutex()

    /** Anything that fails to load is tried again on the next call. */
    suspend fun remind() = lock.withLock {
        if (!settingsStore.settings.value.challengeReminders) return@withLock
        if (!authManager.isAuthenticated || !PhoneNotifications.allowed(context)) return@withLock
        val slot = dailySlot(LocalDateTime.now()) ?: return@withLock
        if (PhoneNotifications.reminded(context, slot)) return@withLock
        val challenges = repository.activeCompetitions().getOrNull() ?: return@withLock

        val unitSystem = settingsStore.settings.value.unitSystem
        val window = dayWindow()
        val open = challenges.mapNotNull { challenge ->
            // Only those still short need asking whether the day was finished anyway.
            if (reminderDetail(challenge, null, unitSystem) == null) return@mapNotNull null
            val day = challenge.guildId?.let { repository.getDayStatus(challenge.id, window).getOrNull() }
            reminderDetail(challenge, day, unitSystem)?.let { challenge to it }
        }
        if (!authManager.isAuthenticated) return@withLock
        if (open.isEmpty()) {
            // Done since the last nudge: take it down.
            PhoneNotifications.cancel(context, ID)
        } else {
            val only = open.singleOrNull()?.first?.id
            PhoneNotifications.show(
                context,
                NotificationDto(
                    ID,
                    "REMINDER",
                    title(slot.substringAfter('|')),
                    open.joinToString("\n") { (challenge, detail) -> "${challenge.name}: $detail" },
                    createdAt = Instant.now().toString(),
                    data = only?.let { buildJsonObject { put("competitionId", it) } },
                ),
            )
        }
        PhoneNotifications.markReminded(context, slot)
    }

    private fun title(time: String): String = when (time) {
        "23:30" -> "30 minutes left"
        "23:45" -> "15 minutes left"
        "23:55" -> "5 minutes left!"
        else -> "Did you finish these today?"
    }

    private companion object {
        const val ID = "reminder"
    }
}
