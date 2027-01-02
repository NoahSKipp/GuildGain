package com.guildgain.app.core.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.guildgain.app.core.network.dto.ActivitySyncItemDto
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.LocalDateTime
import java.time.Period
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

enum class HealthConnectAvailability {
    AVAILABLE,
    UPDATE_REQUIRED,
    UNAVAILABLE,
}

@Singleton
class HealthConnectManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    val requiredPermissions: Set<String> = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(DistanceRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class),
    )

    fun checkAvailability(): HealthConnectAvailability {
        return when (HealthConnectClient.getSdkStatus(context)) {
            HealthConnectClient.SDK_AVAILABLE -> HealthConnectAvailability.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthConnectAvailability.UPDATE_REQUIRED
            else -> HealthConnectAvailability.UNAVAILABLE
        }
    }

    private fun getClientOrNull(): HealthConnectClient? {
        return if (checkAvailability() == HealthConnectAvailability.AVAILABLE) {
            HealthConnectClient.getOrCreate(context)
        } else {
            null
        }
    }

    suspend fun hasAllPermissions(): Boolean {
        val client = getClientOrNull() ?: return false
        return runCatching {
            client.permissionController.getGrantedPermissions().containsAll(requiredPermissions)
        }.getOrDefault(false)
    }

    suspend fun readRecordsSince(since: Instant, until: Instant = Instant.now()): List<ActivitySyncItemDto> {
        val client = getClientOrNull() ?: return emptyList()
        // Align to the start of the hour so hourly buckets are always summed from complete data.
        val alignedSince = since.truncatedTo(java.time.temporal.ChronoUnit.HOURS)
        val timeFilter = TimeRangeFilter.between(alignedSince, until)
        val output = mutableListOf<ActivitySyncItemDto>()

        // Daily totals from Health Connect's aggregation API (de-duplicated across apps/devices).
        val zone = ZoneId.systemDefault()
        val nowLocal = LocalDateTime.ofInstant(until, zone)
        val today = nowLocal.toLocalDate()
        val windowStart = alignedSince.atZone(zone).toLocalDate().atStartOfDay()
        val dailyMetrics = setOf(
            StepsRecord.COUNT_TOTAL,
            DistanceRecord.DISTANCE_TOTAL,
            ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL,
            TotalCaloriesBurnedRecord.ENERGY_TOTAL,
        )

        runCatching {
            val days = client.aggregateGroupByPeriod(
                AggregateGroupByPeriodRequest(
                    metrics = dailyMetrics,
                    timeRangeFilter = TimeRangeFilter.between(windowStart, nowLocal),
                    timeRangeSlicer = Period.ofDays(1),
                ),
            )
            val activeCal = mutableListOf<ActivitySyncItemDto>()
            val totalCal = mutableListOf<ActivitySyncItemDto>()
            days.forEach { day ->
                val date = day.startTime.toLocalDate()
                val dayStart = date.atStartOfDay(zone).toInstant()
                val dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant()
                val recordedAt = if (date == today) until else dayEnd.minusSeconds(60)

                fun add(metric: String, recordType: String, value: Double?, into: MutableList<ActivitySyncItemDto>) {
                    if (value == null) return
                    HealthConnectMapper.mapDailyTotal(metric, recordType, date, value, recordedAt, dayStart, dayEnd)
                        ?.let(into::add)
                }

                add("STEPS", "StepsRecord", day.result[StepsRecord.COUNT_TOTAL]?.toDouble(), output)
                add("DISTANCE_KM", "DistanceRecord", day.result[DistanceRecord.DISTANCE_TOTAL]?.inKilometers, output)
                add("CALORIES_KCAL", "ActiveCaloriesBurnedRecord", day.result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories, activeCal)
                add("CALORIES_KCAL", "TotalCaloriesBurnedRecord", day.result[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories, totalCal)
            }
            // Prefer active calories; fall back to total calories only if no active data exists at all.
            output.addAll(if (activeCal.isNotEmpty()) activeCal else totalCal)
        }

        runCatching {
            val sessions = client.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class, timeFilter))
            sessions.records.forEach { rec ->
                output.addAll(
                    HealthConnectMapper.mapExerciseSession(
                        metadataId = rec.metadata.id,
                        startTime = rec.startTime,
                        endTime = rec.endTime,
                        startOffset = rec.startZoneOffset,
                        title = rec.title,
                        exerciseType = rec.exerciseType,
                        exerciseTypeName = ExerciseSessionRecord.EXERCISE_TYPE_INT_TO_STRING_MAP[rec.exerciseType]
                            ?.replace('_', ' ')
                            ?.replaceFirstChar { it.uppercase() },
                    ),
                )
            }
        }

        return output
    }
}
