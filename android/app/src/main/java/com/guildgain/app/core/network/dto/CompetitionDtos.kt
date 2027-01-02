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
    val maxMissedDays: Int? = null,
    val missCountMode: String = "TOTAL",
    val weekendMultiplier: Double? = null,
    val metricWeights: List<MetricWeightConfigDto>? = null,
)

@Serializable
data class TimezoneRequestDto(val timezone: String)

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
    val photoPolicy: String = "NONE",
    val stakeType: String = "XP_ONLY",
    val prizeText: String? = null,
    val penaltyText: String? = null,
    val stakeAmount: Double? = null,
    val stakeCurrency: String? = null,
    val tiebreakerPhase: String? = null,
    val personalDays: Boolean = false,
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
    val photoPolicy: String = "NONE",
    val stakeType: String = "XP_ONLY",
    val prizeText: String? = null,
    val penaltyText: String? = null,
    val stakeAmount: Double? = null,
    val stakeCurrency: String? = null,
    val tiebreakerEnabled: Boolean = false,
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
    val stakeAccepted: Boolean = false,
    val localDate: String? = null,
    val utcOffsetMinutes: Int? = null,
    val dayEndsAt: String? = null,
)

@Serializable
data class CompetitionTimeProgressDto(
    val elapsedPct: Double = 0.0,
    val elapsedDays: Int = 0,
    val totalDays: Int = 1,
    val daysRemaining: Int = 0,
    val dayLabel: String = "DAY 1 OF 1",
)

@Serializable
data class ParticipantAnalyticsDto(
    val userId: String,
    val todayValue: Double = 0.0,
    val dailyAvg: Double = 0.0,
    val peakDay: Double = 0.0,
    val activeDays: Int = 0,
    val goalPct: Double = 0.0,
    val shareOfLeaderPct: Double = 0.0,
    val gapToLeader: Double = 0.0,
    val paceProjectedTotal: Double = 0.0,
    val onTrackForGoal: Boolean? = null,
)

@Serializable
data class DailySeriesPointDto(
    val dateKey: String,
    val label: String,
    val dayNumber: Int = 1,
    val dailyTarget: Double? = null,
    val values: Map<String, Double> = emptyMap(),
    val cumulative: Map<String, Double> = emptyMap(),
)

@Serializable
data class SeriesRecordDto(
    val leftWins: Int = 0,
    val rightWins: Int = 0,
    val ties: Int = 0,
)

@Serializable
data class WinOutlookDto(
    val leftPct: Int = 50,
    val rightPct: Int = 50,
    val label: String = "Projected win chance",
)

@Serializable
data class BreakdownRowDto(
    val key: String,
    val label: String,
    val category: String,
    val leftValue: Double = 0.0,
    val rightValue: Double = 0.0,
    val maxValue: Double = 1.0,
    val capValue: Double? = null,
    val metricType: String,
    val unitLabel: String? = null,
)

@Serializable
data class HeadToHeadAnalyticsDto(
    val leftUserId: String,
    val rightUserId: String,
    val leftTodayValue: Double = 0.0,
    val rightTodayValue: Double = 0.0,
    val leftGoalPct: Double = 0.0,
    val rightGoalPct: Double = 0.0,
    val seriesRecord: SeriesRecordDto = SeriesRecordDto(),
    val winOutlook: WinOutlookDto = WinOutlookDto(),
    val leadSummary: String = "",
    val breakdownRows: List<BreakdownRowDto> = emptyList(),
)

@Serializable
data class CompetitionFeedItemDto(
    val id: String,
    val userId: String,
    val displayName: String,
    val username: String,
    val avatarUrl: String? = null,
    val metricType: String,
    val value: Double = 0.0,
    val exerciseName: String? = null,
    val source: String = "MANUAL",
    val recordedAt: String,
)

@Serializable
data class CompetitionAnalyticsDto(
    val mode: String = "SOLO",
    val viewerUserId: String = "",
    val timeProgress: CompetitionTimeProgressDto = CompetitionTimeProgressDto(),
    val participants: List<ParticipantAnalyticsDto> = emptyList(),
    val dailySeries: List<DailySeriesPointDto> = emptyList(),
    val headToHead: HeadToHeadAnalyticsDto? = null,
    val recentFeed: List<CompetitionFeedItemDto> = emptyList(),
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
    val canDelete: Boolean = false,
    val canCancel: Boolean = false,
    val payoutBreakdown: PayoutBreakdownDto,
    /** Each player's days start at their own midnight. */
    val personalDays: Boolean = false,
    val participants: List<CompetitionParticipantDto> = emptyList(),
    val analytics: CompetitionAnalyticsDto? = null,
    val photoPolicy: String = "NONE",
    val photoStatus: PhotoStatusDto? = null,
    val stakeType: String = "XP_ONLY",
    val prizeText: String? = null,
    val penaltyText: String? = null,
    val stakeAmount: Double? = null,
    val stakeCurrency: String? = null,
    val myStakeAccepted: Boolean = false,
    val pendingSuggestionCount: Int = 0,
    val settlement: List<SettlementLineDto> = emptyList(),
    val tiebreakerEnabled: Boolean = false,
    val tiebreaker: TiebreakerDto? = null,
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

@Serializable
data class JoinCompetitionRequestDto(
    val acceptStake: Boolean = false,
)

@Serializable
data class PhotoStatusDto(
    val policy: String = "NONE",
    val required: Boolean = false,
    val satisfied: Boolean = true,
    val windowEndsAt: String? = null,
    val message: String = "",
)

@Serializable
data class SettlementLineDto(
    val fromUserId: String,
    val toUserId: String,
    val amount: Double,
    val currency: String = "EUR",
)
