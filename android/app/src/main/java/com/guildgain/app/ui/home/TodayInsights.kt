package com.guildgain.app.ui.home

import com.guildgain.app.core.database.CachedActivityEntity
import com.guildgain.app.core.database.CachedCompetitionEntity
import com.guildgain.app.core.network.dto.CompetitionDetailDto
import com.guildgain.app.core.network.dto.GuildLeaderboardEntryDto
import com.guildgain.app.core.prefs.UnitSystem
import com.guildgain.app.core.prefs.WeekStartDay
import com.guildgain.app.ui.components.PunchCardCell
import com.guildgain.app.ui.components.PunchDotState
import com.guildgain.app.ui.components.formatDistanceValue
import com.guildgain.app.ui.components.formatMetricValue
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

enum class HealthCadenceMetric(val label: String, val metricType: String) {
    STEPS("Steps", "STEPS"),
    DISTANCE_KM("km", "DISTANCE_KM"),
    ACTIVE_MINUTES("min", "ACTIVE_MINUTES"),
    VOLUME_KG("kg", "VOLUME_KG"),
}

data class DailyMetricBucket(
    val date: LocalDate,
    val dayLabel: String,
    val isToday: Boolean,
    val isFuture: Boolean = false,
    val steps: Double = 0.0,
    val distanceKm: Double = 0.0,
    val activeMinutes: Double = 0.0,
    val volumeKg: Double = 0.0,
    val caloriesKcal: Double = 0.0,
    val hasActivity: Boolean = false,
) {
    fun valueFor(metric: HealthCadenceMetric): Double = when (metric) {
        HealthCadenceMetric.STEPS -> steps
        HealthCadenceMetric.DISTANCE_KM -> distanceKm
        HealthCadenceMetric.ACTIVE_MINUTES -> activeMinutes
        HealthCadenceMetric.VOLUME_KG -> volumeKg
    }
}

data class DailyHealthSummary(
    val stepsToday: Int = 0,
    val steps7dAvg: Int = 0,
    val stepsDeltaPct: Int? = null,
    val distanceKmToday: Double = 0.0,
    val distanceKm7dTotal: Double = 0.0,
    val activeMinutesToday: Int = 0,
    val activeMinutes7dAvg: Int = 0,
    val volumeKgToday: Int = 0,
    val volumeKg7dTotal: Int = 0,
    val caloriesToday: Int = 0,
    val activeDaysLast7: Int = 0,
    val activeDaysThisWeek: Int = 0,
    val weekStartsOn: WeekStartDay = WeekStartDay.MONDAY,
    val healthConnectLogsToday: Int = 0,
    val lastHealthSyncIso: String? = null,
    val daysLast7: List<DailyMetricBucket> = emptyList(),
    val weekDays: List<DailyMetricBucket> = emptyList(),
)

data class CompetitionStandingInsight(
    val headline: String,
    val gapLabel: String,
    val secondaryMetricTitle: String?,
    val secondaryMetricValue: String?,
    val projectedXp: Int,
    val inPayoutZone: Boolean,
    val payoutLabel: String,
)

data class GuildStandingSummary(
    val myRank: Int?,
    val totalMembers: Int,
    val gapLabel: String,
)

fun weekdayHeaders(weekStartsOn: WeekStartDay): List<String> =
    if (weekStartsOn == WeekStartDay.SUNDAY) {
        listOf("S", "M", "T", "W", "T", "F", "S")
    } else {
        listOf("M", "T", "W", "T", "F", "S", "S")
    }

