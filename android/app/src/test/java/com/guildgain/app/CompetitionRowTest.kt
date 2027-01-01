package com.guildgain.app

import com.guildgain.app.core.network.dto.CompetitionSummaryDto
import com.guildgain.app.core.prefs.UnitSystem
import com.guildgain.app.ui.competitions.competitionRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class CompetitionRowTest {
    private val now = Instant.parse("2026-12-20T12:00:00Z")

    private fun comp(
        status: String = "ACTIVE",
        start: String = "2026-12-18T00:00:00Z",
        end: String = "2026-12-22T18:00:00Z",
        joined: Boolean = true,
        guild: String? = "Sunday Striders",
    ) = CompetitionSummaryDto(
        id = "c", creatorId = "u", name = "10K Week", sportCategory = "RUNNING",
        metricType = "DISTANCE_KM", winCondition = "FIRST_TO_GOAL", targetValue = 10.0,
        startTime = start, endTime = end, status = status, guildName = guild,
        joined = joined, myCurrentValue = 7.2, myRank = 1, leaderValue = 7.2,
    )

    private fun row(c: CompetitionSummaryDto) = competitionRow(c, UnitSystem.METRIC, now, ZoneOffset.UTC)

    @Test
    fun `active and joined`() {
        val row = row(comp())
        assertEquals("Sunday Striders · 2 days left", row.meta)
        assertEquals("1st", row.trailing)
        assertEquals(0.72f, row.progress!!, 0.001f)
        assertEquals("7.2 of 10.0 km", row.progressLabel)
    }

    @Test
    fun `a tie still being played for`() {
        val tied = comp(status = "COMPLETED").copy(tiebreakerPhase = "VOTE")
        assertEquals("Sunday Striders · tiebreaker on", row(tied).meta)
        assertEquals("Sunday Striders · ended Dec 22", row(tied.copy(tiebreakerPhase = "DONE")).meta)
    }

    @Test
    fun `ends today`() {
        assertEquals("Sunday Striders · ends today", row(comp(end = "2026-12-20T23:00:00Z")).meta)
    }

    @Test
    fun `upcoming`() {
        val row = row(comp(status = "UPCOMING", start = "2026-12-22T06:00:00Z", end = "2026-12-29T06:00:00Z"))
        assertEquals("Sunday Striders · starts in 2 days", row.meta)
        assertNull(row.progress)
    }

    @Test
    fun `completed`() {
        val row = row(comp(status = "COMPLETED", start = "2026-12-17T00:00:00Z", end = "2026-12-24T18:00:00Z"))
        assertEquals("Sunday Striders · ended Dec 24", row.meta)
        assertEquals("1st", row.trailing)
        assertNull(row.progress)
    }

    @Test
    fun `not joined and no guild`() {
        val row = row(comp(joined = false, guild = null))
        assertEquals("2 days left", row.meta)
        assertNull(row.trailing)
        assertNull(row.progress)
    }
}
