package com.guildgain.app

import com.guildgain.app.core.network.dto.CompetitionSummaryDto
import com.guildgain.app.core.network.dto.CurrentPeriodDto
import com.guildgain.app.core.network.dto.DayStatusDto
import com.guildgain.app.core.notifications.dailySlot
import com.guildgain.app.core.notifications.endsSoon
import com.guildgain.app.core.notifications.reminderDetail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime

class ReminderTest {

    private val now = Instant.parse("2027-01-01T20:00:00Z")

    private fun challenge(done: Double, label: String = "Day 1", end: String = "2027-02-01T00:00:00Z") =
        CompetitionSummaryDto(
            id = "c", creatorId = "me", name = "Pushups", sportCategory = "STRENGTH", metricType = "REPS",
            winCondition = "DAILY_QUOTA_STREAK", unitLabel = "pushups",
            currentPeriod = CurrentPeriodDto(1, 30, label, 100.0, 100.0, done),
            startTime = "2026-12-01T00:00:00Z", endTime = end, status = "ACTIVE", joined = true,
        )

    private val logged = DayStatusDto(localDate = "2027-01-01", sessionCount = 1, canFinish = true)

    private fun at(hour: Int, minute: Int = 0) = dailySlot(LocalDateTime.of(2027, 1, 1, hour, minute))

    @Test
    fun `asks in the evening and again in the last hour`() {
        assertNull(at(19, 59))
        assertEquals("2027-01-01|evening", at(20))
        assertEquals("2027-01-01|evening", at(22, 59))
        assertEquals("2027-01-01|last", at(23))
    }

    @Test
    fun `a daily quota still short is named with its numbers`() {
        assertEquals("40 of 100 pushups", reminderDetail(challenge(40.0), null))
    }

    @Test
    fun `a logged day not yet finished asks for the post`() {
        assertEquals("ready to finish and post", reminderDetail(challenge(100.0), logged))
    }

    @Test
    fun `nothing to say once finished, or once the quota is met with no post to make`() {
        assertNull(reminderDetail(challenge(40.0), logged.copy(finished = true, canFinish = false)))
        assertNull(reminderDetail(challenge(100.0), null))
    }

    @Test
    fun `a weekly quota is not due today`() {
        assertNull(reminderDetail(challenge(40.0, label = "Week 1"), null))
    }

    @Test
    fun `a challenge ending within the hour is flagged whenever that is`() {
        assertTrue(endsSoon(challenge(0.0, end = "2027-01-01T20:45:00Z"), now))
        assertFalse(endsSoon(challenge(0.0, end = "2027-01-01T22:00:00Z"), now))
        assertFalse(endsSoon(challenge(0.0, end = "2027-01-01T19:00:00Z"), now))
    }
}
