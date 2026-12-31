package com.guildgain.app

import com.guildgain.app.ui.home.challengeSubtitle
import com.guildgain.app.ui.home.ordinal
import com.guildgain.app.ui.home.ringFraction
import com.guildgain.app.ui.home.showsDuel
import org.junit.Assert.assertEquals
import org.junit.Test

class ChallengeCardTest {
    @Test
    fun `ordinal`() {
        assertEquals(
            listOf("1st", "2nd", "3rd", "4th", "11th", "12th", "13th", "21st"),
            listOf(1, 2, 3, 4, 11, 12, 13, 21).map(::ordinal),
        )
    }

    @Test
    fun `subtitle`() {
        assertEquals("1st · 1.1 km ahead · 2d 3h left", challengeSubtitle(1, 4, "1.1 km ahead", "2d 3h left"))
        assertEquals("2d left", challengeSubtitle(1, 1, null, "2d left"))
        assertEquals("Ended", challengeSubtitle(null, 4, null, "Ended"))
    }

    @Test
    fun `ring`() {
        assertEquals(0.72f, ringFraction(7.2, 10.0, 8.0), 0.001f)
        assertEquals(0.5f, ringFraction(5.0, null, 10.0), 0.001f)
        assertEquals(0f, ringFraction(0.0, null, 0.0), 0.001f)
        assertEquals(1f, ringFraction(12.0, 10.0, 12.0), 0.001f)
    }

    @Test
    fun `a daily target already covered fills the ring`() {
        assertEquals(1f, ringFraction(0.0, 0.0, 200.0), 0.001f)
    }

    @Test
    fun `two people in a daily challenge still see the quota`() {
        assertEquals(true, showsDuel(headToHead = true, daily = false))
        assertEquals(false, showsDuel(headToHead = true, daily = true))
        assertEquals(false, showsDuel(headToHead = false, daily = false))
    }
}
