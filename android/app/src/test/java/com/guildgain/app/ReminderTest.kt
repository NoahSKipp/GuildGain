package com.guildgain.app

import com.guildgain.app.core.network.dto.CompetitionRulesConfigDto
import com.guildgain.app.core.network.dto.CompetitionSummaryDto
import com.guildgain.app.core.network.dto.CurrentPeriodDto
import com.guildgain.app.core.notifications.dailySlot
import com.guildgain.app.core.notifications.nextReminder
import com.guildgain.app.core.notifications.recapSlot
import com.guildgain.app.core.notifications.reminderDetail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class ReminderTest {

    private fun challenge(done: Double, cadence: String = "DAILY") =
        CompetitionSummaryDto(
            id = "c", creatorId = "me", name = "Pushups", sportCategory = "STRENGTH", metricType = "REPS",
            winCondition = "DAILY_QUOTA_STREAK", unitLabel = "pushups",
            rulesConfig = CompetitionRulesConfigDto(cadence = cadence),
            currentPeriod = CurrentPeriodDto(1, 30, "Day 1", 100.0, 100.0, done),
            startTime = "2026-12-01T00:00:00Z", endTime = "2027-02-01T00:00:00Z", status = "ACTIVE", joined = true,
        )

    private fun at(hour: Int, minute: Int = 0) = dailySlot(LocalDateTime.of(2027, 1, 1, hour, minute))?.key

    @Test
    fun `asks in the evening, closer together towards midnight`() {
        assertNull(at(17, 59))
        assertEquals("2027-01-01|18:00", at(18))
        assertEquals("2027-01-01|21:00", at(22, 59))
        assertEquals("2027-01-01|23:00", at(23))
        assertEquals("2027-01-01|23:00", at(23, 29))
        assertEquals("2027-01-01|23:30", at(23, 30))
        assertEquals("2027-01-01|23:45", at(23, 45))
        assertEquals("2027-01-01|23:55", at(23, 59))
    }

    @Test
    fun `the next alarm is the next of those times`() {
        fun next(day: Int, hour: Int, minute: Int) = nextReminder(LocalDateTime.of(2027, 1, day, hour, minute))
        assertEquals(LocalDateTime.of(2027, 1, 1, 8, 0), next(1, 7, 0))
        assertEquals(LocalDateTime.of(2027, 1, 1, 18, 0), next(1, 9, 0))
        assertEquals(LocalDateTime.of(2027, 1, 1, 21, 0), next(1, 18, 0))
        assertEquals(LocalDateTime.of(2027, 1, 1, 23, 0), next(1, 21, 0))
        assertEquals(LocalDateTime.of(2027, 1, 1, 23, 30), next(1, 23, 0))
        assertEquals(LocalDateTime.of(2027, 1, 1, 23, 55), next(1, 23, 46))
        assertEquals(LocalDateTime.of(2027, 1, 2, 8, 0), next(1, 23, 55))
    }

    @Test
    fun `yesterday's recap is announced in the morning only`() {
        fun recap(hour: Int, minute: Int = 0) = recapSlot(LocalDateTime.of(2027, 1, 1, hour, minute))?.key
        assertNull(recap(7, 59))
        assertEquals("2027-01-01|recap", recap(8))
        assertEquals("2027-01-01|recap", recap(11, 59))
        assertNull(recap(12))
    }

    @Test
    fun `a daily quota still short is named with its numbers`() {
        assertEquals("40 of 100 pushups", reminderDetail(challenge(40.0)))
    }

    @Test
    fun `nothing to say once the quota is met`() {
        assertNull(reminderDetail(challenge(100.0)))
    }

    @Test
    fun `a weekly quota is not due today`() {
        assertNull(reminderDetail(challenge(40.0, cadence = "WEEKLY")))
    }
}
