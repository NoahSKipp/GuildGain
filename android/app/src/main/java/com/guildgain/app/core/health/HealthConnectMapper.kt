package com.guildgain.app.core.health

import com.guildgain.app.core.network.dto.ActivitySyncItemDto
import java.time.Duration
import java.time.Instant
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure JVM-testable mappers converting Health Connect records into deduplicated API DTOs
 * plus strength training volume & level helpers.
 */
object HealthConnectMapper {

    fun mapStepsRecord(
        metadataId: String,
        count: Long,
        endTime: Instant,
    ): ActivitySyncItemDto? {
        if (count <= 0L) return null
        return ActivitySyncItemDto(
            externalRecordId = "hc:$metadataId",
            metricType = "STEPS",
            value = count.toDouble(),
            recordedAt = endTime.toString(),
            metadata = mapOf("recordType" to "StepsRecord"),
        )
    }

    fun mapDistanceMeters(
        metadataId: String,
        meters: Double,
        endTime: Instant,
    ): ActivitySyncItemDto? {
        if (meters <= 0.0) return null
        val km = ((meters / 1000.0) * 1000.0).roundToInt() / 1000.0
        return ActivitySyncItemDto(
            externalRecordId = "hc:$metadataId",
            metricType = "DISTANCE_KM",
            value = km,
            recordedAt = endTime.toString(),
            metadata = mapOf("recordType" to "DistanceRecord"),
        )
    }

    fun mapCaloriesKcal(
        metadataId: String,
        kilocalories: Double,
        endTime: Instant,
        recordType: String,
    ): ActivitySyncItemDto? {
        if (kilocalories <= 0.0) return null
        val rounded = (kilocalories * 10.0).roundToInt() / 10.0
        return ActivitySyncItemDto(
            externalRecordId = "hc:$metadataId:$recordType",
            metricType = "CALORIES_KCAL",
            value = rounded,
            recordedAt = endTime.toString(),
            metadata = mapOf("recordType" to recordType),
        )
    }

    /**
     * Maps a Health Connect ExerciseSessionRecord into both ACTIVE_MINUTES and WORKOUT_COUNT
     * using distinct deterministic externalRecordIds so repeated syncs never double-count.
     */
    fun mapExerciseSession(
        metadataId: String,
        startTime: Instant,
        endTime: Instant,
        title: String? = null,
        exerciseType: Int? = null,
    ): List<ActivitySyncItemDto> {
        val minutes = Duration.between(startTime, endTime).toMinutes().coerceAtLeast(0L)
        if (minutes <= 0L) return emptyList()

        val meta = buildMap {
            put("recordType", "ExerciseSessionRecord")
            if (!title.isNullOrBlank()) put("title", title)
            if (exerciseType != null) put("exerciseType", exerciseType.toString())
        }

        return listOf(
            ActivitySyncItemDto(
                externalRecordId = "hc:$metadataId",
                metricType = "ACTIVE_MINUTES",
                value = minutes.toDouble(),
                recordedAt = endTime.toString(),
                metadata = meta,
            ),
            ActivitySyncItemDto(
                externalRecordId = "hc:$metadataId:workout",
                metricType = "WORKOUT_COUNT",
                value = 1.0,
                recordedAt = endTime.toString(),
                metadata = meta,
            ),
        )
    }
}

object StrengthVolumeCalculator {
    fun totalVolumeKg(sets: Int, reps: Int, weightKg: Double): Double {
        require(sets >= 1) { "Sets must be at least 1" }
        require(reps >= 1) { "Reps must be at least 1" }
        require(weightKg >= 0.0) { "Weight cannot be negative" }
        return ((sets * reps * weightKg) * 100.0).roundToInt() / 100.0
    }

    fun xpRequiredForNextLevel(level: Int): Int {
        val safe = level.coerceAtLeast(1)
        return (100.0 * safe.toDouble().pow(1.5)).roundToInt()
    }
}