fun buildConsistencyCalendar(
    activeDates: Set<LocalDate>,
    today: LocalDate = LocalDate.now(),
    weekStartsOn: WeekStartDay = WeekStartDay.MONDAY,
    weeks: Int = 8,
): List<PunchCardCell> {
    val startDow = if (weekStartsOn == WeekStartDay.SUNDAY) DayOfWeek.SUNDAY else DayOfWeek.MONDAY
    val currentWeekStart = today.with(TemporalAdjusters.previousOrSame(startDow))
    val gridStart = currentWeekStart.minusWeeks((weeks - 1).toLong())
    val totalDays = weeks * 7
    return List(totalDays) { idx ->
        val date = gridStart.plusDays(idx.toLong())
        val isFuture = date.isAfter(today)
        val isToday = date == today
        val isActive = date in activeDates
        PunchCardCell(
            key = date.toString(),
            state = when {
                isFuture -> PunchDotState.FUTURE
                isToday && isActive -> PunchDotState.TODAY_ACTIVE
                isToday -> PunchDotState.TODAY_PENDING
                isActive -> PunchDotState.CLEARED
                else -> PunchDotState.EMPTY
            },
        )
    }
}

private fun accumulateMetric(prev: DailyMetricBucket, metricType: String, value: Double): DailyMetricBucket {
    val activeFlag = prev.hasActivity || value > 0.0
    return when (metricType) {
        "STEPS" -> prev.copy(steps = prev.steps + value, hasActivity = activeFlag)
        "DISTANCE_KM" -> prev.copy(distanceKm = prev.distanceKm + value, hasActivity = activeFlag)
        "ACTIVE_MINUTES" -> prev.copy(activeMinutes = prev.activeMinutes + value, hasActivity = activeFlag)
        "VOLUME_KG" -> prev.copy(volumeKg = prev.volumeKg + value, hasActivity = activeFlag)
        "CALORIES_KCAL" -> prev.copy(caloriesKcal = prev.caloriesKcal + value, hasActivity = activeFlag)
        else -> prev.copy(hasActivity = activeFlag)
    }
}

/**
 * Percent above or below the daily average of the last seven days, today (last) included.
 * Nothing logged today gives no figure: a day that has just started is not 100% down.
 */
fun deltaVsWeek(days: List<Double>): Int? {
    val average = days.sum() / 7.0
    return if (average > 0.0 && days.last() > 0.0) (((days.last() - average) / average) * 100.0).roundToInt() else null
}

fun activeDaysLabel(days: Int): String = if (days == 1) "1 active day" else "$days active days"

