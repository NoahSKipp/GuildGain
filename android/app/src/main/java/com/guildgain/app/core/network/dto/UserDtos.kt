package com.guildgain.app.core.network.dto

import kotlinx.serialization.Serializable

@Serializable
data class UserPreferencesDto(
    val weekStartsOn: String = "MONDAY",
    val unitSystem: String = "METRIC",
    val dailyStepsGoal: Int = 10_000,
    val dailyActiveMinutesGoal: Int = 45,
    val defaultLeaderboardScope: String = "monthly",
    val showGuildBoard: Boolean = true,
    val shareProgressPhotos: Boolean = true,
)

@Serializable
data class UpdateUserPreferencesRequestDto(
    val weekStartsOn: String? = null,
    val unitSystem: String? = null,
    val dailyStepsGoal: Int? = null,
    val dailyActiveMinutesGoal: Int? = null,
    val defaultLeaderboardScope: String? = null,
    val showGuildBoard: Boolean? = null,
    val shareProgressPhotos: Boolean? = null,
)

@Serializable
data class UserPreferencesResponseDto(
    val preferences: UserPreferencesDto,
)

@Serializable
data class UserDto(
    val id: String,
    val username: String,
    val displayName: String,
    val email: String? = null,
    val avatarUrl: String? = null,
    val totalXp: Int = 0,
    val level: Int = 1,
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val lastActivityDate: String? = null,
    val preferences: UserPreferencesDto? = null,
    val createdAt: String? = null,
)

@Serializable
data class LevelProgressDto(
    val level: Int,
    val totalXp: Int,
    val xpIntoCurrentLevel: Int,
    val xpForNextLevel: Int,
    val progress: Double,
)

@Serializable
data class BadgeDto(
    val id: String,
    val title: String,
    val description: String,
    val icon: String = "star",
    val unlocked: Boolean,
)

@Serializable
data class UserStatsDto(
    val activeCompetitions: Int = 0,
    val competitionsWon: Int = 0,
    val guildsCount: Int = 0,
)

@Serializable
data class MeResponseDto(
    val user: UserDto,
    val levelProgress: LevelProgressDto,
    val badges: List<BadgeDto> = emptyList(),
    val stats: UserStatsDto = UserStatsDto(),
)

@Serializable
data class UpdateMeRequestDto(
    val displayName: String? = null,
    val username: String? = null,
    val preferences: UpdateUserPreferencesRequestDto? = null,
)

@Serializable
data class UpdateMeResponseDto(
    val user: UserDto,
)

@Serializable
data class AvatarUploadResponseDto(
    val avatarUrl: String,
)

@Serializable
data class XpLedgerEntryDto(
    val id: String,
    val amount: Int,
    val reason: String,
    val competitionId: String? = null,
    val competitionName: String? = null,
    val sportCategory: String? = null,
    val createdAt: String,
)

@Serializable
data class XpHistoryResponseDto(
    val entries: List<XpLedgerEntryDto> = emptyList(),
)

@Serializable
data class UsersSearchResponseDto(
    val users: List<UserDto> = emptyList(),
)

@Serializable
data class FriendItemDto(
    val id: String,
    val username: String,
    val displayName: String,
    val avatarUrl: String? = null,
    val totalXp: Int = 0,
    val level: Int = 1,
    val currentStreak: Int = 0,
    val since: String? = null,
    val requestedAt: String? = null,
)

@Serializable
data class FriendsListResponseDto(
    val accepted: List<FriendItemDto> = emptyList(),
    val incoming: List<FriendItemDto> = emptyList(),
    val outgoing: List<FriendItemDto> = emptyList(),
)

@Serializable
data class FriendRequestDto(
    val userId: String? = null,
    val username: String? = null,
)
