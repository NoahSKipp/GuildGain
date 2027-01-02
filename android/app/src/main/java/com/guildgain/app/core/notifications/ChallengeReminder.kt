package com.guildgain.app.core.notifications

import android.content.Context
import com.guildgain.app.core.auth.AuthManager
import com.guildgain.app.core.network.dto.NotificationDto
import com.guildgain.app.core.prefs.AppSettingsStore
import com.guildgain.app.data.repository.GuildGainRepository
import com.guildgain.app.ui.feed.dayWindow
import com.guildgain.app.ui.recap.worthShowing
import com.guildgain.app.ui.recap.yesterdayWindow
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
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
        announceRecap()
        if (!settingsStore.settings.value.challengeReminders) return@withLock
        if (!authManager.isAuthenticated || !PhoneNotifications.allowed(context)) return@withLock
        val slot = dailySlot(LocalDateTime.now()) ?: return@withLock
        if (PhoneNotifications.reminded(context, slot.key)) return@withLock
        val challenges = repository.activeCompetitions().getOrNull() ?: return@withLock

        val unitSystem = settingsStore.settings.value.unitSystem
        val window = dayWindow()
        // All at once: the alarm's receiver has only seconds.
        val open = coroutineScope {
            challenges.map { challenge ->
                async {
                    val detail = reminderDetail(challenge, unitSystem) ?: return@async null
                    // Only those still short need asking whether the day was finished anyway.
                    val finished = challenge.guildId != null &&
                        repository.getDayStatus(challenge.id, window).getOrNull()?.finished == true
                    if (finished) null else challenge to detail
                }
            }.awaitAll().filterNotNull()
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
                    slot.title,
                    open.joinToString("\n") { (challenge, detail) -> "${challenge.name}: $detail" },
                    createdAt = Instant.now().toString(),
                    data = only?.let { buildJsonObject { put("competitionId", it) } },
                ),
            )
        }
        PhoneNotifications.markReminded(context, slot.key)
    }

    /** The morning nudge to look at yesterday, unless the recap was already opened today. */
    private suspend fun announceRecap() {
        if (!settingsStore.settings.value.dailyRecap) return
        if (!authManager.isAuthenticated || !PhoneNotifications.allowed(context)) return
        val slot = recapSlot(LocalDateTime.now()) ?: return
        if (PhoneNotifications.reminded(context, slot.key)) return
        val userId = repository.getMyUserId().getOrNull() ?: return
        if (settingsStore.recapLastShown(userId) == dayWindow().localDate) return
        val window = yesterdayWindow()
        val guildIds = repository.getGuildIds().getOrNull() ?: return
        val loaded = coroutineScope { guildIds.map { async { repository.getRecap(it, window) } }.awaitAll() }
        val recap = worthShowing(loaded.mapNotNull { it.getOrNull() }).firstOrNull()
        if (recap != null && authManager.isAuthenticated) {
            PhoneNotifications.show(
                context,
                NotificationDto(
                    RECAP_ID,
                    "RECAP",
                    slot.title,
                    "See how your guild did.",
                    createdAt = Instant.now().toString(),
                    data = buildJsonObject { put("guildId", recap.guild.id) },
                ),
            )
        }
        if (loaded.all { it.isSuccess }) PhoneNotifications.markReminded(context, slot.key)
    }

    private companion object {
        const val ID = "reminder"
        const val RECAP_ID = "recap"
    }
}
