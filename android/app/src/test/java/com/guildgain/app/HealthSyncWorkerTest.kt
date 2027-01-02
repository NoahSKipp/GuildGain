package com.guildgain.app

import com.guildgain.app.core.auth.AuthManager
import com.guildgain.app.core.health.HealthConnectSyncWorker
import com.guildgain.app.core.network.dto.ActivitySyncResponseDto
import com.guildgain.app.data.repository.GuildGainRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test

class HealthSyncWorkerTest {

    private val auth = mockk<AuthManager> { every { isAuthenticated } returns true }
    private val repository = mockk<GuildGainRepository>()

    private fun worker() =
        HealthConnectSyncWorker(mockk(relaxed = true), mockk(relaxed = true), auth, repository)

    @Test
    fun `a background sync sends the data and loads nothing back`() = runTest {
        coEvery { repository.syncHealthConnect(refreshAfter = false) } returns
            Result.success(ActivitySyncResponseDto(1, 0, emptyList(), "2027-01-02T09:00:00Z"))
        coEvery { repository.refreshDashboard() } returns Result.success(mockk())

        worker().doWork()

        coVerify(exactly = 1) { repository.syncHealthConnect(refreshAfter = false) }
        coVerify(exactly = 0) { repository.refreshDashboard() }
    }
}
