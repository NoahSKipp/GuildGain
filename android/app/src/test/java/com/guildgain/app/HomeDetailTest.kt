package com.guildgain.app

import com.guildgain.app.core.database.CachedCompetitionEntity
import com.guildgain.app.core.network.dto.ActivitySyncResponseDto
import com.guildgain.app.core.prefs.AppSettingsState
import com.guildgain.app.core.prefs.AppSettingsStore
import com.guildgain.app.data.repository.GuildGainRepository
import com.guildgain.app.ui.home.HomeViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.io.IOException

/** The Home card asks for its challenge once for each thing that can have changed it. */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeDetailTest {

    private val repository = mockk<GuildGainRepository>(relaxed = true)
    private val settings = mockk<AppSettingsStore>()
    private val competitions = MutableStateFlow(listOf(run(10.0)))

    private fun run(value: Double) = mockk<CachedCompetitionEntity> {
        every { id } returns "run"
        every { status } returns "ACTIVE"
        every { myCurrentValue } returns value
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        every { settings.settings } returns MutableStateFlow(AppSettingsState())
        every { repository.cachedUser } returns emptyFlow()
        every { repository.cachedActivities } returns emptyFlow()
        every { repository.cachedGuilds } returns MutableStateFlow(emptyList())
        every { repository.cachedCompetitions } returns competitions
        coEvery { repository.hasAllHealthPermissions() } returns false
        coEvery { repository.getCompetitionDetail("run") } returns Result.success(mockk(relaxed = true))
        coEvery { repository.logManualActivity(any()) } returns Result.success("log-1")
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    /** Creating it loads the dashboard, as opening the app does. */
    private fun opened() = HomeViewModel(repository, settings)

    private fun fetched(times: Int) = coVerify(exactly = times) { repository.getCompetitionDetail("run") }

    @Test
    fun `opening asks once, though the card asks too`() = runTest {
        opened().refreshDetail("run")

        fetched(1)
    }

    @Test
    fun `a changed score asks again`() = runTest {
        val viewModel = opened()

        competitions.value = listOf(run(12.0))
        viewModel.refreshDetail("run")

        fetched(2)
    }

    @Test
    fun `coming back to the screen asks again`() = runTest {
        val viewModel = opened()

        viewModel.screenClosed()
        viewModel.refreshDetail("run")

        fetched(2)
    }

    @Test
    fun `pulling to refresh asks again`() = runTest {
        opened().refresh()

        fetched(2)
    }

    @Test
    fun `a log asks once more, even when the score stays the same`() = runTest {
        val viewModel = opened()

        viewModel.logCompetitionMetric("run", "REPS", 5.0, null)

        fetched(2)
    }

    @Test
    fun `a log that moves the score asks once, not twice`() = runTest {
        val viewModel = opened()
        val moved = listOf(run(15.0))
        coEvery { repository.logManualActivity(any()) } coAnswers {
            competitions.value = moved
            // The card sees the new score before the log call returns.
            viewModel.refreshDetail("run")
            yield() // lets that request start, as it does on a phone
            Result.success("log-1")
        }

        viewModel.logCompetitionMetric("run", "REPS", 5.0, null)

        assertNotNull(viewModel.logged.value)
        fetched(2)
    }

    @Test
    fun `a request that failed is tried again`() = runTest {
        coEvery { repository.getCompetitionDetail("run") } returns Result.failure(IOException("offline"))
        val viewModel = opened()

        viewModel.refreshDetail("run")

        fetched(2)
    }

    @Test
    fun `a sync that works says nothing`() = runTest {
        coEvery { repository.hasAllHealthPermissions() } returns true
        coEvery { repository.syncHealthConnect(refreshAfter = false) } returns
            Result.success(ActivitySyncResponseDto(1, 0, emptyList(), "2027-01-02T09:00:00Z"))

        assertNull(opened().syncMessage.value)
    }
}