fun computeDailyHealthSummary(
    activities: List<CachedActivityEntity>,
    now: Instant = Instant.now(),
    zone: ZoneId = ZoneId.systemDefault(),
    weekStartsOn: WeekStartDay = WeekStartDay.MONDAY,
): DailyHealthSummary {
    val today = now.atZone(zone).toLocalDate()
    val mutableBuckets = MutableList(7) { idx ->
        val day = today.minusDays((6 - idx).toLong())
        val letter = day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.US)
        DailyMetricBucket(
            date = day,
            dayLabel = letter,
            isToday = idx == 6,
            isFuture = false,
        )
    }

    val startDow = if (weekStartsOn == WeekStartDay.SUNDAY) DayOfWeek.SUNDAY else DayOfWeek.MONDAY
    val weekStart = today.with(TemporalAdjusters.previousOrSame(startDow))
    val mutableWeekDays = MutableList(7) { idx ->
        val day = weekStart.plusDays(idx.toLong())
        val letter = day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.US)
        DailyMetricBucket(
            date = day,
            dayLabel = letter,
            isToday = day == today,
            isFuture = day.isAfter(today),
        )
    }

    var healthLogsToday = 0
    var lastSyncInstant: Instant? = null
    var lastSyncIso: String? = null

    for (act in activities) {
        val instant = runCatching { Instant.parse(act.recordedAt) }.getOrNull() ?: continue
        if (act.source == "HEALTH_CONNECT" && (lastSyncInstant == null || instant.isAfter(lastSyncInstant))) {
            lastSyncInstant = instant
            lastSyncIso = act.recordedAt
        }

        val day = instant.atZone(zone).toLocalDate()
        val daysAgo = (today.toEpochDay() - day.toEpochDay()).toInt()
        if (act.source == "HEALTH_CONNECT" && daysAgo == 0) {
            healthLogsToday += 1
        }

        if (daysAgo in 0..6) {
            val idx = 6 - daysAgo
            mutableBuckets[idx] = accumulateMetric(mutableBuckets[idx], act.metricType, act.value)
        }

        val weekOffset = (day.toEpochDay() - weekStart.toEpochDay()).toInt()
        if (weekOffset in 0..6) {
            mutableWeekDays[weekOffset] = accumulateMetric(mutableWeekDays[weekOffset], act.metricType, act.value)
        }
    }

    val todayBucket = mutableBuckets.last()
    val steps7dTotal = mutableBuckets.sumOf { it.steps }
    val activeMin7dTotal = mutableBuckets.sumOf { it.activeMinutes }
    val distance7dTotal = (mutableBuckets.sumOf { it.distanceKm } * 10.0).roundToInt() / 10.0
    val volume7dTotal = mutableBuckets.sumOf { it.volumeKg }.roundToInt()

    val steps7dAvg = (steps7dTotal / 7.0).roundToInt()
    val activeMinutes7dAvg = (activeMin7dTotal / 7.0).roundToInt()
    val stepsDeltaPct = if (steps7dAvg > 0) {
        (((todayBucket.steps - steps7dAvg) / steps7dAvg) * 100.0).roundToInt()
    } else {
        null
    }
    val activeDaysLast7 = mutableBuckets.count { it.hasActivity }
    val activeDaysThisWeek = mutableWeekDays.count { it.hasActivity }

    return DailyHealthSummary(
        stepsToday = todayBucket.steps.roundToInt(),
        steps7dAvg = steps7dAvg,
        stepsDeltaPct = stepsDeltaPct,
        distanceKmToday = (todayBucket.distanceKm * 10.0).roundToInt() / 10.0,
        distanceKm7dTotal = distance7dTotal,
        activeMinutesToday = todayBucket.activeMinutes.roundToInt(),
        activeMinutes7dAvg = activeMinutes7dAvg,
        volumeKgToday = todayBucket.volumeKg.roundToInt(),
        volumeKg7dTotal = volume7dTotal,
        caloriesToday = todayBucket.caloriesKcal.roundToInt(),
        activeDaysLast7 = activeDaysLast7,
        activeDaysThisWeek = activeDaysThisWeek,
        weekStartsOn = weekStartsOn,
        healthConnectLogsToday = healthLogsToday,
        lastHealthSyncIso = lastSyncIso,
        daysLast7 = mutableBuckets,
        weekDays = mutableWeekDays,
    )
}

