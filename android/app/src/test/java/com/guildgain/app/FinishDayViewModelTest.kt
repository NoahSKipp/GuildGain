package com.guildgain.app

import android.net.Uri
import com.guildgain.app.core.network.dto.CompetitionDetailDto
import com.guildgain.app.core.network.dto.CurrentPeriodDto
import com.guildgain.app.core.network.dto.DayStatusDto
import com.guildgain.app.core.network.dto.FeedPostDto
import com.guildgain.app.core.network.dto.MeResponseDto
import com.guildgain.app.data.repository.GuildGainRepository
import com.guildgain.app.ui.feed.FinishDayViewModel
import com.guildgain.app.ui.feed.dayWindow
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class FinishDayViewModelTest {

    private val repository = mockk<GuildGainRepository>()
    private val post = mockk<FeedPostDto> { every { id } returns "post-1" }
    private val ready = DayStatusDto(localDate = "2026-12-31", sessionCount = 2, canFinish = true)

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        coEvery { repository.getDayStatus("run", any()) } returns Result.success(ready)
        coEvery { repository.getMe() } returns Result.success(
            mockk<MeResponseDto> {
                every { user.id } returns "me"
                every { user.displayName } returns "Alex Morgan"
                every { user.currentStreak } returns 12
            },
        )
        coEvery { repository.getCompetitionDetail("run") } returns Result.failure(IOException("offline"))
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun opened() = FinishDayViewModel(repository).apply { open("run") }

    @Test
    fun `posting closes the popup and marks the day finished`() = runTest {
        coEvery { repository.finishDay("run", any(), "Good one", null) } returns Result.success(post)
        val viewModel = opened()

        viewModel.post("  Good one ", null)

        assertNull(viewModel.ui.value)
        assertTrue(viewModel.status.value!!.finished)
    }

    @Test
    fun `a day with nothing to finish does not open the popup`() = runTest {
        coEvery { repository.getDayStatus("run", any()) } returns
            Result.success(ready.copy(sessionCount = 0, canFinish = false))

        assertNull(opened().ui.value)
    }

    @Test
    fun `network failure keeps the popup for a retry without uploading twice`() = runTest {
        val photo = mockk<Uri>()
        coEvery { repository.uploadPhoto(photo) } returns Result.success("/uploads/photos/a.jpg")
        coEvery { repository.finishDay("run", any(), null, "/uploads/photos/a.jpg") } returnsMany
            listOf(Result.failure(IOException("offline")), Result.success(post))
        val viewModel = opened()
        val window = viewModel.ui.value!!.window

        viewModel.post("", photo)
        assertEquals("offline", viewModel.ui.value?.error)
        assertEquals(window, viewModel.ui.value?.window)

        viewModel.post("", photo)
        assertNull(viewModel.ui.value)
        coVerify(exactly = 1) { repository.uploadPhoto(photo) }
    }

    @Test
    fun `a day the server refuses closes the popup instead of trapping the member`() = runTest {
        val refused = HttpException(
            Response.error<Unit>(409, """{"message":"Log a session before finishing."}""".toResponseBody()),
        )
        coEvery { repository.finishDay("run", any(), null, null) } returns Result.failure(refused)
        val viewModel = opened()

        viewModel.post("", null)

        assertNull(viewModel.ui.value)
        assertEquals("Log a session before finishing.", viewModel.message.value)
    }

    @Test
    fun `a rejected photo keeps the popup so it can be removed`() = runTest {
        val photo = mockk<Uri>()
        coEvery { repository.uploadPhoto(photo) } returns Result.failure(
            HttpException(Response.error<Unit>(413, "".toResponseBody())),
        )
        val viewModel = opened()

        viewModel.post("", photo)

        assertNotNull(viewModel.ui.value?.error)
    }

    private fun day(done: Double) = mockk<CompetitionDetailDto> {
        every { currentPeriod } returns CurrentPeriodDto(1, 365, "Day 1", 10.0, 10.0, done)
    }

    private fun offered(done: Double, reachedBefore: Boolean = false): FinishDayViewModel {
        coEvery { repository.getCompetitionDetail("run") } returns Result.success(day(done))
        return FinishDayViewModel(repository).apply { offerAfterLog("run", reachedBefore, "me") }
    }

    @Test
    fun `the log that reaches today's target offers a post that can be put off`() = runTest {
        val viewModel = offered(done = 10.0)

        assertTrue(viewModel.ui.value!!.optional)
        viewModel.dismiss()
        assertNull(viewModel.ui.value)
    }

    @Test
    fun `a log short of the target offers nothing`() = runTest {
        assertNull(offered(done = 4.0).ui.value)
    }

    @Test
    fun `extra logs after the target was already reached offer nothing`() = runTest {
        assertNull(offered(done = 15.0, reachedBefore = true).ui.value)
    }

    @Test
    fun `opening a day with nothing left to post says so`() = runTest {
        coEvery { repository.getDayStatus("run", any()) } returns
            Result.success(DayStatusDto(localDate = "2026-12-30", sessionCount = 1, finished = true, canFinish = false))
        var told = false
        val viewModel = FinishDayViewModel(repository)

        viewModel.open("run", optional = true) { told = true }

        assertTrue(told)
        assertNull(viewModel.ui.value)
    }

    @Test
    fun `a burst of reloads asks the server once more, not once each`() = runTest {
        val viewModel = FinishDayViewModel(repository)

        viewModel.load("run")
        repeat(3) { viewModel.load("run") }
        advanceUntilIdle()

        coVerify(exactly = 2) { repository.getDayStatus("run", any()) }
    }

    @Test
    fun `posting today celebrates, even when the challenge cannot be reloaded`() = runTest {
        coEvery { repository.finishDay("run", any(), null, null) } returns Result.success(post)
        val viewModel = opened()

        viewModel.post("", null)

        val celebration = viewModel.celebration.value!!
        assertEquals("post-1", celebration.postId)
        assertEquals(2, celebration.sessionCount)
        assertEquals("Alex Morgan", celebration.name)
        assertEquals(12, celebration.streak)
        assertTrue(celebration.loaded)
        viewModel.closeCelebration()
        assertNull(viewModel.celebration.value)
    }

    @Test
    fun `posting an earlier day does not celebrate`() = runTest {
        coEvery { repository.finishDay("run", any(), null, null) } returns Result.success(post)
        val viewModel = FinishDayViewModel(repository)
        viewModel.open("run", window = dayWindow(Instant.parse("2026-12-30T12:00:00Z")))

        viewModel.post("", null)

        assertNull(viewModel.celebration.value)
    }
}
