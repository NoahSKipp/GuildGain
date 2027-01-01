package com.guildgain.app.core.notifications

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.guildgain.app.core.auth.AuthManager
import com.guildgain.app.data.repository.GuildGainRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class NotificationCheckWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val authManager: AuthManager,
    private val repository: GuildGainRepository,
    private val reminder: ChallengeReminder,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        // Without permission there is nothing to do; what arrives stays unread for later.
        if (!authManager.isAuthenticated || !PhoneNotifications.allowed(applicationContext)) {
            return Result.success()
        }
        // A backstop for the alarms, should one be lost.
        reminder.remind()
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
}