fun computeCompetitionStandingInsight(
    comp: CachedCompetitionEntity,
    detail: CompetitionDetailDto?,
    currentUserId: String?,
    now: Instant = Instant.now(),
    unitSystem: UnitSystem = UnitSystem.METRIC,
): CompetitionStandingInsight {
    val sorted = detail?.participants?.sortedBy { it.rank }.orEmpty()
    val me = currentUserId?.let { id -> sorted.find { it.userId == id } }
    val rank = me?.rank ?: comp.myRank
    val myValue = me?.currentValue ?: comp.myCurrentValue
    val first = sorted.firstOrNull()
    val second = sorted.getOrNull(1)

    val participantCount = max(comp.participantCount, sorted.size)
    val isTopHeavy = detail?.payoutBreakdown?.let { it.rule == "TOP_HEAVY_75_25" }
        ?: (participantCount >= 4)
    val firstPlaceXp = detail?.payoutBreakdown?.firstPlaceXp
        ?: when {
            isTopHeavy -> (comp.calculatedXpPool * 0.75).roundToInt()
            participantCount >= 2 -> comp.calculatedXpPool
            else -> 0
        }
    val secondPlaceXp = detail?.payoutBreakdown?.secondPlaceXp
        ?: if (isTopHeavy) comp.calculatedXpPool - firstPlaceXp else 0

    val unitLabel = detail?.unitLabel ?: detail?.rulesConfig?.unitLabel ?: comp.unitLabel
    fun fmt(value: Double): String = formatMetricValue(value, comp.metricType, unitLabel, unitSystem)

    // Days cleared decide a daily-quota challenge; extra reps do not, so totals say nothing about the gap.
    val byDays = comp.winCondition == "DAILY_QUOTA_STREAK" && me != null && first != null && first.completedPeriods > 0
    fun daysAhead(ahead: Int) = if (ahead == 1) "1 day" else "$ahead days"

    val gapLabel = when {
        byDays && rank == 1 && second != null -> {
            val lead = me!!.completedPeriods - second.completedPeriods
            if (lead > 0) "Lead +${daysAhead(lead)}" else "Tied with ${second.username}"
        }
        byDays && rank != null && rank > 1 ->
            "${daysAhead((first!!.completedPeriods - me!!.completedPeriods).coerceAtLeast(0))} behind ${first.username}"
        rank == 1 && second != null -> {
            val lead = myValue - second.currentValue
            if (lead > 0.0) {
                "Lead +${fmt(abs(lead))}"
            } else {
                "Tied with ${second.username}"
            }
        }
        rank == 1 -> "Leading field"
        rank != null && rank > 1 -> {
            val leaderVal = first?.currentValue ?: comp.leaderValue
            val gap = (leaderVal - myValue).coerceAtLeast(0.0)
            if (first != null && gap > 0.0) {
                "${fmt(gap)} behind ${first.username}"
            } else if (gap > 0.0) {
                "${fmt(gap)} behind #1"
            } else {
                "Tied with #${rank - 1}"
            }
        }
        else -> "Join to track"
    }

    val endInstant = runCatching { Instant.parse(comp.endTime) }.getOrNull()
    val hoursLeft = if (endInstant != null) {
        (Duration.between(now, endInstant).toMinutes() / 60.0).coerceAtLeast(0.0)
    } else {
        0.0
    }
    val timeLeftShort = formatTimeRemaining(comp.endTime, now)

    val currentPeriod = detail?.currentPeriod
    val myAnalytics = currentUserId?.let { id ->
        detail?.analytics?.participants?.find { it.userId == id }
    }

    val isEliminated = me?.isEliminated ?: false
    val rulesConfig = detail?.rulesConfig
    val dqThreshold = rulesConfig?.maxMissedDays
        ?: if (rulesConfig?.eliminateOnMiss == true || comp.winCondition == "LAST_STANDING") {
            (rulesConfig?.gracePeriods ?: 0) + 1
        } else {
            null
        }
    val myMissed = me?.missedPeriods ?: 0

    var secondaryMetricTitle: String? = null
    var secondaryMetricValue: String? = null
    if (comp.status == "ACTIVE") {
        if (isEliminated) {
            secondaryMetricTitle = "Status"
            secondaryMetricValue = if (dqThreshold != null) {
                "Disqualified ($myMissed/$dqThreshold missed)"
            } else {
                "Disqualified"
            }
        } else when (comp.winCondition) {
            "DAILY_QUOTA_STREAK", "LAST_STANDING" -> {
                val graceSuffix = if (dqThreshold != null) {
                    " · ${(dqThreshold - 1 - myMissed).coerceAtLeast(0)} left"
                } else {
                    ""
                }
                if (currentPeriod != null) {
                    val effTarget = currentPeriod.effectiveTarget
                    secondaryMetricTitle = "Today's quota"
                    secondaryMetricValue = if (currentPeriod.myValue >= effTarget && effTarget > 0.0) {
                        "Cleared · ${fmt(effTarget)}$graceSuffix"
                    } else {
                        "${fmt(currentPeriod.myValue)} / ${fmt(effTarget)}$graceSuffix"
                    }
                } else {
                    val baseTarget = rulesConfig?.progression?.baseTarget
                    if (baseTarget != null && baseTarget > 0.0) {
                        secondaryMetricTitle = "Today's quota"
                        secondaryMetricValue = "${fmt(0.0)} / ${fmt(baseTarget)}$graceSuffix"
                    }
                }
            }
            "FIRST_TO_GOAL" -> {
                val target = comp.targetValue
                if (target != null) {
                    val remaining = target - myValue
                    secondaryMetricTitle = "To finish"
                    secondaryMetricValue = if (remaining <= 0.0) "Goal reached" else "${fmt(remaining)} left"
                }
            }
            "GOAL_COMPLETION" -> {
                val target = comp.targetValue
                if (target != null) {
                    val remaining = target - myValue
                    if (remaining <= 0.0) {
                        secondaryMetricTitle = "To finish"
                        secondaryMetricValue = "Goal reached"
                    } else if (hoursLeft > 24.0) {
                        val perDay = remaining / max(1.0, hoursLeft / 24.0)
                        secondaryMetricTitle = "Daily target"
                        secondaryMetricValue = if (comp.metricType == "DISTANCE_KM" && unitLabel.isNullOrBlank()) {
                            "${formatDistanceValue(perDay, unitSystem)}/day"
                        } else {
                            "${fmt(perDay)}/day"
                        }
                    } else {
                        secondaryMetricTitle = "To finish"
                        secondaryMetricValue = "${fmt(remaining)} left"
                    }
                }
            }
            else -> {
                val todayVal = myAnalytics?.todayValue ?: 0.0
                if (todayVal > 0.0) {
                    secondaryMetricTitle = "Logged today"
                    secondaryMetricValue = fmt(todayVal)
                } else if (dqThreshold != null) {
                    val modeLabel = if (rulesConfig?.missCountMode == "CONSECUTIVE") "in a row" else "total"
                    secondaryMetricTitle = "Miss limit"
                    secondaryMetricValue = "$myMissed/$dqThreshold missed ($modeLabel)"
                }
            }
        }
    }

    val headline = when {
        isEliminated -> "Disqualified — missed day limit reached"
        comp.status != "ACTIVE" -> "Final standing"
        (comp.winCondition == "DAILY_QUOTA_STREAK" || comp.winCondition == "LAST_STANDING") && currentPeriod != null -> {
            val remainingToday = currentPeriod.effectiveTarget - currentPeriod.myValue
            if (remainingToday <= 0.0 && currentPeriod.effectiveTarget > 0.0) {
                "${currentPeriod.label} cleared — streak alive"
            } else {
                "${fmt(remainingToday.coerceAtLeast(0.0))} left for ${currentPeriod.label}"
            }
        }
        (comp.winCondition == "DAILY_QUOTA_STREAK" || comp.winCondition == "LAST_STANDING") -> {
            val baseTarget = rulesConfig?.progression?.baseTarget
            if (baseTarget != null && baseTarget > 0.0) {
                "${fmt(baseTarget)} on the board today"
            } else {
                "Stay consistent to keep your streak"
            }
        }
        comp.winCondition == "FIRST_TO_GOAL" && comp.targetValue != null -> {
            val remaining = comp.targetValue - myValue
            if (remaining <= 0.0) {
                "You crossed the finish line"
            } else {
                "${fmt(remaining)} to cross the finish line"
            }
        }
        rank == 1 && second != null -> {
            val lead = myValue - second.currentValue
            if (lead > 0.0) {
                "Leading by +${fmt(lead)}"
            } else {
                "Tied for first with ${second.username}"
            }
        }
        rank == 1 -> "Out in front — keep the rhythm"
        rank != null && rank > 1 && first != null -> {
            val gap = (first.currentValue - myValue).coerceAtLeast(0.0)
            if (gap > 0.0) {
                val suffix = if (timeLeftShort != "Ended" && timeLeftShort != "—") " with $timeLeftShort" else ""
                "${fmt(gap)} behind ${first.username}$suffix"
            } else {
                "Level with ${first.username}"
            }
        }
        comp.targetValue != null && myValue >= comp.targetValue -> "Goal complete"
        comp.targetValue != null -> "${fmt((comp.targetValue - myValue).coerceAtLeast(0.0))} left before $timeLeftShort"
        else -> "Every session counts"
    }

    var projectedXp = 0
    var inPayoutZone = false
    val payoutLabel = when {
        isEliminated -> "Disqualified · 0 XP"
        participantCount < 2 -> "2+ players required"
        rank == 1 && firstPlaceXp > 0 -> {
            projectedXp = firstPlaceXp
            inPayoutZone = true
            "+$firstPlaceXp XP (1st · ${if (isTopHeavy) "75%" else "100%"})"
        }
        rank == 2 && isTopHeavy && secondPlaceXp > 0 -> {
            projectedXp = secondPlaceXp
            inPayoutZone = true
            "+$secondPlaceXp XP (2nd · 25%)"
        }
        rank != null && rank > 0 -> {
            val target = if (isTopHeavy) second else first
            if (target != null) {
                val gapToPay = (target.currentValue - myValue).coerceAtLeast(0.0)
                "${fmt(gapToPay)} to #${target.rank}"
            } else {
                "Outside payout"
            }
        }
        else -> "No payout"
    }

    return CompetitionStandingInsight(
        headline = headline,
        gapLabel = gapLabel,
        secondaryMetricTitle = secondaryMetricTitle,
        secondaryMetricValue = secondaryMetricValue,
        projectedXp = projectedXp,
        inPayoutZone = inPayoutZone,
        payoutLabel = payoutLabel,
    )
}

