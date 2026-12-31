package com.guildgain.app

import com.guildgain.app.core.network.dto.FeedGoalDto
import com.guildgain.app.core.network.dto.TotalDto
import com.guildgain.app.ui.feed.barLabel
import com.guildgain.app.ui.feed.dayCaption
import com.guildgain.app.ui.feed.formatTotals
import com.guildgain.app.ui.feed.goalFraction
import com.guildgain.app.ui.feed.toBars
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FeedMathTest {
    private fun reps(value: Double) = TotalDto("REPS", value)

    @Test
    fun `a day short of its quota says how far it got`() {
        val goal = FeedGoalDto(50.0, "DAY")
        assertEquals(0.6f, goalFraction(listOf(reps(30.0)), goal)!!, 0.001f)
        assertEquals("60% of 50 reps today · 2 sessions", dayCaption(listOf(reps(30.0)), goal, null, 2))
    }

    @Test
    fun `a met quota says so`() {
        val goal = FeedGoalDto(50.0, "DAY")
        assertEquals("Goal of 50 reps met · 1 session", dayCaption(listOf(reps(60.0)), goal, null, 1))
    }

    @Test
    fun `week and whole challenge targets are a share, not a finished day`() {
        assertEquals(
            "30% of this week's 100 reps · 1 session",
            dayCaption(listOf(reps(30.0)), FeedGoalDto(100.0, "WEEK"), null, 1),
        )
        assertEquals(
            "<1% of the 10,000 reps target · 1 session",
            dayCaption(listOf(reps(30.0)), FeedGoalDto(10_000.0, "CHALLENGE"), null, 1),
        )
    }

    @Test
    fun `no target means the day is simply complete`() {
        assertNull(goalFraction(listOf(reps(30.0)), null))
        assertEquals("Day complete · 3 sessions", dayCaption(listOf(reps(30.0)), null, null, 3))
    }

    @Test
    fun `seconds read as time`() {
        fun seconds(value: Double) = formatTotals(listOf(TotalDto("DURATION_SECONDS", value)), null)
        assertEquals("45s", seconds(45.0))
        assertEquals("1m 30s", seconds(90.0))
        assertEquals("1h 5m", seconds(3900.0))
        assertEquals("1:30", barLabel(TotalDto("DURATION_SECONDS", 90.0)))
    }

    @Test
    fun `one workout is singular`() {
        assertEquals("1 workout", formatTotals(listOf(TotalDto("WORKOUT_COUNT", 1.0)), null))
    }

    @Test
    fun `a long day is merged into no more than thirty bars`() {
        val bars = toBars(List(100) { reps(1.0) })
        assertEquals(25, bars.size)
        assertEquals(100.0, bars.sumOf { it.value }, 0.001)
        assertEquals(14, toBars(List(14) { reps(1.0) }).size)
    }
}
