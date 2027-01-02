package com.guildgain.app.core.network.dto

import kotlinx.serialization.Serializable

/** Someone asked about a late entry; [votedAt] is set once they have answered. */
@Serializable
data class VoterDto(
    val id: String,
    val displayName: String,
    val username: String,
    val avatarUrl: String? = null,
    val votedAt: String? = null,
)

/** An entry for a past day that counts only if the rest of the guild approves it. */
@Serializable
data class LogRequestDto(
    val id: String,
    val guildId: String,
    val competitionId: String,
    val competitionName: String,
    val sportCategory: String = "",
    val metricType: String,
    val unitLabel: String? = null,
    val value: Double,
    val note: String? = null,
    val imageUrl: String? = null,
    val localDate: String,
    /** "PENDING", "APPROVED" or "REJECTED". */
    val status: String,
    val createdAt: String,
    val closesAt: String,
    val requester: PersonDto,
    val mine: Boolean = false,
    val canVote: Boolean = false,
    val myVote: Boolean? = null,
    val approvals: List<VoterDto> = emptyList(),
    val denials: List<VoterDto> = emptyList(),
    val waiting: List<VoterDto> = emptyList(),
) {
    val pending: Boolean get() = status == "PENDING"

    /** Still wanting this member's answer. */
    val needsMyVote: Boolean get() = canVote && myVote == null
}

@Serializable
data class LogRequestsResponseDto(val requests: List<LogRequestDto> = emptyList())
