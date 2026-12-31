package com.guildgain.app

import com.guildgain.app.core.network.dto.DayStatusDto
import com.guildgain.app.ui.feed.FinishState
import com.guildgain.app.ui.feed.dayWindow
import com.guildgain.app.ui.feed.finishState
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

class FinishDayTest {

    @Test
    fun `day window uses the local date, not the UTC one`() {
        val window = dayWindow(Instant.parse("2026-12-31T23:30:00Z"), ZoneId.of("Asia/Kolkata"))
        assertEquals("2027-01-01", window.localDate)
        assertEquals("2026-12-31T18:30:00Z", window.dayStart)
        assertEquals("2027-01-01T18:30:00Z", window.dayEnd)
    }

    @Test
    fun `clock change day is 23 hours long`() {
        val window = dayWindow(Instant.parse("2026-03-29T12:00:00Z"), ZoneId.of("Europe/London"))
        val length = Duration.between(Instant.parse(window.dayStart), Instant.parse(window.dayEnd))
        assertEquals(23L, length.toHours())
    }

    @Test
    fun `finish button follows guild and day status`() {
        val empty = DayStatusDto(localDate = "2026-12-31")
        val ready = empty.copy(sessionCount = 2, canFinish = true)
        val done = empty.copy(sessionCount = 2, finished = true)

        assertEquals(FinishState.HIDDEN, finishState(hasGuild = false, status = ready))
        assertEquals(FinishState.DISABLED, finishState(hasGuild = true, status = null))
        assertEquals(FinishState.DISABLED, finishState(hasGuild = true, status = empty))
        assertEquals(FinishState.ENABLED, finishState(hasGuild = true, status = ready))
        assertEquals(FinishState.FINISHED, finishState(hasGuild = true, status = done))
    }
}
