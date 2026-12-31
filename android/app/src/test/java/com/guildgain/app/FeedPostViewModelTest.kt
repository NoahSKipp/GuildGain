package com.guildgain.app

import com.guildgain.app.core.network.dto.FeedPostDto
import com.guildgain.app.data.repository.GuildGainRepository
import com.guildgain.app.ui.feed.FeedPostViewModel
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class FeedPostViewModelTest {

    private val repository = mockk<GuildGainRepository>()
    private val post = mockk<FeedPostDto> {
        every { id } returns "p"
        every { guild.id } returns "g"
    }
    private val deleted = mutableListOf<String>()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `deleting a post reports which one went`() {
        coEvery { repository.deleteGuildPost("g", "p") } returns Result.success(Unit)

        FeedPostViewModel(repository).delete(post) { deleted += it }

        assertEquals(listOf("p"), deleted)
    }

    @Test
    fun `a failed delete stays on the post and says why`() {
        coEvery { repository.deleteGuildPost("g", "p") } returns Result.failure(IOException("offline"))
        val viewModel = FeedPostViewModel(repository)

        viewModel.delete(post) { deleted += it }

        assertEquals(emptyList<String>(), deleted)
        assertNotNull(viewModel.deleteError.value)
    }
}
