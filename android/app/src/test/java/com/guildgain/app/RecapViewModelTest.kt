package com.guildgain.app

import com.guildgain.app.core.network.dto.DayStatusDto
import com.guildgain.app.core.network.dto.FeedGoalDto
import com.guildgain.app.core.network.dto.PersonDto
import com.guildgain.app.core.network.dto.RecapChallengeDto
import com.guildgain.app.core.network.dto.RecapDto
import com.guildgain.app.core.network.dto.RecapGuildDto
import com.guildgain.app.core.network.dto.RecapMemberDto
import com.guildgain.app.core.network.dto.RoastDto
import com.guildgain.app.core.prefs.AppSettingsState
import com.guildgain.app.core.prefs.AppSettingsStore
import com.guildgain.app.data.repository.GuildGainRepository
import com.guildgain.app.ui.feed.dayWindow
import com.guildgain.app.ui.recap.CheckEntry
import com.guildgain.app.ui.recap.RecapViewModel
import com.guildgain.app.ui.recap.yesterdayWindow
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class RecapViewModelTest {

    private val repository = mockk<GuildGainRepository>()
    private val store = mockk<AppSettingsStore>(relaxUnitFun = true)
    private val today = dayWindow().localDate
    private val morgan = PersonDto("morgan", "Morgan", "morgan")
    private val roast = RoastDto("r1", PersonDto("me", "Alex", "alex"), "Zero reps.", "now", canDelete = true)

    private fun recap(guildId: String) = RecapDto(
        localDate = "2026-12-30",
        guild = RecapGuildDto(guildId, guildId),
        challenges = listOf(
            RecapChallengeDto("c", "Push-up Ladder", members = listOf(RecapMemberDto(morgan, "NONE"))),
        ),
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        every { store.settings } returns MutableStateFlow(AppSettingsState())
        every { store.recapLastShown("me") } returns null
        coEvery { repository.getMyUserId() } returns Result.success("me")
        coEvery { repository.getGuildIds() } returns Result.success(listOf("g1", "g2"))
        coEvery { repository.getRecap(any(), any()) } answers { Result.success(recap(firstArg())) }
        coEvery { repository.getDayStatus(any(), any()) } returns Result.failure(IOException("not mine"))
        coEvery { repository.getLogRequests() } returns Result.success(emptyList())
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun model() = RecapViewModel(repository, store)

    private fun RecapViewModel.roastsOnMorgan() = state.value.recaps.first().challenges[0].members[0].roasts

    @Test
    fun `the first open of the day shows every guild and dismissing marks it seen`() = runTest {
        val viewModel = model().apply { openIfDue() }

        assertTrue(viewModel.state.value.visible)
        assertEquals(listOf("g1", "g2"), viewModel.state.value.recaps.map { it.guild.id })
        verify(exactly = 0) { store.markRecapShown(any(), any()) }

        viewModel.dismiss()

        assertFalse(viewModel.state.value.visible)
        verify { store.markRecapShown("me", today) }
    }

    @Test
    fun `seen today stays closed, but another account on this phone gets its own`() = runTest {
        every { store.recapLastShown("me") } returns today
        assertFalse(model().apply { openIfDue() }.state.value.visible)

        coEvery { repository.getMyUserId() } returns Result.success("other")
        every { store.recapLastShown("other") } returns null
        assertTrue(model().apply { openIfDue() }.state.value.visible)
    }

    @Test
    fun `offline shows nothing and leaves today unmarked`() = runTest {
        coEvery { repository.getRecap("g2", any()) } returns Result.failure(IOException("offline"))
        val viewModel = model().apply { openIfDue() }

        assertFalse(viewModel.state.value.visible)
        viewModel.dismiss()
        verify(exactly = 0) { store.markRecapShown(any(), any()) }
    }

    @Test
    fun `the guild page opens it again, without marking anything`() = runTest {
        every { store.recapLastShown("me") } returns today
        val viewModel = model().apply { open("g2") }

        assertTrue(viewModel.state.value.visible)
        assertEquals(listOf("g2"), viewModel.state.value.recaps.map { it.guild.id })
        viewModel.dismiss()
        verify(exactly = 0) { store.markRecapShown(any(), any()) }
    }

    @Test
    fun `an old roast opens that day, where there is no roasting`() = runTest {
        val viewModel = model().apply { open("g2", "2026-12-01") }

        assertEquals("2026-12-01", viewModel.state.value.window?.localDate)
        assertFalse(viewModel.state.value.isYesterday)

        viewModel.open("g2")
        assertTrue(viewModel.state.value.isYesterday)
    }

    @Test
    fun `asking for a recap that cannot load says so`() = runTest {
        coEvery { repository.getRecap("g2", any()) } returns Result.failure(IOException("offline"))
        val viewModel = model().apply { open("g2") }

        assertTrue(viewModel.state.value.visible)
        assertNotNull(viewModel.state.value.error)
    }

    @Test
    fun `a sent roast appears on the row and can be removed`() = runTest {
        coEvery { repository.roast("g1", any(), "morgan", "Zero reps.") } returns Result.success(roast)
        coEvery { repository.deleteRoast("g1", "r1") } returns Result.success(Unit)
        val viewModel = model().apply { openIfDue() }

        viewModel.startRoast(morgan)
        viewModel.sendRoast("morgan", " Zero reps. ")

        assertEquals(listOf(roast), viewModel.roastsOnMorgan())
        assertNull(viewModel.state.value.roasting)

        viewModel.deleteRoast("r1")
        assertTrue(viewModel.roastsOnMorgan().isEmpty())
    }

    @Test
    fun `a roast that fails keeps the sheet open with the reason`() = runTest {
        coEvery { repository.roast(any(), any(), any(), any()) } returns Result.failure(IOException("offline"))
        val viewModel = model().apply { openIfDue() }

        viewModel.startRoast(morgan)
        viewModel.sendRoast("morgan", "Zero reps.")

        assertEquals(morgan, viewModel.state.value.roasting)
        assertEquals("offline", viewModel.state.value.error)
    }

    private fun unfinished() {
        coEvery { repository.getGuildIds() } returns Result.success(listOf("g1"))
        coEvery { repository.getRecap("g1", any()) } returns Result.success(
            recap("g1").copy(
                challenges = listOf(
                    RecapChallengeDto(
                        "c", "Push-up Ladder", metricType = "REPS", goal = FeedGoalDto(100.0, "DAY"),
                        members = listOf(RecapMemberDto(PersonDto("me", "Alex", "alex"), "SHORT", 60.0)),
                    ),
                ),
            ),
        )
        coEvery { repository.getCompetitionDetail("c") } returns Result.failure(IOException("offline"))
    }

    private val forty = mapOf("c" to CheckEntry(sets = "2", reps = "20"))

    @Test
    fun `what is left yesterday is asked about first, then logged`() = runTest {
        unfinished()
        coEvery { repository.sendLogRequest(any()) } returns Result.success(lateEntry(status = "APPROVED"))
        val viewModel = model().apply { openIfDue() }
        assertEquals(listOf("c"), viewModel.state.value.due.map { it.challenge.id })

        viewModel.checkOff(forty)

        assertTrue(viewModel.state.value.due.isEmpty())
        assertTrue(viewModel.state.value.visible)
        coVerify(exactly = 1) { repository.sendLogRequest(match { it.value == 40.0 }) }
        coVerify(exactly = 2) { repository.getRecap("g1", any()) }
    }

    @Test
    fun `a failed log stays on the list with the reason`() = runTest {
        unfinished()
        coEvery { repository.sendLogRequest(any()) } returns Result.failure(IOException("offline"))
        val viewModel = model().apply { openIfDue() }

        viewModel.checkOff(forty)

        assertEquals(1, viewModel.state.value.due.size)
        assertFalse(viewModel.state.value.logging)
        assertNotNull(viewModel.state.value.error)
    }

    @Test
    fun `one that has to wait for the guild leaves the list and changes nothing yet`() = runTest {
        unfinished()
        coEvery { repository.sendLogRequest(any()) } returns Result.success(lateEntry())
        val viewModel = model().apply { openIfDue() }

        viewModel.checkOff(forty)

        assertTrue(viewModel.state.value.due.isEmpty())
        coVerify(exactly = 1) { repository.getRecap("g1", any()) }
    }

    @Test
    fun `a challenge already waiting on the guild is not asked about again`() = runTest {
        unfinished()
        val day = yesterdayWindow().localDate
        coEvery { repository.getLogRequests() } returns Result.success(listOf(lateEntry(mine = true, localDate = day)))

        assertTrue(model().apply { openIfDue() }.state.value.due.isEmpty())
    }

    private val open = DayStatusDto(localDate = "2026-12-30", sessionCount = 1, canFinish = true)

    @Test
    fun `a day not yet posted is offered until it is posted`() = runTest {
        unfinished()
        coEvery { repository.getDayStatus("c", any()) } returns Result.success(open)
        val viewModel = model().apply { openIfDue() }
        assertEquals(listOf("c"), viewModel.state.value.unposted.map { it.challenge.id })

        viewModel.posted("c")

        assertTrue(viewModel.state.value.unposted.isEmpty())
    }

    @Test
    fun `logging what was missed makes that day postable`() = runTest {
        unfinished()
        coEvery { repository.getDayStatus("c", any()) } returnsMany
            listOf(Result.success(open.copy(sessionCount = 0, canFinish = false)), Result.success(open))
        coEvery { repository.sendLogRequest(any()) } returns Result.success(lateEntry(status = "APPROVED"))
        val viewModel = model().apply { openIfDue() }
        assertTrue(viewModel.state.value.unposted.isEmpty())

        viewModel.checkOff(forty)

        assertEquals(listOf("c"), viewModel.state.value.unposted.map { it.challenge.id })
    }

    @Test
    fun `what saved before a failure still counts after skipping`() = runTest {
        unfinished()
        fun short(id: String) = RecapChallengeDto(
            id, id, metricType = "REPS", goal = FeedGoalDto(100.0, "DAY"),
            members = listOf(RecapMemberDto(PersonDto("me", "Alex", "alex"), "SHORT", 60.0)),
        )
        coEvery { repository.getRecap("g1", any()) } returns
            Result.success(recap("g1").copy(challenges = listOf(short("c"), short("d"))))
        coEvery { repository.getCompetitionDetail(any()) } returns Result.failure(IOException("no policy"))
        coEvery { repository.getDayStatus("c", any()) } returns Result.success(open)
        coEvery { repository.sendLogRequest(any()) } returns Result.success(lateEntry(status = "APPROVED"))
        coEvery { repository.sendLogRequest(match { it.competitionId == "d" }) } returns
            Result.failure(IOException("offline"))
        val viewModel = model().apply { openIfDue() }

        viewModel.checkOff(mapOf("c" to forty.getValue("c"), "d" to forty.getValue("c")))

        assertEquals(listOf("d"), viewModel.state.value.due.map { it.challenge.id })
        assertNotNull(viewModel.state.value.error)
        coVerify(exactly = 2) { repository.getRecap("g1", any()) }
    }

    @Test
    fun `only challenges you are in are asked about posting`() = runTest {
        model().openIfDue()

        coVerify(exactly = 0) { repository.getDayStatus(any(), any()) }
    }

    @Test
    fun `ticking nothing goes straight to the recap`() = runTest {
        unfinished()
        val viewModel = model().apply { openIfDue() }

        viewModel.checkOff(emptyMap())

        assertTrue(viewModel.state.value.due.isEmpty())
        assertTrue(viewModel.state.value.visible)
        coVerify(exactly = 0) { repository.sendLogRequest(any()) }
    }
}
