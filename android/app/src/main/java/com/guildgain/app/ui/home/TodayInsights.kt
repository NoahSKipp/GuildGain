package com.guildgain.app.ui.home

import com.guildgain.app.core.database.CachedActivityEntity
import com.guildgain.app.core.database.CachedCompetitionEntity
import com.guildgain.app.core.network.dto.CompetitionDetailDto
import com.guildgain.app.core.network.dto.GuildLeaderboardEntryDto
import com.guildgain.app.ui.components.formatMetricValue
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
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
    val healthConnectLogsToday: Int = 0,
    val lastHealthSyncIso: String? = null,
    val daysLast7: List<DailyMetricBucket> = emptyList(),
)

data class CompetitionStandingInsight(
    val gapLabel: String,
    val paceLabel: String?,
    val projectedXp: Int,
    val inPayoutZone: Boolean,
    val payoutLabel: String,
)

data class GuildStandingSummary(
    val myRank: Int?,
    val totalMembers: Int,
    val gapLabel: String,
)

fun computeDailyHealthSummary(
    activities: List<CachedActivityEntity>,
    now: Instant = Instant.now(),
    zone: ZoneId = ZoneId.systemDefault(),
): DailyHealthSummary {
    val today = now.atZone(zone).toLocalDate()
    val mutableBuckets = MutableList(7) { idx ->
        val day = today.minusDays((6 - idx).toLong())
        val letter = day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.US)
        DailyMetricBucket(
            date = day,
            dayLabel = letter,
            isToday = idx == 6,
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
        if (daysAgo !in 0..6) continue

        val idx = 6 - daysAgo
        if (act.source == "HEALTH_CONNECT" && daysAgo == 0) {
            healthLogsToday += 1
        }

        val prev = mutableBuckets[idx]
        val activeFlag = prev.hasActivity || act.value > 0.0
        mutableBuckets[idx] = when (act.metricType) {
            "STEPS" -> prev.copy(steps = prev.steps + act.value, hasActivity = activeFlag)
            "DISTANCE_KM" -> prev.copy(distanceKm = prev.distanceKm + act.value, hasActivity = activeFlag)
            "ACTIVE_MINUTES" -> prev.copy(activeMinutes = prev.activeMinutes + act.value, hasActivity = activeFlag)
            "VOLUME_KG" -> prev.copy(volumeKg = prev.volumeKg + act.value, hasActivity = activeFlag)
            "CALORIES_KCAL" -> prev.copy(caloriesKcal = prev.caloriesKcal + act.value, hasActivity = activeFlag)
            else -> prev.copy(hasActivity = activeFlag)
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
        healthConnectLogsToday = healthLogsToday,
        lastHealthSyncIso = lastSyncIso,
        daysLast7 = mutableBuckets,
    )
}

fun computeCompetitionStandingInsight(
    comp: CachedCompetitionEntity,
    detail: CompetitionDetailDto?,
    currentUserId: String?,
    now: Instant = Instant.now(),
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

    val gapLabel = when {
        rank == 1 && second != null -> {
            val lead = myValue - second.currentValue
            if (lead > 0.0) {
                "Lead +${formatMetricValue(abs(lead), comp.metricType)}"
            } else {
                "Tied with ${second.displayName.substringBefore(' ')}"
            }
        }
        rank == 1 -> "Leading field"
        rank != null && rank > 1 -> {
            val leaderVal = first?.currentValue ?: comp.leaderValue
            val gap = (leaderVal - myValue).coerceAtLeast(0.0)
            if (first != null && gap > 0.0) {
                "${formatMetricValue(gap, comp.metricType)} behind ${first.displayName.substringBefore(' ')}"
            } else if (gap > 0.0) {
                "${formatMetricValue(gap, comp.metricType)} behind #1"
            } else {
                "Tied with #${rank - 1}"
            }
        }
        else -> "Join to track"
    }

    val paceLabel = if (comp.targetValue != null && comp.status == "ACTIVE") {
        val remaining = comp.targetValue - myValue
        if (remaining <= 0.0) {
            "Goal reached"
        } else {
            val endInstant = runCatching { Instant.parse(comp.endTime) }.getOrNull()
            val hoursLeft = if (endInstant != null) {
                Duration.between(now, endInstant).toMinutes() / 60.0
            } else {
                0.0
            }
            if (hoursLeft <= 0.0) {
                "${formatMetricValue(remaining, comp.metricType)} left"
            } else {
                val effectiveDays = max(0.5, hoursLeft / 24.0)
                val perDay = remaining / effectiveDays
                if (comp.metricType == "DISTANCE_KM") {
                    String.format(Locale.US, "%.1f km/day", perDay)
                } else {
                    "${formatMetricValue(perDay, comp.metricType)}/day"
                }
            }
        }
    } else {
        null
    }

    var projectedXp = 0
    var inPayoutZone = false
    val payoutLabel = when {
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
                "${formatMetricValue(gapToPay, comp.metricType)} to #${target.rank}"
            } else {
                "Outside payout"
            }
        }
        else -> "No payout"
    }

    return CompetitionStandingInsight(
        gapLabel = gapLabel,
        paceLabel = paceLabel,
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

    return if (me.rank == 1) {
        val second = sorted.getOrNull(1)
        if (second == null) {
            GuildStandingSummary(1, entries.size, "Leading the guild")
        } else {
            val lead = me.score - second.score
            GuildStandingSummary(
                1,
                entries.size,
                if (lead > 0) "Leading by +${formatScore(lead)}" else "Tied with ${second.displayName}",
            )
        }
    } else {
        val first = sorted.first()
        val gap = (first.score - me.score).coerceAtLeast(0)
        GuildStandingSummary(
            me.rank,
            entries.size,
            if (gap > 0) "${formatScore(gap)} behind ${first.displayName}" else "Tied with ${first.displayName}",
        )
    }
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
