package com.guildgain.app.core.network.dto

import kotlinx.serialization.Serializable

@Serializable
data class GuildSummaryDto(
    val id: String,
    val name: String,
    val description: String? = null,
    val avatarUrl: String? = null,
    val inviteCode: String,
    val inviteLink: String,
    val webInviteLink: String? = null,
    val ownerId: String,
    val myRole: String,
    val memberCount: Int = 1,
    val activeCompetitionsCount: Int = 0,
    val createdAt: String? = null,
)

@Serializable
data class GuildsResponseDto(
    val guilds: List<GuildSummaryDto> = emptyList(),
)

@Serializable
data class CreateGuildRequestDto(
    val name: String,
    val description: String? = null,
)

@Serializable
data class JoinGuildRequestDto(
    val inviteCode: String,
)

@Serializable
data class JoinGuildResponseDto(
    val guildId: String,
    val name: String,
    val role: String,
    val alreadyMember: Boolean = false,
)

@Serializable
data class GuildMemberDto(
    val userId: String,
    val role: String,
    val joinedAt: String? = null,
    val username: String,
    val displayName: String,
    val avatarUrl: String? = null,
    val totalXp: Int = 0,
    val level: Int = 1,
    val currentStreak: Int = 0,
)

@Serializable
data class GuildDetailDto(
    val id: String,
    val name: String,
    val description: String? = null,
    val avatarUrl: String? = null,
    val inviteCode: String,
    val inviteLink: String,
    val webInviteLink: String? = null,
    val ownerId: String,
    val myRole: String,
    val activeCompetitionsCount: Int = 0,
    val members: List<GuildMemberDto> = emptyList(),
)

@Serializable
data class GuildLeaderboardEntryDto(
    val rank: Int,
    val userId: String,
    val username: String,
    val displayName: String,
    val avatarUrl: String? = null,
    val role: String,
    val level: Int,
    val totalXp: Int,
    val currentStreak: Int,
    val score: Int,
)

@Serializable
data class GuildLeaderboardResponseDto(
    val guildId: String,
    val scope: String,
    val entries: List<GuildLeaderboardEntryDto> = emptyList(),
)

@Serializable
data class GuildEventActorDto(
    val id: String,
    val displayName: String,
    val username: String,
    val avatarUrl: String? = null,
)

@Serializable
data class GuildEventDto(
    val id: String,
    val eventType: String,
    val summary: String,
    val actor: GuildEventActorDto? = null,
    val createdAt: String,
)

@Serializable
data class GuildFeedResponseDto(
    val events: List<GuildEventDto> = emptyList(),
)

@Serializable
data class RotateInviteResponseDto(
    val inviteCode: String,
    val inviteLink: String,
    val webInviteLink: String? = null,
)

@Serializable
data class UpdateMemberRoleRequestDto(
    val role: String,
)
