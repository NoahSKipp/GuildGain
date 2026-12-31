package com.guildgain.app.ui.feed

import com.guildgain.app.core.network.dto.FeedGoalDto
import com.guildgain.app.core.network.dto.TotalDto
import com.guildgain.app.core.prefs.UnitSystem
import java.util.Locale

/** More bars than this are too thin to tell apart. */
private const val MAX_BARS = 30

/** How much of the goal the day covers. Null when the challenge set none. */
fun goalFraction(totals: List<TotalDto>, goal: FeedGoalDto?): Float? {
    if (goal == null || goal.value <= 0) return null
    val total = totals.firstOrNull()?.value ?: return null
    return (total / goal.value).toFloat()
}

/** The line under the day's total: how it sits against what the challenge asked for. */
fun dayCaption(
    totals: List<TotalDto>,
    goal: FeedGoalDto?,
    unitLabel: String?,
    sessionCount: Int,
    unitSystem: UnitSystem = UnitSystem.METRIC,
): String {
    val sessions = formatSessionCount(sessionCount)
    val fraction = goalFraction(totals, goal) ?: return "Day complete · $sessions"
    val target = formatTotals(
        listOf(TotalDto(totals.first().metricType, goal!!.value)),
        unitLabel,
        unitSystem,
    )
    // Rounded down, so nothing short of the goal ever reads as 100%.
    val percent = (fraction * 100).toInt()
    val share = if (percent == 0 && fraction > 0) "<1%" else "$percent%"
    val progress = when (goal.period) {
        "DAY" -> if (fraction >= 0.9999f) "Goal of $target met" else "$share of $target today"
        "WEEK" -> "$share of this week's $target"
        "PERIOD" -> "$share of this period's $target"
        else -> "$share of the $target target"
    }
    return "$progress · $sessions"
}

/** A very long day, such as synced health records, is merged into a readable number of bars. */
fun toBars(amounts: List<TotalDto>): List<TotalDto> {
    if (amounts.size <= MAX_BARS) return amounts
    val perBar = (amounts.size + MAX_BARS - 1) / MAX_BARS
    return amounts.chunked(perBar) { group ->
        TotalDto(group.first().metricType, group.sumOf { it.value })
    }
}

/** Just the number: the unit is already next to the total. */
fun barLabel(amount: TotalDto, unitSystem: UnitSystem = UnitSystem.METRIC): String {
    if (amount.metricType == "DURATION_SECONDS") {
        val seconds = amount.value.toLong()
        if (seconds >= 3600) return String.format(Locale.US, "%d:%02d h", seconds / 3600, seconds % 3600 / 60)
        return String.format(Locale.US, "%d:%02d", seconds / 60, seconds % 60)
    }
    return formatTotals(listOf(amount), null, unitSystem).substringBefore(' ')
}

/** 45s, 1m 30s, 1h 5m. */
internal fun formatSeconds(value: Double): String {
    val seconds = value.toLong()
    val parts = if (seconds >= 3600) {
        listOf(seconds / 3600 to "h", seconds % 3600 / 60 to "m")
    } else {
        listOf(seconds / 60 to "m", seconds % 60 to "s")
    }
    return parts.filter { it.first > 0 }.joinToString(" ") { "${it.first}${it.second}" }.ifEmpty { "0s" }
}
