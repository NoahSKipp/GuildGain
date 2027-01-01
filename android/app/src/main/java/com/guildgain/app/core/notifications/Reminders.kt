package com.guildgain.app.core.notifications

import com.guildgain.app.core.network.dto.CompetitionSummaryDto
import com.guildgain.app.core.network.dto.DayStatusDto
import com.guildgain.app.core.prefs.UnitSystem
import com.guildgain.app.ui.components.formatMetricValue
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime

private const val EVENING_HOUR = 20

/** One hour before the day ends at midnight. */
private const val LAST_CALL_HOUR = 23
private val ENDING_NOTICE: Duration = Duration.ofHours(1)

/** Names the daily reminder due at [now], so each is shown once; null during the rest of the day. */
fun dailySlot(now: LocalDateTime): String? = when {
    now.hour >= LAST_CALL_HOUR -> "${now.toLocalDate()}|last"
    now.hour >= EVENING_HOUR -> "${now.toLocalDate()}|evening"
    else -> null
}

fun endsSoon(challenge: CompetitionSummaryDto, now: Instant): Boolean {
    val end = runCatching { Instant.parse(challenge.endTime) }.getOrNull() ?: return false
    return end > now && Duration.between(now, end) <= ENDING_NOTICE
}

/** What is left to do today for one challenge, or null when there is nothing to remind about. */
fun reminderDetail(
    challenge: CompetitionSummaryDto,
    day: DayStatusDto?,
    unitSystem: UnitSystem = UnitSystem.METRIC,
): String? {
    if (!challenge.joined || challenge.myIsEliminated || day?.finished == true) return null
    // Only a daily quota is due tonight; weekly ones label their period differently.
    val quota = challenge.currentPeriod?.takeIf { it.label.startsWith("Day") }
    if (quota != null && quota.myValue < quota.effectiveTarget) {
        fun format(value: Double) = formatMetricValue(value, challenge.metricType, challenge.unitLabel, unitSystem)
        return "${format(quota.myValue).substringBefore(' ')} of ${format(quota.effectiveTarget)}"
    }
    return if (day?.canFinish == true) "ready to finish and post" else null
}
