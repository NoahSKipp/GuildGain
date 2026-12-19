package com.guildgain.app.core.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.guildgain.app.core.network.dto.ActivitySyncItemDto
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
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

        runCatching {
            val steps = client.readRecords(ReadRecordsRequest(StepsRecord::class, timeFilter))
            steps.records.forEach { rec ->
                HealthConnectMapper.mapStepsRecord(
                    metadataId = rec.metadata.id,
                    count = rec.count,
                    endTime = rec.endTime,
                )?.let(output::add)
            }
        }

        runCatching {
            val distances = client.readRecords(ReadRecordsRequest(DistanceRecord::class, timeFilter))
            distances.records.forEach { rec ->
                HealthConnectMapper.mapDistanceMeters(
                    metadataId = rec.metadata.id,
                    meters = rec.distance.inMeters,
                    endTime = rec.endTime,
                )?.let(output::add)
            }
        }

        runCatching {
            val sessions = client.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class, timeFilter))
            sessions.records.forEach { rec ->
                output.addAll(
                    HealthConnectMapper.mapExerciseSession(
                        metadataId = rec.metadata.id,
                        startTime = rec.startTime,
                        endTime = rec.endTime,
                        title = rec.title,
                        exerciseType = rec.exerciseType,
                    ),
                )
            }
        }

        runCatching {
            val activeCal = client.readRecords(
                ReadRecordsRequest(ActiveCaloriesBurnedRecord::class, timeFilter),
            )
            activeCal.records.forEach { rec ->
                HealthConnectMapper.mapCaloriesKcal(
                    metadataId = rec.metadata.id,
                    kilocalories = rec.energy.inKilocalories,
                    endTime = rec.endTime,
                    recordType = "ActiveCaloriesBurnedRecord",
                )?.let(output::add)
            }
        }

        // Fall back to TotalCaloriesBurnedRecord only if ActiveCaloriesBurnedRecord wasn't present
        if (output.none { it.metricType == "CALORIES_KCAL" }) {
            runCatching {
                val totalCal = client.readRecords(
                    ReadRecordsRequest(TotalCaloriesBurnedRecord::class, timeFilter),
                )
                totalCal.records.forEach { rec ->
                    HealthConnectMapper.mapCaloriesKcal(
                        metadataId = rec.metadata.id,
                        kilocalories = rec.energy.inKilocalories,
                        endTime = rec.endTime,
                        recordType = "TotalCaloriesBurnedRecord",
                    )?.let(output::add)
                }
            }
        }

        return HealthConnectMapper.aggregateHourly(output)
    }
}
