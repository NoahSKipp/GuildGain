package com.guildgain.app.ui.competitions

import com.guildgain.app.core.network.dto.CompetitionSummaryDto
import com.guildgain.app.core.network.dto.TiebreakerRuleDto

enum class TiebreakerKind(val label: String, val hint: String) {
    MOST("Most", "The highest total when time runs out wins."),
    FIRST_TO("First to", "The first to reach the number wins. If nobody does, the closest wins."),
    LONGEST("Best effort", "Only your single best entry counts, like your longest plank."),
    SUDDEN_DEATH("Sudden death", "The daily quota keeps rising. Miss a day and you are out."),
    CUSTOM("Your own", "Anything you like. The app can't score it, so you vote on who won."),
}

val TIEBREAKER_METRICS = listOf(
    "REPS" to "Reps",
    "DURATION_SECONDS" to "Seconds",
    "STEPS" to "Steps",
    "DISTANCE_KM" to "Distance",
)

/** Steps and distance sync as daily totals, so they can't show who was first or had the best single go. */
fun tiebreakerMetrics(kind: TiebreakerKind): List<Pair<String, String>> = when (kind) {
    TiebreakerKind.MOST, TiebreakerKind.SUDDEN_DEATH -> TIEBREAKER_METRICS
    TiebreakerKind.FIRST_TO, TiebreakerKind.LONGEST -> TIEBREAKER_METRICS.take(2)
    TiebreakerKind.CUSTOM -> emptyList()
}

fun maxTiebreakerDays(kind: TiebreakerKind): Int =
    if (kind == TiebreakerKind.FIRST_TO || kind == TiebreakerKind.CUSTOM) 14 else 7

data class TiebreakerFormInput(
    val kind: TiebreakerKind = TiebreakerKind.MOST,
    val metricType: String = "REPS",
    val exercise: String = "",
    val daysText: String = "1",
    val weekend: Boolean = false,
    val targetText: String = "",
    val stepText: String = "1",
    val text: String = "",
)

/** The suggestion to send, or null while something is missing or out of range. */
fun buildTiebreakerRule(input: TiebreakerFormInput): TiebreakerRuleDto? {
    val kind = input.kind
    fun number(text: String) = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 && it <= 1_000_000.0 }
    val days = input.daysText.trim().toIntOrNull()?.takeIf { it in 1..maxTiebreakerDays(kind) }

    if (kind == TiebreakerKind.CUSTOM) {
        val text = input.text.trim()
        return if (text.length in 3..200 && days != null) TiebreakerRuleDto(type = kind.name, text = text, days = days) else null
    }
    if (tiebreakerMetrics(kind).none { it.first == input.metricType }) return null
    val base = TiebreakerRuleDto(
        type = kind.name,
        metricType = input.metricType,
        exercise = input.exercise.trim().ifBlank { null }?.takeIf { input.metricType != "STEPS" },
    )
    return when (kind) {
        TiebreakerKind.MOST ->
            if (input.weekend) base.copy(days = 2, weekend = true) else days?.let { base.copy(days = it) }
        TiebreakerKind.LONGEST -> days?.let { base.copy(days = it) }
        TiebreakerKind.FIRST_TO -> number(input.targetText)?.let { target -> days?.let { base.copy(target = target, days = it) } }
        else -> number(input.targetText)?.let { target -> number(input.stepText)?.let { base.copy(target = target, step = it) } }
    }
}

/** Over, but 1st place is still being played for: it belongs with the running ones. */
fun isInTiebreaker(c: CompetitionSummaryDto): Boolean = c.tiebreakerPhase != null && c.tiebreakerPhase != "DONE"
