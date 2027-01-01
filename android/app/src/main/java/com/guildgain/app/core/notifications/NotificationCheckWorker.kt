package com.guildgain.app.core.notifications

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.guildgain.app.core.auth.AuthManager
import com.guildgain.app.core.network.dto.CompetitionSummaryDto
import com.guildgain.app.core.network.dto.NotificationDto
import com.guildgain.app.core.prefs.AppSettingsStore
import com.guildgain.app.data.repository.GuildGainRepository
import com.guildgain.app.ui.feed.dayWindow
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

@HiltWorker
class NotificationCheckWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val authManager: AuthManager,
    private val repository: GuildGainRepository,
    private val settingsStore: AppSettingsStore,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        // Without permission there is nothing to do; what arrives stays unread for later.
        if (!authManager.isAuthenticated || !PhoneNotifications.allowed(applicationContext)) {
            return Result.success()
        }
        if (settingsStore.settings.value.challengeReminders) remind()
        val response = repository.getNotifications().getOrElse {
            return if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
        // Signed out while the request was in flight: leave nothing behind.
        if (!authManager.isAuthenticated) return Result.success()
        val plan = planNotifications(
            response.notifications,
            PhoneNotifications.shownUpTo(applicationContext),
        )
        plan.show.forEach { PhoneNotifications.show(applicationContext, it) }
        PhoneNotifications.remember(applicationContext, plan.shownUpTo)
        return Result.success()
    }

    /** "Did you finish these?": anything that fails to load is tried again on the next run. */
    private suspend fun remind() {
        val now = Instant.now()
        val slot = dailySlot(LocalDateTime.now())?.takeUnless { PhoneNotifications.reminded(applicationContext, it) }
        val challenges = repository.activeCompetitions().getOrNull() ?: return
        val today = LocalDate.now()
        val ending = challenges.filter {
            endsSoon(it, now) && !PhoneNotifications.reminded(applicationContext, "$today|end|${it.id}")
        }
        if (slot == null && ending.isEmpty()) return

        val unitSystem = settingsStore.settings.value.unitSystem
        val window = dayWindow()
        suspend fun status(challenge: CompetitionSummaryDto) =
            challenge.guildId?.let { repository.getDayStatus(challenge.id, window).getOrNull() }

        ending.forEach { challenge ->
            val day = status(challenge)
            if (challenge.joined && day?.finished != true) {
                val detail = reminderDetail(challenge, day, unitSystem) ?: "log anything you haven't yet"
                post("reminder-${challenge.id}", "${challenge.name} ends within the hour", detail, challenge.id)
            }
            PhoneNotifications.markReminded(applicationContext, "$today|end|${challenge.id}")
        }

        if (slot == null) return
        val open = challenges.mapNotNull { challenge ->
            reminderDetail(challenge, status(challenge), unitSystem)?.let { challenge to it }
        }
        if (open.isNotEmpty() && authManager.isAuthenticated) {
            post(
                "reminder",
                if (slot.endsWith("last")) "1 hour left today" else "Did you finish these today?",
                open.joinToString("\n") { (challenge, detail) -> "${challenge.name}: $detail" },
                open.singleOrNull()?.first?.id,
            )
        }
        PhoneNotifications.markReminded(applicationContext, slot)
    }

    private fun post(id: String, title: String, body: String, competitionId: String?) {
        val data = competitionId?.let { buildJsonObject { put("competitionId", it) } }
        PhoneNotifications.show(
            applicationContext,
            NotificationDto(id, "REMINDER", title, body, createdAt = Instant.now().toString(), data = data),
        )
    }
}
