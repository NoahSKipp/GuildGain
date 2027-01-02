package com.guildgain.app

import com.guildgain.app.ui.home.cardTimeLeft
import com.guildgain.app.ui.home.cardTimeText
import com.guildgain.app.ui.home.challengeTags
import com.guildgain.app.ui.home.ordinal
import com.guildgain.app.ui.home.ringFraction
import com.guildgain.app.ui.home.showsDuel
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class ChallengeCardTest {
    @Test
    fun `ordinal`() {
        assertEquals(
            listOf("1st", "2nd", "3rd", "4th", "11th", "12th", "13th", "21st"),
            listOf(1, 2, 3, 4, 11, 12, 13, 21).map(::ordinal),
        )
    }

    @Test
    fun `tags are rank and time left`() {
        assertEquals(listOf("3rd", "29d left"), challengeTags(3, 4, "29d left"))
        assertEquals(listOf("5h 10m left"), challengeTags(1, 1, "5h 10m left"))
        assertEquals(listOf("Ended"), challengeTags(null, 4, "Ended"))
        assertEquals(listOf("1st", "Day 4"), challengeTags(1, 2, "Day 4"))
    }

    @Test
    fun `days left are calendar days, as on Compete`() {
        val now = Instant.parse("2027-01-01T13:00:00Z")
        assertEquals("29d left", cardTimeLeft("2027-01-30T11:00:00Z", now, ZoneOffset.UTC))
        assertEquals("5h 0m left", cardTimeLeft("2027-01-01T18:00:00Z", now, ZoneOffset.UTC))
        assertEquals("Ended", cardTimeLeft("2027-01-01T12:00:00Z", now, ZoneOffset.UTC))
    }

    @Test
    fun `a personal daily challenge counts down to the phone's midnight`() {
        val now = Instant.parse("2027-01-01T20:40:00Z")
        val end = "2027-01-31T00:00:00Z"
        assertEquals("3h 20m left", cardTimeText(true, "Day 4", end, now, ZoneOffset.UTC))
        assertEquals("Day 4", cardTimeText(false, "Day 4", end, now, ZoneOffset.UTC))
        assertEquals("30d left", cardTimeText(false, null, end, now, ZoneOffset.UTC))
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
