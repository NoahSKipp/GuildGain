package com.guildgain.app.core.health

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class HealthConnectMapperTest {

    @Test
    fun `maps StepsRecord with deterministic hc metadata id`() {
        val t = Instant.parse("2026-12-18T10:00:00Z")
        val item = HealthConnectMapper.mapStepsRecord("abc-123", 8420L, t)

        assertNotNull(item)
        assertEquals("hc:abc-123", item!!.externalRecordId)
        assertEquals("STEPS", item.metricType)
        assertEquals(8420.0, item.value, 0.001)
        assertEquals(t.toString(), item.recordedAt)
    }

    @Test
    fun `returns null for zero or negative step counts`() {
        assertNull(HealthConnectMapper.mapStepsRecord("zero", 0L, Instant.now()))
        assertNull(HealthConnectMapper.mapStepsRecord("neg", -10L, Instant.now()))
    }

    @Test
    fun `converts distance meters to kilometers rounded to 3 decimals`() {
        val t = Instant.parse("2026-12-18T11:00:00Z")
        val item = HealthConnectMapper.mapDistanceMeters("dist-1", 10_456.7, t)

        assertNotNull(item)
        assertEquals("hc:dist-1", item!!.externalRecordId)
        assertEquals("DISTANCE_KM", item.metricType)
        assertEquals(10.457, item.value, 0.0001)
    }

    @Test
    fun `maps ExerciseSessionRecord to both ACTIVE_MINUTES and WORKOUT_COUNT with unique ids`() {
        val start = Instant.parse("2026-12-18T08:00:00Z")
        val end = Instant.parse("2026-12-18T08:45:00Z")
        val items = HealthConnectMapper.mapExerciseSession("sess-9", start, end, title = "Tempo Run")

        assertEquals(2, items.size)
        assertEquals("hc:sess-9", items[0].externalRecordId)
        assertEquals("ACTIVE_MINUTES", items[0].metricType)
        assertEquals(45.0, items[0].value, 0.001)

        assertEquals("hc:sess-9:workout", items[1].externalRecordId)
        assertEquals("WORKOUT_COUNT", items[1].metricType)
        assertEquals(1.0, items[1].value, 0.001)
    }

    @Test
    fun `maps calories with recordType namespaced external id`() {
        val t = Instant.parse("2026-12-18T12:00:00Z")
        val item = HealthConnectMapper.mapCaloriesKcal("cal-5", 512.34, t, "ActiveCaloriesBurnedRecord")

        assertNotNull(item)
        assertEquals("hc:cal-5:ActiveCaloriesBurnedRecord", item!!.externalRecordId)
        assertEquals("CALORIES_KCAL", item.metricType)
        assertEquals(512.3, item.value, 0.001)
    }

    @Test
    fun aggregatesTinyCalorieRecordsIntoOneHourlyLog() {
        fun cal(id: String, kcal: Double, at: String) =
            HealthConnectMapper.mapCaloriesKcal(id, kcal, Instant.parse(at), "ActiveCaloriesBurnedRecord")!!
        val items = listOf(
            cal("a", 1.0, "2026-12-19T19:05:00Z"),
            cal("b", 1.0, "2026-12-19T19:10:00Z"),
            cal("c", 1.5, "2026-12-19T19:40:00Z"),
            cal("d", 1.0, "2026-12-19T20:02:00Z"),
        )
        val out = HealthConnectMapper.aggregateHourly(items)
        assertEquals(2, out.size)
        val firstHour = out.first { it.recordedAt.startsWith("2026-12-19T19:40") }
        assertEquals(3.5, firstHour.value, 0.001)
        assertTrue(firstHour.externalRecordId.startsWith("hc:agg:CALORIES_KCAL:"))
    }

    @Test
    fun aggregationLeavesWorkoutRecordsUntouched() {
        val sessions = HealthConnectMapper.mapExerciseSession(
            "s1", Instant.parse("2026-12-19T10:00:00Z"), Instant.parse("2026-12-19T10:30:00Z"),
        )
        assertEquals(
            sessions.map { it.externalRecordId },
            HealthConnectMapper.aggregateHourly(sessions).map { it.externalRecordId },
        )
    }
}
