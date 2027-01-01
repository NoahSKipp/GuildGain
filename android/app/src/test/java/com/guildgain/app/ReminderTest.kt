package com.guildgain.app

import com.guildgain.app.core.network.dto.CompetitionSummaryDto
import com.guildgain.app.core.network.dto.CurrentPeriodDto
import com.guildgain.app.core.network.dto.DayStatusDto
import com.guildgain.app.core.notifications.dailySlot
import com.guildgain.app.core.notifications.endingStage
import com.guildgain.app.core.notifications.isCompleted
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
    fun `asks again and again, closer together towards midnight`() {
        assertNull(at(17, 59))
        val slots = listOf(at(18), at(20), at(21), at(22), at(22, 30), at(23), at(23, 30))
        assertEquals(slots.size, slots.filterNotNull().toSet().size)
        assertEquals(at(18), at(19, 59))
        assertEquals("2027-01-01|23:30", at(23, 59))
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

    @Test
    fun `a challenge about to end is flagged at each step, whenever that is`() {
        fun stage(end: String) = endingStage(challenge(0.0, end = end), now)?.toMinutes()
        assertNull(stage("2027-01-02T02:01:00Z"))
        assertEquals(360L, stage("2027-01-02T02:00:00Z"))
        assertEquals(180L, stage("2027-01-01T22:00:00Z"))
        assertEquals(60L, stage("2027-01-01T20:45:00Z"))
        assertEquals(30L, stage("2027-01-01T20:30:00Z"))
        assertNull(stage("2027-01-01T19:00:00Z"))
    }
}
