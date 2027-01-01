package com.guildgain.app.core.notifications

import com.guildgain.app.core.network.dto.CompetitionSummaryDto
import com.guildgain.app.core.network.dto.DayStatusDto
import com.guildgain.app.core.prefs.UnitSystem
import com.guildgain.app.ui.components.formatMetricValue
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime

/** Closer together as midnight nears. */
private val DAILY_TIMES = listOf("18:00", "20:00", "21:00", "22:00", "22:30", "23:00", "23:30")
    .map(LocalTime::parse)

/** Time left before a challenge ends, shortest first. */
private val ENDING_NOTICES = listOf(30L, 60L, 180L, 360L).map(Duration::ofMinutes)

/** Names the daily reminder due at [now], so each is shown once; null before the first one. */
fun dailySlot(now: LocalDateTime): String? =
    DAILY_TIMES.lastOrNull { now.toLocalTime() >= it }?.let { "${now.toLocalDate()}|$it" }

/** The closest notice [challenge] has reached, or null if it is over or not ending yet. */
fun endingStage(challenge: CompetitionSummaryDto, now: Instant): Duration? {
    val end = runCatching { Instant.parse(challenge.endTime) }.getOrNull()?.takeIf { it > now } ?: return null
    val left = Duration.between(now, end)
    return ENDING_NOTICES.firstOrNull { left <= it }
}

/** This period's quota is met, or for a challenge without one, its overall target. */
fun isCompleted(challenge: CompetitionSummaryDto): Boolean =
    challenge.currentPeriod?.let { it.myValue >= it.effectiveTarget }
        ?: challenge.targetValue?.let { challenge.myCurrentValue >= it }
        ?: false

/** How far today's quota is from done, or null when there is nothing to remind about. */
fun reminderDetail(
    challenge: CompetitionSummaryDto,
    day: DayStatusDto?,
    unitSystem: UnitSystem = UnitSystem.METRIC,
): String? {
    if (!challenge.joined || challenge.myIsEliminated || day?.finished == true) return null
    // Only a daily quota is due tonight; weekly ones label their period differently.
    val quota = challenge.currentPeriod?.takeIf { it.label.startsWith("Day") } ?: return null
    if (isCompleted(challenge)) return null
    fun format(value: Double) = formatMetricValue(value, challenge.metricType, challenge.unitLabel, unitSystem)
    return "${format(quota.myValue).substringBefore(' ')} of ${format(quota.effectiveTarget)}"
}
