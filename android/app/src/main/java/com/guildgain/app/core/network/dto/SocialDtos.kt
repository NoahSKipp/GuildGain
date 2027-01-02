package com.guildgain.app.core.network.dto

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

@Serializable
data class PersonDto(
    val id: String,
    val displayName: String,
    val username: String,
    val avatarUrl: String? = null,
)

@Serializable
data class PhotoUploadResponseDto(
    val url: String,
)

@Serializable
data class GuildPostDto(
    val id: String,
    val author: PersonDto,
    val text: String? = null,
    val imageUrl: String? = null,
    val competitionId: String? = null,
    val isVisible: Boolean = true,
    val isMine: Boolean = false,
    val createdAt: String,
)

@Serializable
data class GuildPostsResponseDto(
    val boardHidden: Boolean = false,
    val posts: List<GuildPostDto> = emptyList(),
)

@Serializable
data class CreateGuildPostRequestDto(
    val text: String? = null,
    val imageUrl: String? = null,
    val competitionId: String? = null,
)

@Serializable
data class PatchGuildPostRequestDto(
    val isVisible: Boolean,
)

@Serializable
data class ProgressPhotoDto(
    val id: String,
    val user: PersonDto? = null,
    val imageUrl: String,
    val caption: String? = null,
    val createdAt: String,
)

@Serializable
data class ProgressPhotosResponseDto(
    val photos: List<ProgressPhotoDto> = emptyList(),
)

@Serializable
data class CreateProgressPhotoRequestDto(
    val imageUrl: String,
    val caption: String? = null,
    val shareToGuild: Boolean? = null,
)

@Serializable
data class CreateProgressPhotoResponseDto(
    val id: String,
    val imageUrl: String,
    val caption: String? = null,
    val createdAt: String,
    val guildPostId: String? = null,
)

@Serializable
data class StakeSuggestionDto(
    val id: String,
    val kind: String,
    val text: String,
    val status: String,
    val user: PersonDto? = null,
    val createdAt: String? = null,
)

@Serializable
data class StakeSuggestionsResponseDto(
    val suggestions: List<StakeSuggestionDto> = emptyList(),
)

@Serializable
data class CreateStakeSuggestionRequestDto(
    val kind: String,
    val text: String,
)

@Serializable
data class ResolveSuggestionRequestDto(
    val accept: Boolean,
)

@Serializable
data class NotificationDto(
    val id: String,
    val type: String,
    val title: String,
    val body: String,
    val read: Boolean = false,
    val createdAt: String,
    val data: JsonObject? = null,
) {
    /** The feed post a like or comment is about. */
    val postId: String?
        get() = text("postId")

    /** The guild whose recap a roast belongs to. */
    val recapGuildId: String?
        get() = if (type == "ROAST" || type == "RECAP") text("guildId") else null

    /** The day that roast was about, on the roaster's calendar. */
    val recapDate: String?
        get() = if (type == "ROAST") text("localDate") else null

    /** The guild whose late entries a vote request or its outcome is about. */
    val approvalsGuildId: String?
        get() = if (type == "LOG_APPROVAL" || type == "LOG_RESULT") text("guildId") else null

    /** The picture of whoever is asking for a vote. */
    val avatarUrl: String?
        get() = text("avatarUrl")

    /** The challenge a stake or tiebreaker message is about. */
    val competitionId: String?
        get() = if (type == "TIEBREAKER" || type == "REMINDER" || type.startsWith("STAKE_")) text("competitionId") else null

    private fun text(key: String): String? = (data?.get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content
}

@Serializable
data class NotificationsResponseDto(
    val unreadCount: Int = 0,
    val notifications: List<NotificationDto> = emptyList(),
)
