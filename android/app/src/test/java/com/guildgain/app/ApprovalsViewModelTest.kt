package com.guildgain.app

import com.guildgain.app.core.network.dto.LogRequestDto
import com.guildgain.app.core.network.dto.ManualActivityRequestDto
import com.guildgain.app.data.repository.GuildGainRepository
import com.guildgain.app.ui.approvals.ApprovalsViewModel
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ApprovalsViewModelTest {

    private val repository = mockk<GuildGainRepository>()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun model(vararg requests: LogRequestDto): ApprovalsViewModel {
        coEvery { repository.getLogRequests() } returns Result.success(requests.toList())
        return ApprovalsViewModel(repository).apply { refresh() }
    }

    @Test
    fun `tapping an answer casts it, and tapping the other moves it`() = runTest {
        coEvery { repository.voteOnLogRequest("r", any()) } answers {
            Result.success(lateEntry(canVote = true, myVote = secondArg()))
        }
        val viewModel = model(lateEntry(canVote = true))

        viewModel.vote("r", true)
        assertEquals(true, viewModel.state.value.requests.single().myVote)
        viewModel.vote("r", false)
        assertEquals(false, viewModel.state.value.requests.single().myVote)
    }

    @Test
    fun `tapping the ticked answer takes the vote back`() = runTest {
        coEvery { repository.voteOnLogRequest("r", null) } returns Result.success(lateEntry(canVote = true))
        val viewModel = model(lateEntry(canVote = true, myVote = true))

        viewModel.vote("r", true)

        assertNull(viewModel.state.value.requests.single().myVote)
        coVerify(exactly = 1) { repository.voteOnLogRequest("r", null) }
    }

    @Test
    fun `a closed or own request takes no vote`() = runTest {
        val viewModel = model(lateEntry(mine = true), lateEntry(id = "done", status = "APPROVED"))

        viewModel.vote("r", true)
        viewModel.vote("done", false)

        coVerify(exactly = 0) { repository.voteOnLogRequest(any(), any()) }
    }

    @Test
    fun `a refused vote says why and reloads`() = runTest {
        coEvery { repository.voteOnLogRequest(any(), any()) } returns Result.failure(IOException("Voting has closed."))
        val viewModel = model(lateEntry(canVote = true))

        viewModel.vote("r", true)

        assertEquals("Voting has closed.", viewModel.state.value.message)
        assertTrue(viewModel.state.value.busy.isEmpty())
        coVerify(exactly = 2) { repository.getLogRequests() }
    }

    @Test
    fun `sending lists the entry and says whether it has to wait`() = runTest {
        val request = ManualActivityRequestDto(competitionId = "c", metricType = "REPS", value = 40.0)
        coEvery { repository.sendLogRequest(request) } returns Result.success(lateEntry(mine = true))
        val viewModel = model()

        viewModel.send(request)

        assertEquals(1, viewModel.state.value.requests.size)
        assertEquals("Sent to your guild for approval", viewModel.state.value.message)
    }

    @Test
    fun `an entry that does not go out says why on the form`() = runTest {
        coEvery { repository.sendLogRequest(any()) } returns Result.failure(IOException("offline"))
        val viewModel = model()

        viewModel.send(ManualActivityRequestDto(competitionId = "c", metricType = "REPS", value = 40.0))

        assertEquals("offline", viewModel.state.value.sendError)
        assertTrue(viewModel.state.value.requests.isEmpty())
    }

    @Test
    fun `withdrawing removes it`() = runTest {
        coEvery { repository.withdrawLogRequest("r") } returns Result.success(Unit)
        val viewModel = model(lateEntry(mine = true))

        viewModel.withdraw("r")

        assertTrue(viewModel.state.value.requests.isEmpty())
    }

    @Test
    fun `a list that cannot load says so`() = runTest {
        coEvery { repository.getLogRequests() } returns Result.failure(IOException("offline"))
        val viewModel = ApprovalsViewModel(repository).apply { refresh() }

        assertNotNull(viewModel.state.value.error)
    }
}
