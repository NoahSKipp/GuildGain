package com.guildgain.app.core.health

import com.guildgain.app.core.network.dto.ActivitySyncItemDto
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.roundToInt

/**
 * Pure JVM-testable mappers converting Health Connect records into deduplicated API DTOs
 * plus strength training volume.
 */
object HealthConnectMapper {

    /**
     * One log per metric per local day, built from Health Connect's own aggregation (the same totals
     * Google Fit / calorie trackers show, de-duplicated across apps and devices). The deterministic id
     * means re-syncing a day simply updates that day's total.
     */
    fun mapDailyTotal(
        metricType: String,
        recordType: String,
        date: java.time.LocalDate,
        value: Double,
        recordedAt: Instant,
        dayStart: Instant,
        dayEnd: Instant,
    ): ActivitySyncItemDto? {
        val rounded = when (metricType) {
            "STEPS" -> value.roundToInt().toDouble()
            "DISTANCE_KM" -> (value * 1000.0).roundToInt() / 1000.0
            else -> (value * 10.0).roundToInt() / 10.0
        }
        if (rounded <= 0.0) return null
        return ActivitySyncItemDto(
            externalRecordId = "hc:day:$metricType:$recordType:$date",
            metricType = metricType,
            value = rounded,
            recordedAt = recordedAt.toString(),
            metadata = mapOf(
                "recordType" to recordType,
                "aggregated" to "daily",
                "localDate" to date.toString(),
                "dayStart" to dayStart.toString(),
                "dayEnd" to dayEnd.toString(),
            ),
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
        exerciseTypeName: String? = null,
        startOffset: ZoneOffset? = null,
    ): List<ActivitySyncItemDto> {
        val minutes = Duration.between(startTime, endTime).toMinutes().coerceAtLeast(0L)
        if (minutes <= 0L) return emptyList()

        val meta = buildMap {
            put("recordType", "ExerciseSessionRecord")
            // The date where it was done, which need not be where the phone is now.
            put("localDate", startTime.atZone(startOffset ?: ZoneId.systemDefault()).toLocalDate().toString())
            if (!title.isNullOrBlank()) put("title", title)
            if (exerciseType != null) put("exerciseType", exerciseType.toString())
            if (!exerciseTypeName.isNullOrBlank()) put("exerciseTypeName", exerciseTypeName)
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
}
