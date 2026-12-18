package com.guildgain.app.core.network.dto

import kotlinx.serialization.Serializable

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
    val startTime: String,
    val endTime: String,
    val status: String,
    val calculatedXpPool: Int = 0,
    val winnerUserId: String? = null,
    val participantCount: Int = 0,
    val joined: Boolean = false,
    val myCurrentValue: Double = 0.0,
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
    val startTime: String? = null,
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
)

@Serializable
data class PreviewXpResponseDto(
    val poolXp: Int,
    val effortScore: Double,
    val durationFactor: Double,
    val participationMultiplier: Double,
    val ineligibleReason: String? = null,
    val payoutPreview: PayoutBreakdownDto,
)

@Serializable
data class JoinCompetitionResponseDto(
    val joined: Boolean,
    val participantCount: Int,
    val calculatedXpPool: Int,
)
