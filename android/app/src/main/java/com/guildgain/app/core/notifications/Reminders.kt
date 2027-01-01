package com.guildgain.app.core.notifications

import com.guildgain.app.core.network.dto.CompetitionSummaryDto
import com.guildgain.app.core.prefs.UnitSystem
import com.guildgain.app.ui.components.formatMetricValue
import java.time.LocalDateTime
import java.time.LocalTime

/** The last hour before midnight, closer together as it runs out, each with its heading. */
private val DAILY_REMINDERS = mapOf(
    LocalTime.of(23, 0) to "Did you finish these today?",
    LocalTime.of(23, 30) to "30 minutes left",
    LocalTime.of(23, 45) to "15 minutes left",
    LocalTime.of(23, 55) to "5 minutes left!",
)

/** One reminder of one day; [key] tells them apart, so each is shown once. */
data class ReminderSlot(val key: String, val title: String)

/** The reminder due at [now]; null before the first one. */
fun dailySlot(now: LocalDateTime): ReminderSlot? =
    DAILY_REMINDERS.entries.lastOrNull { now.toLocalTime() >= it.key }
        ?.let { ReminderSlot("${now.toLocalDate()}|${it.key}", it.value) }

fun nextReminder(now: LocalDateTime): LocalDateTime =
    DAILY_REMINDERS.keys.firstOrNull { it > now.toLocalTime() }?.let { now.toLocalDate().atTime(it) }
        ?: now.toLocalDate().plusDays(1).atTime(DAILY_REMINDERS.keys.first())

/** How far today's quota is from done, or null when there is nothing to remind about. */
fun reminderDetail(challenge: CompetitionSummaryDto, unitSystem: UnitSystem = UnitSystem.METRIC): String? {
    if (!challenge.joined || challenge.myIsEliminated) return null
    // Only a daily quota is due tonight.
    if (challenge.rulesConfig?.cadence != "DAILY") return null
    val quota = challenge.currentPeriod ?: return null
    if (quota.myValue >= quota.effectiveTarget) return null
    fun format(value: Double) = formatMetricValue(value, challenge.metricType, challenge.unitLabel, unitSystem)
    return "${format(quota.myValue).substringBefore(' ')} of ${format(quota.effectiveTarget)}"
}
