package com.guildgain.app.ui.recap

import com.guildgain.app.core.network.dto.DayWindowDto
import com.guildgain.app.core.network.dto.ManualActivityRequestDto
import com.guildgain.app.core.network.dto.RecapChallengeDto
import com.guildgain.app.core.network.dto.RecapDto
import com.guildgain.app.core.prefs.UnitSystem
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import kotlin.math.ceil

private const val KM_TO_MI = 0.621371
private const val KG_TO_LB = 2.20462

/** A daily challenge of mine that yesterday ended short of. [done] is what was logged. */
data class DueItem(val challenge: RecapChallengeDto, val done: Double, val needsPhoto: Boolean = false) {
    val goal: Double get() = dailyGoal(challenge) ?: 0.0
}

/** What has been typed for one challenge; which fields are used depends on its metric. */
data class CheckEntry(
    val amount: String = "",
    val sets: String = "",
    val reps: String = "",
    val weight: String = "",
    val exercise: String = "",
    val time: LocalTime = LocalTime.of(21, 0),
)

/** Unfinished and untouched daily challenges. Points come from several metrics, so cannot be typed in. */
fun dueItems(recaps: List<RecapDto>, myUserId: String): List<DueItem> =
    recaps.flatMap { it.challenges }.distinctBy { it.id }.mapNotNull { challenge ->
        if (dailyGoal(challenge) == null || challenge.metricType == "CUSTOM_POINTS") return@mapNotNull null
        challenge.members.firstOrNull { it.user.id == myUserId && it.status != "DONE" }
            ?.let { DueItem(challenge, it.total) }
    }

/** How many of what is typed make one of the stored unit. A challenge's own unit is never converted. */
fun displayFactor(challenge: RecapChallengeDto, unitSystem: UnitSystem): Double = when {
    unitSystem != UnitSystem.IMPERIAL || !challenge.unitLabel.isNullOrBlank() -> 1.0
    challenge.metricType == "DISTANCE_KM" -> KM_TO_MI
    else -> 1.0
}

private fun weightFactor(unitSystem: UnitSystem) = if (unitSystem == UnitSystem.IMPERIAL) KG_TO_LB else 1.0

/** Starts with what is left to reach the goal. Lifting cannot be guessed. */
fun defaultEntry(item: DueItem, unitSystem: UnitSystem): CheckEntry {
    val left = ((item.goal - item.done) * displayFactor(item.challenge, unitSystem)).coerceAtLeast(0.0)
    return when (item.challenge.metricType) {
        "REPS" -> {
            val reps = ceil(left).toInt().coerceAtLeast(1)
            val sets = (reps + 499) / 500
            CheckEntry(sets = "$sets", reps = "${(reps + sets - 1) / sets}")
        }
        "VOLUME_KG" -> CheckEntry()
        else -> {
            val rounded = ceil(left * 100 - 1e-6) / 100
            val text = String.format(Locale.US, "%.2f", rounded).trimEnd('0').trimEnd('.')
            CheckEntry(amount = text)
        }
    }
}

private fun String.number(): Double? = trim().replace(',', '.').toDoubleOrNull()

private fun String.count(max: Int): Int? = trim().toIntOrNull()?.takeIf { it in 1..max }

/** The log to send for yesterday, or null while the numbers are missing or out of range. */
fun logRequest(
    item: DueItem,
    entry: CheckEntry,
    window: DayWindowDto,
    unitSystem: UnitSystem,
    zone: ZoneId = ZoneId.systemDefault(),
): ManualActivityRequestDto? {
    val base = ManualActivityRequestDto(
        competitionId = item.challenge.id,
        metricType = item.challenge.metricType,
        recordedAt = LocalDate.parse(window.localDate).atTime(entry.time).atZone(zone).toInstant().toString(),
    )
    return when (item.challenge.metricType) {
        "REPS" -> {
            val sets = entry.sets.count(100) ?: return null
            val reps = entry.reps.count(500) ?: return null
            base.copy(sets = sets, reps = reps, value = (sets * reps).toDouble())
        }
        "VOLUME_KG" -> {
            val sets = entry.sets.count(100) ?: return null
            val reps = entry.reps.count(500) ?: return null
            val weight = entry.weight.number()?.takeIf { it > 0 } ?: return null
            base.copy(
                exerciseName = entry.exercise.trim().ifEmpty { null },
                sets = sets,
                reps = reps,
                weightKg = weight / weightFactor(unitSystem),
            )
        }
        else -> {
            val amount = entry.amount.number()?.takeIf { it > 0 } ?: return null
            base.copy(value = amount / displayFactor(item.challenge, unitSystem))
        }
    }
}