fun computeGuildStandingSummary(
    entries: List<GuildLeaderboardEntryDto>,
    currentUserId: String?,
    scope: String,
): GuildStandingSummary {
    if (entries.isEmpty()) {
        return GuildStandingSummary(null, 0, "No scores recorded yet")
    }
    val sorted = entries.sortedBy { it.rank }
    val me = currentUserId?.let { id -> sorted.find { it.userId == id } }
        ?: return GuildStandingSummary(null, entries.size, "${entries.size} ranked members")

    fun formatScore(score: Int): String = if (scope == "streaks") {
        "${score}d"
    } else {
        String.format(Locale.US, "%,d XP", score)
    }

    // With no score there is no place and nothing to say about the gap.
    if (me.score <= 0) return GuildStandingSummary(null, entries.size, "")

    return if (me.rank == 1) {
        val second = sorted.firstOrNull { it.userId != me.userId }
        if (second == null) {
            GuildStandingSummary(1, entries.size, "Leading the guild")
        } else {
            val lead = me.score - second.score
            GuildStandingSummary(
                1,
                entries.size,
                if (lead > 0) "Leading by +${formatScore(lead)}" else "Tied with ${second.username}",
            )
        }
    } else {
        val first = sorted.first()
        val gap = (first.score - me.score).coerceAtLeast(0)
        GuildStandingSummary(
            me.rank,
            entries.size,
            if (gap > 0) "${formatScore(gap)} behind ${first.username}" else "Tied with ${first.username}",
        )
    }
}

private const val GUILD_CARD_ROWS = 10

/** The top of the table, plus your own row when you rank below it. */
fun guildCardRows(entries: List<GuildLeaderboardEntryDto>, currentUserId: String?): List<GuildLeaderboardEntryDto> {
    val sorted = entries.sortedBy { it.rank }
    val mine = sorted.drop(GUILD_CARD_ROWS).filter { it.userId == currentUserId }
    return sorted.take(GUILD_CARD_ROWS) + mine
}

fun formatTimeRemaining(endIso: String, now: Instant = Instant.now()): String {
    val end = runCatching { Instant.parse(endIso) }.getOrNull() ?: return "—"
    val totalMinutes = Duration.between(now, end).toMinutes()
    if (totalMinutes <= 0) return "Ended"
    val days = totalMinutes / 1440
    val hours = (totalMinutes % 1440) / 60
    val minutes = totalMinutes % 60
    return when {
        days > 0 -> "${days}d ${hours}h left"
        hours > 0 -> "${hours}h ${minutes}m left"
        else -> "${max(1L, minutes)}m left"
    }
}
