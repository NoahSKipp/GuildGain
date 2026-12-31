package com.guildgain.app.core.network.dto

import kotlinx.serialization.Serializable

/** One local day, sent with each request so the server never guesses the timezone. */
@Serializable
data class DayWindowDto(
    val localDate: String,
    val dayStart: String,
    val dayEnd: String,
)

@Serializable
data class TotalDto(
    val metricType: String,
    val value: Double,
)

@Serializable
data class DayStatusDto(
    val localDate: String,
    val sessionCount: Int = 0,
    val totals: List<TotalDto> = emptyList(),
    val finished: Boolean = false,
    val canFinish: Boolean = false,
)

@Serializable
data class FinishDayRequestDto(
    val localDate: String,
    val dayStart: String,
    val dayEnd: String,
    val text: String? = null,
    val imageUrl: String? = null,
)

@Serializable
data class FeedGuildDto(
    val id: String,
    val name: String,
)

@Serializable
data class FeedChallengeDto(
    val id: String,
    val name: String,
    val unitLabel: String? = null,
    val sportCategory: String? = null,
)

/** What the day's total is up against: a quota (DAY, WEEK, PERIOD) or the whole CHALLENGE. */
@Serializable
data class FeedGoalDto(
    val value: Double,
    val period: String,
)

@Serializable
data class FeedPostDto(
    val id: String,
    val author: PersonDto,
    val guild: FeedGuildDto,
    val competition: FeedChallengeDto,
    val localDate: String,
    val createdAt: String,
    val text: String? = null,
    val imageUrl: String? = null,
    val sessionCount: Int = 0,
    val totals: List<TotalDto> = emptyList(),
    val likeCount: Int = 0,
    val likedByMe: Boolean = false,
    /** Up to two people to name: the viewer first, then the latest likes. */
    val topLikers: List<PersonDto> = emptyList(),
    val commentCount: Int = 0,
    /** What each session added, oldest first. */
    val sessionAmounts: List<TotalDto> = emptyList(),
    val goal: FeedGoalDto? = null,
)

@Serializable
data class LikeSummaryDto(
    val likeCount: Int = 0,
    val likedByMe: Boolean = false,
    val topLikers: List<PersonDto> = emptyList(),
)

@Serializable
data class LikersResponseDto(
    val users: List<PersonDto> = emptyList(),
)

@Serializable
data class FeedCommentDto(
    val id: String,
    val author: PersonDto,
    val text: String,
    val createdAt: String,
    val canDelete: Boolean = false,
)

@Serializable
data class CommentRequestDto(
    val text: String,
)

@Serializable
data class FeedResponseDto(
    val hidden: Boolean = false,
    val posts: List<FeedPostDto> = emptyList(),
    /** Pass back to load older posts; null on the last page. */
    val nextCursor: String? = null,
)

@Serializable
data class FeedSessionDto(
    val id: String,
    val metricType: String,
    val value: Double,
    val recordedAt: String,
)

@Serializable
data class FeedPostDetailDto(
    val post: FeedPostDto,
    val sessions: List<FeedSessionDto> = emptyList(),
    val comments: List<FeedCommentDto> = emptyList(),
)
