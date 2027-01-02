package com.guildgain.app

import com.guildgain.app.ui.approvals.dayName
import com.guildgain.app.ui.approvals.stillPostable
import com.guildgain.app.ui.approvals.voteCardLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class ApprovalTextTest {

    private val today = LocalDate.parse("2026-12-31")

    @Test
    fun `a day is yesterday only until it is older`() {
        assertEquals("yesterday", dayName("2026-12-30", today))
        assertEquals("Tue, Dec 29", dayName("2026-12-29", today))
    }

    @Test
    fun `the vote card names who is asking and the nearest deadline`() {
        val waiting = listOf(
            lateEntry(from = "alex", closesAt = "2027-01-01T00:00:00Z"),
            lateEntry(from = "sam", closesAt = "2027-01-01T05:00:00Z"),
        )
        assertEquals("From alex and sam, closes tonight", voteCardLine(waiting, ZoneOffset.UTC, today))
        assertEquals(
            "From alex, closes tomorrow",
            voteCardLine(listOf(lateEntry(closesAt = "2027-01-01T05:00:00Z")), ZoneOffset.UTC, today),
        )
    }

    @Test
    fun `an approved day can be posted for a day after its vote closed`() {
        val approved = lateEntry(status = "APPROVED", closesAt = "2027-01-01T00:00:00Z")

        assertTrue(approved.stillPostable(Instant.parse("2027-01-01T12:00:00Z")))
        assertFalse(approved.stillPostable(Instant.parse("2027-01-02T02:00:00Z")))
        assertFalse(lateEntry().stillPostable(Instant.parse("2027-01-01T12:00:00Z")))
    }
}
