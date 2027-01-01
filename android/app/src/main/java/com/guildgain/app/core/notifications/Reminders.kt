package com.guildgain.app.core.notifications

import com.guildgain.app.core.network.dto.CompetitionSummaryDto
import com.guildgain.app.core.network.dto.DayStatusDto
import com.guildgain.app.core.prefs.UnitSystem
import com.guildgain.app.ui.components.formatMetricValue
import java.time.LocalDateTime
import java.time.LocalTime

/** The last hour before midnight, closer together as it runs out. */
private val DAILY_TIMES = listOf("23:00", "23:30", "23:45", "23:55").map(LocalTime::parse)

/** Names the daily reminder due at [now], so each is shown once; null before the first one. */
fun dailySlot(now: LocalDateTime): String? =
    DAILY_TIMES.lastOrNull { now.toLocalTime() >= it }?.let { "${now.toLocalDate()}|$it" }

fun nextReminder(now: LocalDateTime): LocalDateTime =
    DAILY_TIMES.firstOrNull { it > now.toLocalTime() }?.let { now.toLocalDate().atTime(it) }
        ?: now.toLocalDate().plusDays(1).atTime(DAILY_TIMES.first())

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
