package com.guildgain.app

import com.guildgain.app.core.network.dto.CompetitionSummaryDto
import com.guildgain.app.core.network.dto.CurrentPeriodDto
import com.guildgain.app.core.network.dto.DayStatusDto
import com.guildgain.app.core.notifications.dailySlot
import com.guildgain.app.core.notifications.isCompleted
import com.guildgain.app.core.notifications.nextReminder
import com.guildgain.app.core.notifications.reminderDetail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class ReminderTest {

    private fun challenge(done: Double, label: String = "Day 1") =
        CompetitionSummaryDto(
            id = "c", creatorId = "me", name = "Pushups", sportCategory = "STRENGTH", metricType = "REPS",
            winCondition = "DAILY_QUOTA_STREAK", unitLabel = "pushups",
            currentPeriod = CurrentPeriodDto(1, 30, label, 100.0, 100.0, done),
            startTime = "2026-12-01T00:00:00Z", endTime = "2027-02-01T00:00:00Z", status = "ACTIVE", joined = true,
        )

    private val logged = DayStatusDto(localDate = "2027-01-01", sessionCount = 1, canFinish = true)

    private fun at(hour: Int, minute: Int = 0) = dailySlot(LocalDateTime.of(2027, 1, 1, hour, minute))

    @Test
    fun `asks only in the last hour, closer together towards midnight`() {
        assertNull(at(22, 59))
        assertEquals("2027-01-01|23:00", at(23))
        assertEquals("2027-01-01|23:00", at(23, 29))
        assertEquals("2027-01-01|23:30", at(23, 30))
        assertEquals("2027-01-01|23:45", at(23, 45))
        assertEquals("2027-01-01|23:55", at(23, 59))
    }

    @Test
    fun `the next alarm is the next of those times`() {
        fun next(day: Int, hour: Int, minute: Int) = nextReminder(LocalDateTime.of(2027, 1, day, hour, minute))
        assertEquals(LocalDateTime.of(2027, 1, 1, 23, 0), next(1, 9, 0))
        assertEquals(LocalDateTime.of(2027, 1, 1, 23, 30), next(1, 23, 0))
        assertEquals(LocalDateTime.of(2027, 1, 1, 23, 55), next(1, 23, 46))
        assertEquals(LocalDateTime.of(2027, 1, 2, 23, 0), next(1, 23, 55))
    }

    @Test
    fun `a daily quota still short is named with its numbers`() {
        assertEquals("40 of 100 pushups", reminderDetail(challenge(40.0), null))
    }

    @Test
    fun `nothing to say once the quota is met or the day is finished`() {
        assertNull(reminderDetail(challenge(100.0), null))
        assertNull(reminderDetail(challenge(40.0), logged.copy(finished = true, canFinish = false)))
    }

    @Test
    fun `completed means the period quota, or else the overall target`() {
        assertTrue(isCompleted(challenge(100.0, label = "Week 1")))
        assertFalse(isCompleted(challenge(40.0)))
        val total = challenge(0.0).copy(currentPeriod = null, targetValue = 500.0)
        assertFalse(isCompleted(total.copy(myCurrentValue = 499.0)))
        assertTrue(isCompleted(total.copy(myCurrentValue = 500.0)))
        assertFalse(isCompleted(total.copy(targetValue = null, myCurrentValue = 900.0)))
    }

    @Test
    fun `a weekly quota is not due today`() {
        assertNull(reminderDetail(challenge(40.0, label = "Week 1"), null))
    }
}
