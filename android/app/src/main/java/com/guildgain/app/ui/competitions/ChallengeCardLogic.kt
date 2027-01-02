package com.guildgain.app.ui.competitions

import com.guildgain.app.core.network.dto.CurrentPeriodDto
import com.guildgain.app.core.network.dto.PayoutBreakdownDto
import com.guildgain.app.core.network.dto.ProgressionConfigDto
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Wins decided by quotas alone, where logging past a met quota changes nothing. */
private val QUOTA_ONLY = setOf("DAILY_QUOTA_STREAK", "LAST_STANDING", "GOAL_COMPLETION")

fun quotaMet(period: CurrentPeriodDto?): Boolean =
    period != null && period.effectiveTarget > 0 && period.myValue >= period.effectiveTarget

fun showsLogButton(joined: Boolean, status: String, winCondition: String, period: CurrentPeriodDto?): Boolean =
    joined && status == "ACTIVE" && !(winCondition in QUOTA_ONLY && quotaMet(period))

fun prizeLabel(payout: PayoutBreakdownDto, status: String): String? {
    if (payout.firstPlaceXp <= 0) return null
    if (payout.rule == "TOP_HEAVY_75_25") return "1st ${payout.firstPlaceXp} · 2nd ${payout.secondPlaceXp} XP"
    val over = status == "COMPLETED" || status == "CANCELLED"
    return if (over) "${payout.firstPlaceXp} XP" else "Win ${payout.firstPlaceXp} XP"
}

/** The quotas of the first [periods] periods added up, worked out as the server does. */
fun expectedByNow(progression: ProgressionConfigDto?, periods: Int): Double? {
    if (progression == null || periods <= 0) return null
    return (0 until periods).sumOf { index ->
        val step = progression.increment ?: 0.0
        val raw = when (progression.type) {
            "LINEAR" -> progression.baseTarget + step * index
            "STEP_UP" -> progression.baseTarget + step * floor(index / max(1, progression.everyNPeriods ?: 7).toDouble())
            "MULTIPLICATIVE" -> progression.baseTarget * (progression.multiplier ?: 1.05).pow(index)
            "EXPLICIT_SCHEDULE" -> progression.schedule?.let { it.getOrNull(min(index, it.lastIndex)) } ?: progression.baseTarget
            else -> progression.baseTarget
        }
        val quota = max(0.0, raw)
        progression.maxTarget?.let { min(quota, it) } ?: quota
    }
}

/** Members whose icons share a spot on the bar; [position] is where the group starts. */
data class MarkerGroup(val position: Float, val ids: List<String>)

fun groupMarkers(positions: List<Pair<String, Float>>, closerThan: Float, viewerId: String?): List<MarkerGroup> {
    val groups = mutableListOf<MarkerGroup>()
    positions.sortedBy { it.second }.forEach { (id, position) ->
        val last = groups.lastOrNull()
        if (last != null && position - last.position < closerThan) {
            val ids = if (id == viewerId) listOf(id) + last.ids else last.ids + id
            groups[groups.lastIndex] = last.copy(ids = ids)
        } else {
            groups += MarkerGroup(position, listOf(id))
        }
    }
    return groups
}

/** "66,795 pushups" as the number and what it counts. */
fun splitAmount(formatted: String): Pair<String, String> =
    formatted.substringBefore(' ') to formatted.substringAfter(' ', "")
