package com.guildgain.app.core.network.dto

import kotlinx.serialization.Serializable

@Serializable
data class ProgressionConfigDto(
    val type: String = "FIXED",
    val baseTarget: Double = 1.0,
    val increment: Double? = null,
    val everyNPeriods: Int? = null,
    val multiplier: Double? = null,
    val maxTarget: Double? = null,
    val schedule: List<Double>? = null,
)

@Serializable
data class MetricWeightConfigDto(
    val metricType: String,
    val exerciseFilter: String? = null,
    val pointsPerUnit: Double,
    val label: String? = null,
)

@Serializable
data class CompetitionRulesConfigDto(
    val version: Int = 1,
    val unitLabel: String? = null,
    val exerciseFilter: String? = null,
    val timezone: String = "UTC",
    val cadence: String = "NONE",
    val customPeriodDays: Int? = null,
    val activeDaysOfWeek: List<Int>? = null,
    val progression: ProgressionConfigDto? = null,
    val carryOverMode: String = "NONE",
    val dailyCap: Double? = null,
    val gracePeriods: Int = 0,
    val eliminateOnMiss: Boolean = false,
    val weekendMultiplier: Double? = null,
    val metricWeights: List<MetricWeightConfigDto>? = null,
)

@Serializable
data class ScheduleCheckpointDto(
    val periodNumber: Int,
    val label: String,
    val target: Double,
)

@Serializable
data class SchedulePreviewDto(
    val totalPeriods: Int = 0,
    val cumulativeTarget: Double = 0.0,
    val checkpoints: List<ScheduleCheckpointDto> = emptyList(),
    val summaryText: String = "",
)

@Serializable
data class CurrentPeriodDto(
    val periodNumber: Int,
    val totalPeriods: Int,
    val label: String,
    val target: Double,
    val effectiveTarget: Double,
    val myValue: Double = 0.0,
    val cumulativeTarget: Double = 0.0,
)

@Serializable
data class CompetitionTemplateDto(
    val id: String,
    val creatorId: String? = null,
    val guildId: String? = null,
    val isSystemPreset: Boolean = false,
    val name: String,
    val description: String? = null,
    val sportCategory: String,
    val metricType: String,
    val winCondition: String,
    val defaultTargetValue: Double? = null,
    val defaultDurationHours: Int,
    val unitLabel: String? = null,
    val rulesConfig: CompetitionRulesConfigDto? = null,
    val createdAt: String? = null,
)

@Serializable
data class TemplatesResponseDto(
    val templates: List<CompetitionTemplateDto> = emptyList(),
)

@Serializable
data class CompetitionSummaryDto(
    val id: String,
    val templateId: String? = null,
    val guildId: String? = null,
    val guildName: String? = null,
    val creatorId: String,
    val name: String,
    val description: String? = null,
    val sportCategory: String,
    val metricType: String,
    val winCondition: String,
    val targetValue: Double? = null,
    val unitLabel: String? = null,
    val rulesConfig: CompetitionRulesConfigDto? = null,
    val currentPeriod: CurrentPeriodDto? = null,
    val startTime: String,
    val endTime: String,
    val status: String,
    val calculatedXpPool: Int = 0,
    val winnerUserId: String? = null,
    val participantCount: Int = 0,
    val joined: Boolean = false,
    val myCurrentValue: Double = 0.0,
    val myCompletedPeriods: Int = 0,
    val myMissedPeriods: Int = 0,
    val myIsEliminated: Boolean = false,
    val myRank: Int? = null,
    val myXpAwarded: Int = 0,
    val leaderValue: Double = 0.0,
)

@Serializable
data class CompetitionsResponseDto(
    val competitions: List<CompetitionSummaryDto> = emptyList(),
)

@Serializable
data class CreateCompetitionRequestDto(
    val templateId: String? = null,
    val guildId: String? = null,
    val name: String,
    val description: String? = null,
    val sportCategory: String,
    val metricType: String,
    val winCondition: String,
    val targetValue: Double? = null,
    val unitLabel: String? = null,
    val rulesConfig: CompetitionRulesConfigDto? = null,
    val startTime: String? = null,
    val endTime: String? = null,
    val durationHours: Int = 168,
    val invitedUserIds: List<String> = emptyList(),
    val saveAsTemplate: Boolean = false,
)

@Serializable
data class PayoutBreakdownDto(
    val rule: String,
    val firstPlaceXp: Int,
    val secondPlaceXp: Int,
    val thirdPlaceXp: Int,
)

@Serializable
data class CompetitionParticipantDto(
    val userId: String,
    val username: String,
    val displayName: String,
    val avatarUrl: String? = null,
    val level: Int = 1,
    val currentValue: Double = 0.0,
    val rank: Int,
    val xpAwarded: Int = 0,
    val goalCompletedAt: String? = null,
    val completedPeriods: Int = 0,
    val missedPeriods: Int = 0,
    val isEliminated: Boolean = false,
)

@Serializable
data class CompetitionDetailDto(
    val id: String,
    val templateId: String? = null,
    val guildId: String? = null,
    val guildName: String? = null,
    val creatorId: String,
    val name: String,
    val description: String? = null,
    val sportCategory: String,
    val metricType: String,
    val winCondition: String,
    val targetValue: Double? = null,
    val unitLabel: String? = null,
    val rulesConfig: CompetitionRulesConfigDto? = null,
    val currentPeriod: CurrentPeriodDto? = null,
    val schedulePreview: SchedulePreviewDto? = null,
    val startTime: String,
    val endTime: String,
    val status: String,
    val calculatedXpPool: Int = 0,
    val winnerUserId: String? = null,
    val joined: Boolean = false,
    val payoutBreakdown: PayoutBreakdownDto,
    val participants: List<CompetitionParticipantDto> = emptyList(),
)

@Serializable
data class PreviewXpRequestDto(
    val sportCategory: String,
    val metricType: String,
    val winCondition: String,
    val targetValue: Double? = null,
    val durationHours: Double,
    val activeParticipants: Int,
    val startTime: String? = null,
    val endTime: String? = null,
    val unitLabel: String? = null,
    val rulesConfig: CompetitionRulesConfigDto? = null,
)

@Serializable
data class PreviewXpResponseDto(
    val poolXp: Int,
    val effortScore: Double,
    val durationFactor: Double,
    val participationMultiplier: Double,
    val ineligibleReason: String? = null,
    val payoutPreview: PayoutBreakdownDto,
    val schedulePreview: SchedulePreviewDto? = null,
)

@Serializable
data class JoinCompetitionResponseDto(
    val joined: Boolean,
    val participantCount: Int,
    val calculatedXpPool: Int,
)
