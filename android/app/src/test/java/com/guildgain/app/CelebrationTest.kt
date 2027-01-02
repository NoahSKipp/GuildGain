package com.guildgain.app

import com.guildgain.app.core.network.dto.CompetitionDetailDto
import com.guildgain.app.core.network.dto.CompetitionParticipantDto
import com.guildgain.app.core.network.dto.CompetitionRulesConfigDto
import com.guildgain.app.core.network.dto.CurrentPeriodDto
import com.guildgain.app.ui.feed.CelebrationStats
import com.guildgain.app.ui.feed.DayMark
import com.guildgain.app.ui.feed.celebrationHeadline
import com.guildgain.app.ui.feed.celebrationLine
import com.guildgain.app.ui.feed.celebrationStats
import com.guildgain.app.ui.feed.ringFraction
import com.guildgain.app.ui.feed.weekMarks
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class CelebrationTest {

    private fun player(id: String, rank: Int, value: Double = 0.0) =
        CompetitionParticipantDto(userId = id, username = id, displayName = id, rank = rank, currentValue = value)

    private fun detail(
        period: CurrentPeriodDto? = null,
        target: Double? = null,
        players: List<CompetitionParticipantDto> = listOf(player("you", 1), player("me", 2, 5.0)),
        cadence: String = "DAILY",
    ) = mockk<CompetitionDetailDto> {
        every { currentPeriod } returns period
        every { targetValue } returns target
        every { participants } returns players
        every { rulesConfig } returns CompetitionRulesConfigDto(cadence = cadence)
    }

    private fun period(done: Double) = CurrentPeriodDto(1, 31, "Day 1", 5.0, 5.0, done)

    @Test
    fun `a reached daily quota gives place, players and percent`() {
        val stats = celebrationStats(detail(period = period(5.2)), "me")

        assertEquals(CelebrationStats(rank = 2, players = 2, percent = 104, reached = true, daily = true), stats)
        assertEquals("Today's target is in the bag", celebrationLine(stats))
    }

    @Test
    fun `just short of the target never rounds up to it`() {
        val stats = celebrationStats(detail(period = period(4.999)), "me")

        assertEquals(99, stats.percent)
        assertEquals("Another day logged", celebrationLine(stats))
    }

    @Test
    fun `without periods the percent is of the whole goal`() {
        val stats = celebrationStats(detail(target = 4.0, cadence = "NONE"), "me")

        assertEquals(125, stats.percent)
        assertEquals("Your target is in the bag", celebrationLine(stats))
    }

    @Test
    fun `no target means no percent and a full ring`() {
        val stats = celebrationStats(detail(), "me")

        assertNull(stats.percent)
        assertEquals(1f, ringFraction(stats), 0f)
    }

    @Test
    fun `playing alone or being unknown shows no place`() {
        assertNull(celebrationStats(detail(players = listOf(player("me", 1))), "me").rank)
        assertNull(celebrationStats(detail(), "stranger").rank)
        assertNull(celebrationStats(null, "me").rank)
    }

    @Test
    fun `the ring stops part way short of the target and never overfills`() {
        assertEquals(0.4f, ringFraction(CelebrationStats(percent = 40)), 0.001f)
        assertEquals(1f, ringFraction(CelebrationStats(percent = 130)), 0f)
    }

    @Test
    fun `the headline uses the first name when there is one`() {
        assertEquals("Nicely done, Alex", celebrationHeadline("Alex Morgan"))
        assertEquals("Nicely done", celebrationHeadline("  "))
    }

    // 2 January 2027 is a Saturday.
    private val saturday = LocalDate.of(2027, 1, 2)

    @Test
    fun `week marks cover the days the streak reaches back to`() {
        val d = DayMark.DONE
        val no = DayMark.EMPTY

        assertEquals(listOf(no, no, no, d, d, DayMark.TODAY, no), weekMarks(saturday, 3))
        assertEquals(listOf(d, d, d, d, d, DayMark.TODAY, no), weekMarks(saturday, 40))
        assertEquals(listOf(no, no, no, no, no, DayMark.TODAY, no), weekMarks(saturday, 1))
    }
}
