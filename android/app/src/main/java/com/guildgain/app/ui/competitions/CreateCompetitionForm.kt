package com.guildgain.app.ui.competitions

import com.guildgain.app.core.network.dto.CompetitionRulesConfigDto
import com.guildgain.app.core.network.dto.CreateCompetitionRequestDto
import com.guildgain.app.core.network.dto.MetricWeightConfigDto
import com.guildgain.app.core.network.dto.ProgressionConfigDto
import java.time.Instant
import com.guildgain.app.ui.components.challengeZone
import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class CreateCompetitionFormInput(
    val templateId: String? = null,
    val guildId: String? = null,
    val name: String,
    val description: String = "",
    val sportCategory: String,
    val metricType: String,
    val winCondition: String,
    val unitLabel: String = "",
    val exerciseFilter: String = "",
    val targetText: String = "",
    val durationHoursText: String = "168",
    val startDateText: String = "",
    val cadence: String = "NONE",
    val progType: String = "LINEAR",
    val baseTargetText: String = "1",
    val incrementText: String = "1",
    val graceText: String = "0",
    val dqEnabled: Boolean = false,
    val maxMissedDaysText: String = "3",
    val missCountMode: String = "TOTAL",
    val carryOverMode: String = "NONE",
    val saveAsTemplate: Boolean = false,
    val timezone: String = "UTC",
    val photoPolicy: String = "NONE",
    val stakeType: String = "XP_ONLY",
    val prizeText: String = "",
    val penaltyText: String = "",
    val stakeAmountText: String = "",
    val stakeCurrency: String = "EUR",
    val tiebreakerEnabled: Boolean = false,
)

sealed interface CreateCompetitionFormResult {
    data class Valid(val request: CreateCompetitionRequestDto) : CreateCompetitionFormResult
    data class Invalid(val message: String) : CreateCompetitionFormResult
}

internal fun usesCadenceRules(winCondition: String, cadence: String): Boolean =
    cadence != "NONE" || winCondition == "DAILY_QUOTA_STREAK" || winCondition == "LAST_STANDING"

internal fun buildRulesConfigForForm(
    input: CreateCompetitionFormInput,
    baseTarget: Double? = null,
): CompetitionRulesConfigDto? {
    val showCadenceRules = usesCadenceRules(input.winCondition, input.cadence)
    val isMulti = input.winCondition == "MULTI_METRIC_POINTS"
    val effectiveCadence = if (showCadenceRules && input.cadence == "NONE") "DAILY" else input.cadence
    val effectiveDqEnabled = input.winCondition == "LAST_STANDING" || input.dqEnabled
    val hasExtras = input.unitLabel.isNotBlank() || input.exerciseFilter.isNotBlank() || effectiveDqEnabled
    if (!showCadenceRules && !isMulti && !hasExtras) {
        return null
    }

    val resolvedBase = (baseTarget ?: input.baseTargetText.trim().toDoubleOrNull() ?: 1.0)
        .coerceAtLeast(0.1)
    val inc = input.incrementText.trim().toDoubleOrNull() ?: 0.0
    val safeTimezone = input.timezone.trim().ifBlank { "UTC" }
    val resolvedMaxMissed = if (effectiveDqEnabled) {
        input.maxMissedDaysText.trim().toIntOrNull()?.coerceIn(1, 365) ?: 3
    } else {
        null
    }
    val resolvedGrace = resolvedMaxMissed?.let { (it - 1).coerceIn(0, 30) }
        ?: (input.graceText.trim().toIntOrNull()?.coerceIn(0, 30) ?: 0)
    val resolvedMissMode = if (input.missCountMode == "CONSECUTIVE") "CONSECUTIVE" else "TOTAL"

    return CompetitionRulesConfigDto(
        version = 1,
        unitLabel = input.unitLabel.trim().ifBlank { null },
        exerciseFilter = input.exerciseFilter.trim().ifBlank { null },
        timezone = safeTimezone,
        cadence = effectiveCadence,
        progression = if (effectiveCadence != "NONE") {
            ProgressionConfigDto(
                type = input.progType,
                baseTarget = resolvedBase,
                increment = if (input.progType == "LINEAR" || input.progType == "STEP_UP") inc else null,
                everyNPeriods = if (input.progType == "STEP_UP") 7 else null,
                multiplier = if (input.progType == "MULTIPLICATIVE") 1.05 else null,
            )
        } else {
            null
        },
        carryOverMode = input.carryOverMode,
        gracePeriods = resolvedGrace,
        eliminateOnMiss = effectiveDqEnabled,
        maxMissedDays = resolvedMaxMissed,
        missCountMode = resolvedMissMode,
        metricWeights = if (isMulti) {
            listOf(
                MetricWeightConfigDto("DISTANCE_KM", pointsPerUnit = 10.0),
                MetricWeightConfigDto("STEPS", pointsPerUnit = 0.002),
                MetricWeightConfigDto("VOLUME_KG", pointsPerUnit = 0.01),
                MetricWeightConfigDto("REPS", pointsPerUnit = 0.5),
                MetricWeightConfigDto("ACTIVE_MINUTES", pointsPerUnit = 1.0),
            )
        } else {
            null
        },
    )
}

