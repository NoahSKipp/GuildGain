package com.guildgain.app

import com.guildgain.app.core.prefs.AppSettingsState
import com.guildgain.app.core.prefs.AppSettingsStore
import com.guildgain.app.data.repository.GuildGainRepository
import com.guildgain.app.ui.competitions.CompetitionsViewModel
import com.guildgain.app.ui.profile.ProfileViewModel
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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class UndoLogTest {

    private val repository = mockk<GuildGainRepository>()
    private val settings = mockk<AppSettingsStore>()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        every { settings.settings } returns MutableStateFlow(AppSettingsState())
        every { repository.cachedActivities } returns emptyFlow()
        coEvery { repository.getTemplates() } returns Result.success(emptyList())
        coEvery { repository.refreshCompetitions() } returns Result.success(emptyList())
        coEvery { repository.refreshGuilds() } returns Result.success(emptyList())
        coEvery { repository.getCompetitionSessions(any()) } returns Result.success(emptyList())
        coEvery { repository.getProgressPhotos(any()) } returns Result.success(emptyList())
        coEvery { repository.getSuggestions(any()) } returns Result.success(emptyList())
        coEvery { repository.getCompetitionDetail(any()) } returns Result.failure(IOException("offline"))
        coEvery { repository.logManualActivity(any()) } returns Result.success("log-1")
        coEvery { repository.deleteActivity("log-1") } returns Result.success(Unit)
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun challenge() = CompetitionsViewModel(repository)

    @Test
    fun `a log offers to undo exactly what was saved`() = runTest {
        val viewModel = challenge()

        viewModel.logManualMetricForCompetition("run", "REPS", 300.0, unitLabel = "push-ups")

        val logged = viewModel.logged.value!!
        assertEquals("log-1", logged.activityId)
        assertEquals("Logged 300 push-ups", logged.message)
    }

    @Test
    fun `undo removes that log`() = runTest {
        val viewModel = challenge()
        viewModel.logManualMetricForCompetition("run", "REPS", 300.0)

        viewModel.undoLog(viewModel.logged.value!!)

        coVerify(exactly = 1) { repository.deleteActivity("log-1") }
        assertEquals("Removed", viewModel.message.value)
    }

    @Test
    fun `a refused undo says so`() = runTest {
        coEvery { repository.deleteActivity("log-1") } returns Result.failure(IOException("offline"))
        val viewModel = challenge()
        viewModel.logManualMetricForCompetition("run", "REPS", 300.0)

        viewModel.undoLog(viewModel.logged.value!!)

        assertEquals("offline", viewModel.message.value)
    }

    @Test
    fun `opening another challenge drops the earlier undo`() = runTest {
        val viewModel = challenge()
        viewModel.open("run")
        viewModel.logManualMetricForCompetition("run", "REPS", 300.0)

        viewModel.open("walk")

        assertNull(viewModel.logged.value)
    }

    @Test
    fun `a lift logged from profile can be undone`() = runTest {
        coEvery {
            repository.logManualStrengthVolume(null, "Bench press", 3, 10, 60.0)
        } returns Result.success("log-1")
        val viewModel = ProfileViewModel(repository, settings)

        viewModel.logStrengthVolume("Bench press", 3, 10, 60.0)
        val logged = viewModel.logged.value!!
        viewModel.undoLog(logged)

        assertEquals("Logged Bench press, 3 × 10 at 60 kg", logged.message)
        coVerify(exactly = 1) { repository.deleteActivity("log-1") }
    }
}
