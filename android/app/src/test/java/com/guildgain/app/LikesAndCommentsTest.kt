package com.guildgain.app

import com.guildgain.app.core.network.dto.FeedChallengeDto
import com.guildgain.app.core.network.dto.FeedCommentDto
import com.guildgain.app.core.network.dto.FeedGuildDto
import com.guildgain.app.core.network.dto.FeedPostDetailDto
import com.guildgain.app.core.network.dto.FeedPostDto
import com.guildgain.app.core.network.dto.FeedResponseDto
import com.guildgain.app.core.network.dto.LikeSummaryDto
import com.guildgain.app.core.network.dto.PersonDto
import com.guildgain.app.data.repository.GuildGainRepository
import com.guildgain.app.ui.feed.FeedPostViewModel
import com.guildgain.app.ui.feed.FeedViewModel
import com.guildgain.app.ui.feed.likedByLine
import io.mockk.coEvery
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
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class LikesAndCommentsTest {

    private val repository = mockk<GuildGainRepository>()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun person(name: String) = PersonDto(id = name, username = name, displayName = name)

    private val post = FeedPostDto(
        id = "p",
        author = person("Alex"),
        guild = FeedGuildDto("g", "Crew"),
        competition = FeedChallengeDto("c", "Miles"),
        localDate = "2026-12-31",
        createdAt = "2026-12-31T10:00:00.000Z",
    )

    private fun comment(id: String) = FeedCommentDto(id, person("Sam"), "hi", "2026-12-31T10:00:00.000Z", true)

    private fun names(vararg n: String) = n.map(::person)

    @Test
    fun `the liked by line names at most two people`() {
        assertNull(likedByLine(post))
        assertEquals("Liked by Sam", likedByLine(post.copy(likeCount = 1, topLikers = names("Sam"))))
        assertEquals(
            "Liked by You and Sam",
            likedByLine(post.copy(likeCount = 2, likedByMe = true, topLikers = names("Alex", "Sam"))),
        )
        assertEquals(
            "Liked by Sam, Jo and 1 other",
            likedByLine(post.copy(likeCount = 3, topLikers = names("Sam", "Jo"))),
        )
        assertEquals(
            "Liked by Sam, Jo and 4 others",
            likedByLine(post.copy(likeCount = 6, topLikers = names("Sam", "Jo"))),
        )
    }

    private fun feed(): FeedViewModel {
        coEvery { repository.getFeed(null) } returns Result.success(FeedResponseDto(posts = listOf(post)))
        return FeedViewModel(repository).apply { refresh() }
    }

    @Test
    fun `the heart fills at once and takes the server's answer`() {
        val viewModel = feed()
        val answer = CompletableDeferred<Result<LikeSummaryDto>>()
        coEvery { repository.setLike("p", true) } coAnswers { answer.await() }

        viewModel.toggleLike("p")
        assertEquals(true, viewModel.state.value.posts.single().likedByMe)
        assertEquals(1, viewModel.state.value.posts.single().likeCount)

        answer.complete(Result.success(LikeSummaryDto(5, true, names("Alex", "Sam"))))
        assertEquals(5, viewModel.state.value.posts.single().likeCount)
    }

    @Test
    fun `a like that fails is undone`() {
        val viewModel = feed()
        coEvery { repository.setLike("p", true) } returns Result.failure(IOException("offline"))

        viewModel.toggleLike("p")

        assertEquals(post, viewModel.state.value.posts.single())
    }

    private fun postScreen(vararg comments: FeedCommentDto): FeedPostViewModel {
        coEvery { repository.getFeedPost("p") } returns Result.success(
            FeedPostDetailDto(post.copy(commentCount = comments.size), comments = comments.toList()),
        )
        return FeedPostViewModel(repository).apply { load("p") }
    }

    private fun FeedPostViewModel.shown() = detail.value!!.getOrThrow()

    @Test
    fun `a sent comment joins the list`() {
        val viewModel = postScreen()
        coEvery { repository.addComment("p", "hi") } returns Result.success(comment("1"))
        var sent = false

        viewModel.addComment("  hi ") { sent = true }

        assertEquals(listOf("1"), viewModel.shown().comments.map { it.id })
        assertEquals(1, viewModel.shown().post.commentCount)
        assertEquals(true, sent)
    }

    @Test
    fun `a comment that fails keeps the typed text and says why`() {
        val viewModel = postScreen()
        coEvery { repository.addComment("p", "hi") } returns Result.failure(IOException("offline"))
        var sent = false

        viewModel.addComment("hi") { sent = true }

        assertEquals(false, sent)
        assertNotNull(viewModel.actionError.value)
    }

    @Test
    fun `a deleted comment leaves the list`() {
        val viewModel = postScreen(comment("1"), comment("2"))
        coEvery { repository.deleteComment("p", "1") } returns Result.success(Unit)

        viewModel.deleteComment("1")

        assertEquals(listOf("2"), viewModel.shown().comments.map { it.id })
        assertEquals(1, viewModel.shown().post.commentCount)
    }
}