fun buildCreateCompetitionRequest(input: CreateCompetitionFormInput): CreateCompetitionFormResult {
    val cleanName = input.name.trim()
    if (cleanName.length < 2) {
        return CreateCompetitionFormResult.Invalid("Enter a challenge name (at least 2 characters).")
    }

    val durationHours = input.durationHoursText.trim().toIntOrNull()
    if (durationHours == null || durationHours !in 1..(24 * 366)) {
        return CreateCompetitionFormResult.Invalid("Enter a duration in hours (1–8784).")
    }

    val trimmedStart = input.startDateText.trim()
    val startInstant: Instant? = if (trimmedStart.isEmpty()) {
        null
    } else {
        if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(trimmedStart)) {
            return CreateCompetitionFormResult.Invalid("Start date must be YYYY-MM-DD (or leave blank to start now).")
        }
        runCatching { LocalDate.parse(trimmedStart).atStartOfDay(challengeZone(input.timezone)).toInstant() }
            .getOrElse {
                return CreateCompetitionFormResult.Invalid("Start date must be YYYY-MM-DD (or leave blank to start now).")
            }
    }

    val startTimeIso = startInstant?.toString()
    val endTimeIso = startInstant?.plus(durationHours.toLong(), ChronoUnit.HOURS)?.toString()

    val showCadenceRules = usesCadenceRules(input.winCondition, input.cadence)
    val parsedTarget = input.targetText.trim().toDoubleOrNull()?.takeIf { it > 0.0 }
    val resolvedTargetValue: Double?
    val resolvedBaseTarget: Double?

    if (showCadenceRules) {
        val base = input.baseTargetText.trim().toDoubleOrNull()?.takeIf { it > 0.0 }
            ?: return CreateCompetitionFormResult.Invalid("Enter a starting target greater than 0.")
        resolvedBaseTarget = base
        resolvedTargetValue = null
    } else {
        resolvedBaseTarget = null
        if (input.winCondition == "FIRST_TO_GOAL" || input.winCondition == "GOAL_COMPLETION") {
            if (parsedTarget == null) {
                return CreateCompetitionFormResult.Invalid("Enter a target value greater than 0.")
            }
        }
        resolvedTargetValue = parsedTarget
    }

    if (input.dqEnabled || input.winCondition == "LAST_STANDING") {
        val maxMissed = input.maxMissedDaysText.trim().toIntOrNull()
        if (maxMissed == null || maxMissed !in 1..365) {
            return CreateCompetitionFormResult.Invalid("Enter a missed-day disqualification limit between 1 and 365.")
        }
    }

    val stakeAmount = input.stakeAmountText.trim().toDoubleOrNull()?.takeIf { it > 0.0 }
    if (input.stakeType == "MONEY" && stakeAmount == null) {
        return CreateCompetitionFormResult.Invalid("Enter the amount each player agrees to pay (greater than 0).")
    }
    if (input.stakeType == "CUSTOM" && input.prizeText.isBlank() && input.penaltyText.isBlank()) {
        return CreateCompetitionFormResult.Invalid("Add a prize and/or a penalty for your custom stakes.")
    }

    val rulesConfig = buildRulesConfigForForm(input, baseTarget = resolvedBaseTarget)

    return CreateCompetitionFormResult.Valid(
        CreateCompetitionRequestDto(
            templateId = input.templateId,
            guildId = input.guildId,
            name = cleanName,
            description = input.description.trim().ifBlank { null },
            sportCategory = input.sportCategory,
            metricType = input.metricType,
            winCondition = input.winCondition,
            targetValue = resolvedTargetValue,
            unitLabel = input.unitLabel.trim().ifBlank { null },
            rulesConfig = rulesConfig,
            startTime = startTimeIso,
            endTime = endTimeIso,
            durationHours = durationHours,
            saveAsTemplate = input.saveAsTemplate,
            photoPolicy = input.photoPolicy,
            stakeType = input.stakeType,
            prizeText = if (input.stakeType == "CUSTOM") input.prizeText.trim().ifBlank { null } else null,
            penaltyText = if (input.stakeType == "CUSTOM") input.penaltyText.trim().ifBlank { null } else null,
            stakeAmount = if (input.stakeType == "MONEY") stakeAmount else null,
            stakeCurrency = if (input.stakeType == "MONEY") input.stakeCurrency.trim().ifBlank { "EUR" } else null,
            tiebreakerEnabled = input.tiebreakerEnabled,
        ),
    )
}
