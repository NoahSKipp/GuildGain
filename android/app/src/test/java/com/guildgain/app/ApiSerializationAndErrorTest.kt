package com.guildgain.app

import com.guildgain.app.core.network.NetworkModule
import com.guildgain.app.core.network.dto.ActivitySyncItemDto
import com.guildgain.app.core.network.dto.CreateCompetitionRequestDto
import com.guildgain.app.core.network.dto.CreateGuildRequestDto
import com.guildgain.app.core.network.dto.FriendRequestDto
import com.guildgain.app.core.network.dto.ManualActivityRequestDto
import com.guildgain.app.core.network.parseApiErrorBody
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiSerializationAndErrorTest {

    private val json = NetworkModule.provideJson()

    @Test
    fun `json omits null optional fields across request DTOs`() {
        val guildPayload = json.encodeToString(
            CreateGuildRequestDto(name = "Iron Club", description = null),
        )
        assertTrue(guildPayload.contains("\"name\":\"Iron Club\""))
        assertFalse(guildPayload.contains("description"))

        val syncPayload = json.encodeToString(
            ActivitySyncItemDto(
                externalRecordId = "hc-123",
                metricType = "STEPS",
                value = 5000.0,
                recordedAt = "2027-01-01T10:00:00Z",
                metadata = null,
            ),
        )
        assertTrue(syncPayload.contains("\"externalRecordId\":\"hc-123\""))
        assertFalse(syncPayload.contains("metadata"))

        val compPayload = json.encodeToString(
            CreateCompetitionRequestDto(
                templateId = null,
                guildId = null,
                name = "Weekend 10K",
                description = null,
                sportCategory = "RUNNING",
                metricType = "DISTANCE_KM",
                winCondition = "FIRST_TO_GOAL",
                targetValue = 10.0,
                unitLabel = null,
                rulesConfig = null,
                startTime = null,
                endTime = null,
                durationHours = 48,
            ),
        )
        assertFalse(compPayload.contains("templateId"))
        assertFalse(compPayload.contains("guildId"))
        assertFalse(compPayload.contains("description"))
        assertFalse(compPayload.contains("unitLabel"))
        assertFalse(compPayload.contains("rulesConfig"))
        assertFalse(compPayload.contains("startTime"))
        assertFalse(compPayload.contains("endTime"))
        assertTrue(compPayload.contains("\"durationHours\":48"))
        assertTrue(compPayload.contains("\"saveAsTemplate\":false"))
        assertTrue(compPayload.contains("\"invitedUserIds\":[]"))

        val manualPayload = json.encodeToString(
            ManualActivityRequestDto(
                competitionId = null,
                metricType = "STEPS",
                value = 1500.0,
                exerciseName = null,
                sets = null,
                reps = null,
                weightKg = null,
                recordedAt = null,
            ),
        )
        assertFalse(manualPayload.contains("competitionId"))
        assertFalse(manualPayload.contains("exerciseName"))
        assertFalse(manualPayload.contains("sets"))
        assertFalse(manualPayload.contains("reps"))
        assertFalse(manualPayload.contains("weightKg"))
        assertFalse(manualPayload.contains("recordedAt"))

        val friendPayload = json.encodeToString(
            FriendRequestDto(userId = null, username = "alice"),
        )
        assertFalse(friendPayload.contains("userId"))
        assertTrue(friendPayload.contains("\"username\":\"alice\""))
    }

    @Test
    fun `parseApiErrorBody extracts Fastify message and Zod details`() {
        val zodBody = """
            {
              "error": "Validation Error",
              "details": {
                "formErrors": ["Provide either userId or username"],
                "fieldErrors": {
                  "description": ["Expected string, received null"],
                  "name": ["String must contain at least 2 character(s)"]
                }
              }
            }
        """.trimIndent()
        val parsed = parseApiErrorBody(zodBody, 400)
        assertTrue(parsed.contains("Validation Error"))
        assertTrue(parsed.contains("Provide either userId or username"))
        assertTrue(parsed.contains("description: Expected string, received null"))
        assertTrue(parsed.contains("name: String must contain at least 2 character(s)"))

        val msgBody = """{"error":"Validation Error","message":"endTime must be after startTime"}"""
        val parsedMsg = parseApiErrorBody(msgBody, 400)
        assertTrue(parsedMsg == "endTime must be after startTime")

        val empty = parseApiErrorBody("", 500)
        assertTrue(empty == "HTTP 500")
    }
}
