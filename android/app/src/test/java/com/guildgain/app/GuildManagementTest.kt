package com.guildgain.app

import com.guildgain.app.core.network.dto.FriendsListResponseDto
import com.guildgain.app.core.network.dto.GuildRoleTierDto
import com.guildgain.app.core.network.dto.GuildSummaryDto
import com.guildgain.app.data.repository.GuildGainRepository
import com.guildgain.app.ui.competitions.CompetitionsViewModel
import com.guildgain.app.ui.guilds.GuildsViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GuildManagementTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `GuildsViewModel createGuild clears message cleanly and deleteGuild invokes callback`() = runTest {
        val repo = mockk<GuildGainRepository>(relaxed = true)
        val created = GuildSummaryDto(
            id = "g-1",
            name = "Iron Squad",
            inviteCode = "ABCD1234",
            inviteLink = "guildgain://guild/join/ABCD1234",
            ownerId = "u-1",
            myRole = "OWNER",
            myTierName = "Owner",
            myPermissions = listOf("INVITE_MEMBERS", "MANAGE_ROLES"),
            canDelete = true,
        )
        coEvery { repo.refreshGuilds() } returns Result.success(listOf(created))
        coEvery { repo.getFriends() } returns Result.success(FriendsListResponseDto())
        coEvery { repo.createGuild("Iron Squad", null, null) } returns Result.success(created)
        coEvery { repo.deleteGuild("g-1") } returns Result.success(Unit)

        val vm = GuildsViewModel(repo)
        advanceUntilIdle()

        var createdId: String? = null
        vm.createGuild("Iron Squad", null, null) { createdId = it }
        advanceUntilIdle()

        assertEquals("g-1", createdId)
        assertEquals("Created Iron Squad!", vm.message.value)
        vm.clearMessage()
        assertNull(vm.message.value)

        var deleted = false
        vm.deleteGuild("g-1") { deleted = true }
        advanceUntilIdle()

        assertTrue(deleted)
        coVerify(exactly = 1) { repo.deleteGuild("g-1") }
        assertEquals("Guild deleted", vm.message.value)
    }

    @Test
    fun `GuildsViewModel createGuildTier creates custom tier and refreshes detail`() = runTest {
        val repo = mockk<GuildGainRepository>(relaxed = true)
        val tier = GuildRoleTierDto(
            id = "t-recruiter",
            name = "Recruiter",
            description = "Can invite members",
            color = "#14B8A6",
            position = 25,
            isDefault = false,
            permissions = listOf("INVITE_MEMBERS"),
            memberCount = 0,
        )
        coEvery { repo.refreshGuilds() } returns Result.success(emptyList())
        coEvery { repo.getFriends() } returns Result.success(FriendsListResponseDto())
        coEvery { repo.getGuildDetail("g-1") } returns Result.failure(Exception("skip"))
        coEvery { repo.getGuildLeaderboard("g-1", any()) } returns Result.success(emptyList())
        coEvery { repo.getGuildFeed("g-1") } returns Result.success(emptyList())
        coEvery {
            repo.createGuildTier("g-1", "Recruiter", "Can invite members", "#14B8A6", 25, false, listOf("INVITE_MEMBERS"))
        } returns Result.success(tier)

        val vm = GuildsViewModel(repo)
        advanceUntilIdle()

        var done = false
        vm.createGuildTier(
            guildId = "g-1",
            name = "Recruiter",
            description = "Can invite members",
            color = "#14B8A6",
            position = 25,
            isDefault = false,
            permissions = listOf("INVITE_MEMBERS"),
        ) { done = true }
        advanceUntilIdle()

        assertTrue(done)
        assertEquals("Created tier Recruiter", vm.message.value)
        coVerify(exactly = 1) {
            repo.createGuildTier("g-1", "Recruiter", "Can invite members", "#14B8A6", 25, false, listOf("INVITE_MEMBERS"))
        }
    }

    @Test
    fun `CompetitionsViewModel deleteCompetition deletes and triggers callback`() = runTest {
        val repo = mockk<GuildGainRepository>(relaxed = true)
        coEvery { repo.refreshCompetitions(any()) } returns Result.success(emptyList())
        coEvery { repo.getTemplates() } returns Result.success(emptyList())
        coEvery { repo.refreshGuilds() } returns Result.success(emptyList())
        coEvery { repo.deleteCompetition("c-1") } returns Result.success(Unit)

        val vm = CompetitionsViewModel(repo)
        advanceUntilIdle()

        var deleted = false
        vm.deleteCompetition("c-1") { deleted = true }
        advanceUntilIdle()

        assertTrue(deleted)
        assertEquals("Challenge deleted", vm.message.value)
        coVerify(exactly = 1) { repo.deleteCompetition("c-1") }
    }

    @Test
    fun `GuildsViewModel createGuild surfaces 409 duplicate name error and resets isSubmitting`() = runTest {
        val repo = mockk<GuildGainRepository>(relaxed = true)
        coEvery { repo.refreshGuilds() } returns Result.success(emptyList())
        coEvery { repo.getFriends() } returns Result.success(FriendsListResponseDto())

        val errorBody = """{"error":"Conflict","message":"A guild named \"Iron Squad\" already exists."}"""
        val httpError = retrofit2.HttpException(
            retrofit2.Response.error<GuildSummaryDto>(
                409,
                errorBody.toResponseBody("application/json".toMediaType()),
            ),
        )
        coEvery { repo.createGuild("Iron Squad", null, null) } returns Result.failure(httpError)

        val vm = GuildsViewModel(repo)
        advanceUntilIdle()

        var createdCalled = false
        vm.createGuild("Iron Squad", null, null) { createdCalled = true }
        advanceUntilIdle()

        assertEquals(false, createdCalled)
        assertEquals(false, vm.isSubmitting.value)
        assertTrue(vm.message.value?.contains("already exists") == true)
    }

    @Test
    fun `a change to the guild keeps the leaderboard that was picked`() = runTest {
        val repo = mockk<GuildGainRepository>(relaxed = true)
        coEvery { repo.refreshGuilds() } returns Result.success(emptyList())
        coEvery { repo.getFriends() } returns Result.success(FriendsListResponseDto())
        coEvery { repo.getGuildDetail("g-1") } returns Result.failure(Exception("skip"))
        coEvery { repo.getGuildLeaderboard("g-1", any()) } returns Result.success(emptyList())
        coEvery { repo.getGuildFeed("g-1") } returns Result.success(emptyList())
        coEvery { repo.deleteGuildTier("g-1", "t-1") } returns Result.success(Unit)

        val vm = GuildsViewModel(repo)
        vm.openGuild("g-1", "all_time")
        vm.loadLeaderboard("g-1", "streaks")
        advanceUntilIdle()
        vm.deleteGuildTier("g-1", "t-1")
        advanceUntilIdle()

        coVerify(exactly = 1) { repo.getGuildLeaderboard("g-1", "all_time") }
        coVerify(exactly = 2) { repo.getGuildLeaderboard("g-1", "streaks") }
    }

    @Test
    fun `typing a name searches once, for the whole of it`() = runTest {
        val repo = mockk<GuildGainRepository>(relaxed = true)
        coEvery { repo.refreshGuilds() } returns Result.success(emptyList())
        coEvery { repo.getFriends() } returns Result.success(FriendsListResponseDto())
        coEvery { repo.searchUsers(any()) } returns Result.success(emptyList())

        val vm = GuildsViewModel(repo)
        listOf("ma", "mar", "mart").forEach(vm::searchUsers)
        advanceUntilIdle()

        coVerify(exactly = 1) { repo.searchUsers(any()) }
        coVerify(exactly = 1) { repo.searchUsers("mart") }
    }
}
