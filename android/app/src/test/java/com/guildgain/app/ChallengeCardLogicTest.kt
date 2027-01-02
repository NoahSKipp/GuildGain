package com.guildgain.app

import com.guildgain.app.core.network.dto.CurrentPeriodDto
import com.guildgain.app.core.network.dto.PayoutBreakdownDto
import com.guildgain.app.core.network.dto.ProgressionConfigDto
import com.guildgain.app.ui.competitions.expectedByNow
import com.guildgain.app.ui.competitions.groupMarkers
import com.guildgain.app.ui.competitions.prizeLabel
import com.guildgain.app.ui.competitions.showsLogButton
import com.guildgain.app.ui.competitions.splitAmount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChallengeCardLogicTest {

    private fun day(done: Double) =
        CurrentPeriodDto(periodNumber = 2, totalPeriods = 365, label = "Day 2", target = 2.0, effectiveTarget = 2.0, myValue = done)

    @Test
    fun `a met quota hides the button only where extra does not count`() {
        assertTrue(showsLogButton(true, "ACTIVE", "DAILY_QUOTA_STREAK", day(1.0)))
        assertFalse(showsLogButton(true, "ACTIVE", "DAILY_QUOTA_STREAK", day(2.0)))
        assertFalse(showsLogButton(true, "ACTIVE", "LAST_STANDING", day(3.0)))
        assertTrue(showsLogButton(true, "ACTIVE", "MOST_IN_TIMEFRAME", day(2.0)))
        assertTrue(showsLogButton(true, "ACTIVE", "FIRST_TO_GOAL", null))
    }

    @Test
    fun `only a joined, running challenge can be logged to`() {
        assertFalse(showsLogButton(false, "ACTIVE", "MOST_IN_TIMEFRAME", null))
        assertFalse(showsLogButton(true, "UPCOMING", "MOST_IN_TIMEFRAME", null))
        assertFalse(showsLogButton(true, "COMPLETED", "MOST_IN_TIMEFRAME", null))
    }

    @Test
    fun `the prize reads once, and says how it is split`() {
        val all = PayoutBreakdownDto("WINNER_TAKE_ALL", 3525, 0, 0)
        val split = PayoutBreakdownDto("TOP_HEAVY_75_25", 750, 250, 0)

        assertEquals("Win 3525 XP", prizeLabel(all, "ACTIVE"))
        assertEquals("1st 750 · 2nd 250 XP", prizeLabel(split, "UPCOMING"))
        assertEquals("3525 XP", prizeLabel(all, "COMPLETED"))
        assertNull(prizeLabel(PayoutBreakdownDto("WINNER_TAKE_ALL", 0, 0, 0), "ACTIVE"))
    }

    @Test
    fun `the target by now adds up each day's quota`() {
        // 1 + 2 + ... + 200
        assertEquals(20100.0, expectedByNow(ProgressionConfigDto("LINEAR", 1.0, increment = 1.0), 200)!!, 0.001)
        assertEquals(150.0, expectedByNow(ProgressionConfigDto("FIXED", 50.0), 3)!!, 0.001)
        // 10, 10, 15, 15, 20
        assertEquals(70.0, expectedByNow(ProgressionConfigDto("STEP_UP", 10.0, increment = 5.0, everyNPeriods = 2), 5)!!, 0.001)
        // 10, 20, 25, 25
        assertEquals(80.0, expectedByNow(ProgressionConfigDto("MULTIPLICATIVE", 10.0, multiplier = 2.0, maxTarget = 25.0), 4)!!, 0.001)
        // 5, 8, then the last one repeats
        assertEquals(21.0, expectedByNow(ProgressionConfigDto("EXPLICIT_SCHEDULE", schedule = listOf(5.0, 8.0)), 3)!!, 0.001)
        assertNull(expectedByNow(null, 3))
    }

    @Test
    fun `icons that would collide form a group, with the viewer in front`() {
        val groups = groupMarkers(
            listOf("sam" to 10f, "morgan" to 100f, "alex" to 110f, "jamie" to 200f),
            closerThan = 22f,
            viewerId = "alex",
        )

        assertEquals(listOf(listOf("sam"), listOf("alex", "morgan"), listOf("jamie")), groups.map { it.ids })
        assertEquals(100f, groups[1].position, 0.001f)
    }

    @Test
    fun `an amount splits from its unit`() {
        assertEquals("66,795" to "pushups", splitAmount("66,795 pushups"))
        assertEquals("5.0" to "km", splitAmount("5.0 km"))
        assertEquals("3" to "", splitAmount("3"))
    }
}
