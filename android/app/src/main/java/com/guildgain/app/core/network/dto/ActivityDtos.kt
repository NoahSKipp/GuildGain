package com.guildgain.app.core.network.dto

import kotlinx.serialization.Serializable

@Serializable
data class ActivitySyncItemDto(
    val externalRecordId: String,
    val metricType: String,
    val value: Double,
    val recordedAt: String,
    val metadata: Map<String, String>? = null,
)

@Serializable
data class ActivitySyncRequestDto(
    val records: List<ActivitySyncItemDto>,
)

@Serializable
data class ActivitySyncResponseDto(
    val inserted: Int,
    val skippedDuplicates: Int,
    val updatedCompetitions: List<String> = emptyList(),
    val syncedAt: String,
)

@Serializable
data class ManualActivityRequestDto(
    val competitionId: String? = null,
    val metricType: String,
    val value: Double? = null,
    val exerciseName: String? = null,
    val sets: Int? = null,
    val reps: Int? = null,
    val weightKg: Double? = null,
    val recordedAt: String? = null,
    val progressPhotoId: String? = null,
    /** Shown to the guild with an entry for a past day. */
    val note: String? = null,
)

@Serializable
data class ManualActivityResponseDto(
    val id: String,
)

@Serializable
data class ActivityLogDto(
    val id: String,
    val competitionId: String? = null,
    val source: String,
    val externalRecordId: String,
    val metricType: String,
    val value: Double,
    val recordedAt: String,
    val metadata: kotlinx.serialization.json.JsonObject? = null,
)

@Serializable
data class ActivitiesListResponseDto(
    val activities: List<ActivityLogDto> = emptyList(),
)
