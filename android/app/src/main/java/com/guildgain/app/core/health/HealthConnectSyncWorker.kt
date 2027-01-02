package com.guildgain.app.core.health

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.guildgain.app.core.auth.AuthManager
import com.guildgain.app.data.repository.GuildGainRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class HealthConnectSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val authManager: AuthManager,
    private val repository: GuildGainRepository,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        if (!authManager.isAuthenticated) {
            return Result.success()
        }
        // Nobody is looking, and opening the app loads the dashboard anyway.
        return repository.syncHealthConnect(refreshAfter = false).fold(
            onSuccess = { Result.success() },
            onFailure = {
                if (runAttemptCount < 3) Result.retry() else Result.failure()
            },
        )
    }

    companion object {
        const val UNIQUE_WORK_NAME = "guildgain_health_connect_periodic_sync"
    }
}
