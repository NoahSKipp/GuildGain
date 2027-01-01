package com.guildgain.app.core.health

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class HealthConnectMapperTest {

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
    fun dailyTotalUsesDeterministicIdAndRounds() {
        val date = java.time.LocalDate.parse("2026-12-19")
        val start = Instant.parse("2026-12-19T00:00:00Z")
        val end = Instant.parse("2026-12-20T00:00:00Z")
        val item = HealthConnectMapper.mapDailyTotal(
            "DISTANCE_KM", "DistanceRecord", date, 5.43219, end.minusSeconds(60), start, end,
        )!!
        assertEquals("hc:day:DISTANCE_KM:DistanceRecord:2026-12-19", item.externalRecordId)
        assertEquals(5.432, item.value, 0.0001)
        assertEquals("daily", item.metadata?.get("aggregated"))
        assertEquals(start.toString(), item.metadata?.get("dayStart"))
        assertEquals("2026-12-19", item.metadata?.get("localDate"))
    }

    @Test
    fun `a session is dated where it was done`() {
        val start = Instant.parse("2027-01-05T03:00:00Z")
        val items = HealthConnectMapper.mapExerciseSession(
            "sess-1", start, start.plusSeconds(1800), startOffset = java.time.ZoneOffset.of("-05:00"),
        )
        assertEquals(listOf("2027-01-04", "2027-01-04"), items.map { it.metadata?.get("localDate") })
    }

    @Test
    fun dailyTotalSkipsZero() {
        val t = Instant.parse("2026-12-19T00:00:00Z")
        assertNull(
            HealthConnectMapper.mapDailyTotal(
                "STEPS", "StepsRecord", java.time.LocalDate.parse("2026-12-19"), 0.2, t, t, t,
            ),
        )
    }
}
