package com.guildgain.app

import com.guildgain.app.core.network.dto.DayWindowDto
import com.guildgain.app.core.network.dto.RecapChallengeDto
import com.guildgain.app.core.network.dto.RecapDto
import com.guildgain.app.core.network.dto.RecapGuildDto
import com.guildgain.app.ui.recap.labelRows
import com.guildgain.app.ui.recap.recapLine
import com.guildgain.app.ui.recap.recapWindow
import com.guildgain.app.ui.recap.shouldShowRecap
import com.guildgain.app.ui.recap.timelinePosition
import com.guildgain.app.ui.recap.worthShowing
import com.guildgain.app.ui.recap.yesterdayWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

class RecapLogicTest {

    @Test
    fun `yesterday is the previous date even when the clocks change`() {
        // Britain springs forward on 28 March 2027, so that day lasts 23 hours.
        val window = yesterdayWindow(Instant.parse("2027-03-29T09:00:00Z"), ZoneId.of("Europe/London"))
        assertEquals("2027-03-28", window.localDate)
        assertEquals(23, Duration.between(Instant.parse(window.dayStart), Instant.parse(window.dayEnd)).toHours())
    }

    @Test
    fun `an older roast opens its own day`() {
        val now = Instant.parse("2026-12-31T09:00:00Z")
        val zone = ZoneId.of("UTC")
        assertEquals("2026-12-28", recapWindow("2026-12-28", now, zone).localDate)
        // Nothing to ask for: no date, a day still running for this viewer, or nonsense from outside.
        for (date in listOf(null, "2026-12-31", "2027-01-02", "../me")) {
            assertEquals("2026-12-30", recapWindow(date, now, zone).localDate)
        }
    }

    @Test
    fun `shows once a day unless switched off`() {
        assertTrue(shouldShowRecap(true, null, "2026-12-31"))
        assertTrue(shouldShowRecap(true, "2026-12-30", "2026-12-31"))
        assertFalse(shouldShowRecap(true, "2026-12-31", "2026-12-31"))
        assertFalse(shouldShowRecap(false, null, "2026-12-31"))
    }

    @Test
    fun `hidden and empty guilds are not worth showing`() {
        fun recap(name: String, hidden: Boolean = false, challenges: Int = 1) = RecapDto(
            localDate = "2026-12-30",
            guild = RecapGuildDto(name, name),
            hidden = hidden,
            challenges = List(challenges) { RecapChallengeDto(id = "c$it", name = "Morning miles") },
        )
        val shown = worthShowing(listOf(recap("a"), recap("b", hidden = true), recap("c", challenges = 0)))
        assertEquals(listOf("a"), shown.map { it.guild.id })
    }

    @Test
    fun `the timeline runs from 6am to 10pm`() {
        val window = DayWindowDto("2026-12-30", "2026-12-30T00:00:00Z", "2026-12-31T00:00:00Z")
        assertEquals(0f, timelinePosition("2026-12-30T06:00:00Z", window), 0.001f)
        assertEquals(0.5f, timelinePosition("2026-12-30T14:00:00.000Z", window), 0.001f)
        assertEquals(1f, timelinePosition("2026-12-30T23:00:00Z", window), 0.001f)
        assertEquals(0f, timelinePosition("2026-12-30T01:00:00Z", window), 0.001f)
    }

    @Test
    fun `recap line`() {
        assertEquals("Done · first in", recapLine("Done", listOf("first in", "done in one go")))
        assertEquals("Short", recapLine("Short", emptyList()))
    }

    @Test
    fun `times that would overlap drop to the next line`() {
        assertEquals(listOf(0, 0, 0), labelRows(listOf(0f, 100f, 200f), 50f))
        assertEquals(listOf(0, 1, 2, 0), labelRows(listOf(0f, 10f, 20f, 60f), 50f))
        assertEquals(emptyList<Int>(), labelRows(emptyList(), 50f))
    }
}
