package com.guildgain.app.core.network.dto

import kotlinx.serialization.Serializable

/** How a guild did on one day. Mirrors the server's recap. */
@Serializable
data class RecapDto(
    val localDate: String,
    val guild: RecapGuildDto,
    val hidden: Boolean = false,
    val score: RecapScoreDto = RecapScoreDto(),
    val streak: RecapStreakDto = RecapStreakDto(),
    val challenges: List<RecapChallengeDto> = emptyList(),
)

@Serializable
data class RecapGuildDto(val id: String, val name: String)

@Serializable
data class RecapScoreDto(val done: Int = 0, val total: Int = 0, val pending: Int = 0)

@Serializable
data class RecapStreakDto(val days: Int = 0, val broken: Boolean = false)

@Serializable
data class RecapChallengeDto(
    val id: String,
    val name: String,
    val unitLabel: String? = null,
    val sportCategory: String = "",
    val metricType: String = "",
    val goal: FeedGoalDto? = null,
    val members: List<RecapMemberDto> = emptyList(),
)

@Serializable
data class RecapMemberDto(
    val user: PersonDto,
    /** "DONE", "SHORT" or "NONE". */
    val status: String,
    val total: Double = 0.0,
    val sessions: List<RecapSessionDto> = emptyList(),
    val tags: List<String> = emptyList(),
    val roasts: List<RoastDto> = emptyList(),
    /** Their day is not over where they are, and not done yet. */
    val stillGoing: Boolean = false,
    /** Null from a server that does not say. */
    val canRoast: Boolean? = null,
    val utcOffsetMinutes: Int? = null,
    val dayEndsAt: String? = null,
)

/** A null time marks a daily total, which has no real time of day. */
@Serializable
data class RecapSessionDto(val value: Double, val recordedAt: String? = null)

@Serializable
data class RoastDto(
    val id: String,
    val author: PersonDto,
    val text: String,
    val createdAt: String,
    val canDelete: Boolean = false,
)

@Serializable
data class RoastRequestDto(
    val localDate: String,
    val dayStart: String,
    val dayEnd: String,
    val targetUserId: String,
    val text: String,
)
