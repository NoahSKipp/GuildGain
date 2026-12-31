package com.guildgain.app

import com.guildgain.app.core.network.dto.FeedPostDto
import com.guildgain.app.core.network.dto.FeedResponseDto
import com.guildgain.app.data.repository.GuildGainRepository
import com.guildgain.app.ui.feed.FeedViewModel
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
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
class FeedViewModelTest {

    private val repository = mockk<GuildGainRepository>()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun post(id: String) = mockk<FeedPostDto> { every { this@mockk.id } returns id }

    private fun page(vararg ids: String, next: String? = null) =
        Result.success(FeedResponseDto(posts = ids.map(::post), nextCursor = next))

    private fun FeedViewModel.ids() = state.value.posts.map { it.id }

    @Test
    fun `older posts are added below the ones already shown`() {
        coEvery { repository.getFeed(null) } returns page("c", "b", next = "older")
        coEvery { repository.getFeed("older") } returns page("a")
        val viewModel = FeedViewModel(repository).apply { refresh() }

        viewModel.loadMore()

        assertEquals(listOf("c", "b", "a"), viewModel.ids())
        assertNull(viewModel.state.value.nextCursor)
    }

    @Test
    fun `a failed older page keeps the list and can be retried`() {
        coEvery { repository.getFeed(null) } returns page("b", next = "older")
        coEvery { repository.getFeed("older") } returns Result.failure(IOException("offline"))
        val viewModel = FeedViewModel(repository).apply { refresh() }

        viewModel.loadMore()

        assertEquals(listOf("b"), viewModel.ids())
        assertNotNull(viewModel.state.value.error)

        coEvery { repository.getFeed("older") } returns page("a")
        viewModel.retry()

        assertEquals(listOf("b", "a"), viewModel.ids())
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `coming back shows new posts without losing the older ones`() {
        coEvery { repository.getFeed(null) } returns page("c", "b", next = "older")
        coEvery { repository.getFeed("older") } returns page("a")
        val viewModel = FeedViewModel(repository).apply { refresh(); loadMore() }
        coEvery { repository.getFeed(null) } returns page("d", "c", next = "newer")

        viewModel.update()

        assertEquals(listOf("d", "c", "b", "a"), viewModel.ids())
        assertNull(viewModel.state.value.nextCursor)
    }

    @Test
    fun `older posts asked for during a reload still load`() {
        coEvery { repository.getFeed(null) } returns page("b", next = "older")
        coEvery { repository.getFeed("older") } returns page("a")
        val viewModel = FeedViewModel(repository).apply { refresh() }
        val reload = CompletableDeferred<Result<FeedResponseDto>>()
        coEvery { repository.getFeed(null) } coAnswers { reload.await() }

        viewModel.update()
        viewModel.loadMore()
        reload.complete(page("b", next = "older"))

        assertEquals(listOf("b", "a"), viewModel.ids())
    }

    @Test
    fun `a reload does not drop an older page already on its way`() {
        coEvery { repository.getFeed(null) } returns page("b", next = "older")
        coEvery { repository.getFeed("older") } coAnswers { CompletableDeferred<Result<FeedResponseDto>>().await() }
        val viewModel = FeedViewModel(repository).apply { refresh(); loadMore() }
        coEvery { repository.getFeed("older") } returns page("a")

        viewModel.update()

        assertEquals(listOf("b", "a"), viewModel.ids())
    }

    @Test
    fun `a deleted post leaves the list`() {
        coEvery { repository.getFeed(null) } returns page("b", "a")
        val viewModel = FeedViewModel(repository).apply { refresh() }

        viewModel.remove("a")

        assertEquals(listOf("b"), viewModel.ids())
    }

    @Test
    fun `a board turned off shows no posts`() {
        coEvery { repository.getFeed(null) } returns page("a")
        val viewModel = FeedViewModel(repository).apply { refresh() }
        coEvery { repository.getFeed(null) } returns Result.success(FeedResponseDto(hidden = true))

        viewModel.update()

        assertTrue(viewModel.state.value.hidden)
        assertTrue(viewModel.state.value.posts.isEmpty())
    }
}
