package com.guildgain.app

import com.guildgain.app.core.network.dto.FriendsListResponseDto
import com.guildgain.app.data.repository.GuildGainRepository
import com.guildgain.app.ui.competitions.CompetitionsViewModel
import com.guildgain.app.ui.guilds.GuildsViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

/** Tabs nobody has opened yet ask the server for nothing. */
@OptIn(ExperimentalCoroutinesApi::class)
class StartupLoadTest {

    private val repository = mockk<GuildGainRepository>()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        coEvery { repository.getTemplates() } returns Result.success(emptyList())
        coEvery { repository.refreshCompetitions() } returns Result.success(emptyList())
        coEvery { repository.refreshGuilds() } returns Result.success(emptyList())
        coEvery { repository.getFriends() } returns Result.success(FriendsListResponseDto())
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `the Compete tab loads when opened, not when created`() = runTest {
        val viewModel = CompetitionsViewModel(repository)
        coVerify(exactly = 0) { repository.refreshCompetitions() }
        assertFalse(viewModel.loaded.value)

        viewModel.refreshAll()

        coVerify(exactly = 1) { repository.refreshCompetitions() }
        assertTrue(viewModel.loaded.value)
    }

    @Test
    fun `the create screen gets the guild list without reloading the challenges`() = runTest {
        CompetitionsViewModel(repository).loadGuilds()

        coVerify(exactly = 1) { repository.refreshGuilds() }
        coVerify(exactly = 0) { repository.refreshCompetitions() }
    }

    @Test
    fun `the Guilds tab loads when opened, not when created`() = runTest {
        val viewModel = GuildsViewModel(repository)
        coVerify(exactly = 0) { repository.refreshGuilds() }
        assertFalse(viewModel.loaded.value)

        viewModel.refreshAll()

        coVerify(exactly = 1) { repository.refreshGuilds() }
        assertTrue(viewModel.loaded.value)
    }

    @Test
    fun `a failed load still counts, so the empty card can show`() = runTest {
        coEvery { repository.refreshGuilds() } returns Result.failure(IOException("offline"))
        val viewModel = GuildsViewModel(repository).apply { refreshAll() }

        assertTrue(viewModel.loaded.value)
    }
}
