package com.guildgain.app

import com.guildgain.app.core.network.NetworkModule
import com.guildgain.app.core.network.dto.CompetitionDetailDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CompetitionAnalyticsDtoTest {

    private val json = NetworkModule.provideJson()

    @Test
    fun `decodes HEAD_TO_HEAD competition detail analytics payload`() {
        val raw = """
            {
              "id": "comp-1",
              "creatorId": "u1",
              "name": "1v1 Weekly Steps",
              "sportCategory": "WALKING",
              "metricType": "STEPS",
              "winCondition": "FIRST_TO_GOAL",
              "targetValue": 50000,
              "startTime": "2027-01-01T00:00:00Z",
              "endTime": "2027-01-07T23:59:59Z",
              "status": "ACTIVE",
              "calculatedXpPool": 420,
              "joined": true,
              "payoutBreakdown": { "rule": "WINNER_TAKES_ALL_100", "firstPlaceXp": 420, "secondPlaceXp": 0, "thirdPlaceXp": 0 },
              "participants": [
                { "userId": "u1", "username": "noah", "displayName": "Noah", "level": 4, "currentValue": 18500, "rank": 1, "xpAwarded": 0 },
                { "userId": "u2", "username": "jordan", "displayName": "Jordan", "level": 3, "currentValue": 12000, "rank": 2, "xpAwarded": 0 }
              ],
              "analytics": {
                "mode": "HEAD_TO_HEAD",
                "viewerUserId": "u1",
                "timeProgress": { "elapsedPct": 50.0, "elapsedDays": 4, "totalDays": 7, "daysRemaining": 3, "dayLabel": "DAY 4 OF 7" },
                "participants": [
                  { "userId": "u1", "todayValue": 8500, "dailyAvg": 4625, "peakDay": 8500, "activeDays": 3, "goalPct": 37.0, "shareOfLeaderPct": 100.0, "gapToLeader": 0.0, "paceProjectedTotal": 37000.0, "onTrackForGoal": false }
                ],
                "dailySeries": [
                  { "dateKey": "2027-01-04", "label": "Mon", "dayNumber": 4, "dailyTarget": 7142.86, "values": { "u1": 8500, "u2": 5000 }, "cumulative": { "u1": 18500, "u2": 12000 } }
                ],
                "headToHead": {
                  "leftUserId": "u1",
                  "rightUserId": "u2",
                  "leftTodayValue": 8500,
                  "rightTodayValue": 5000,
                  "leftGoalPct": 37.0,
                  "rightGoalPct": 24.0,
                  "seriesRecord": { "leftWins": 2, "rightWins": 1, "ties": 0 },
                  "winOutlook": { "leftPct": 62, "rightPct": 38, "label": "Projected win chance" },
                  "leadSummary": "You're ahead by 6,500 steps",
                  "breakdownRows": [
                    { "key": "today", "label": "Today", "category": "TODAY", "leftValue": 8500, "rightValue": 5000, "maxValue": 8500, "capValue": 7142.86, "metricType": "STEPS", "unitLabel": null }
                  ]
                },
                "recentFeed": [
                  { "id": "f1", "userId": "u1", "displayName": "Noah", "username": "noah", "metricType": "STEPS", "value": 8500, "source": "HEALTH_CONNECT", "recordedAt": "2027-01-04T12:00:00Z" }
                ]
              }
            }
        """.trimIndent()

        val dto = json.decodeFromString<CompetitionDetailDto>(raw)
        assertNotNull(dto.analytics)
        assertEquals("HEAD_TO_HEAD", dto.analytics?.mode)
        assertEquals(62, dto.analytics?.headToHead?.winOutlook?.leftPct)
        assertEquals(38, dto.analytics?.headToHead?.winOutlook?.rightPct)
        assertEquals(2, dto.analytics?.headToHead?.seriesRecord?.leftWins)
        assertEquals(1, dto.analytics?.headToHead?.breakdownRows?.size)
        assertEquals(1, dto.analytics?.dailySeries?.size)
        assertEquals(1, dto.analytics?.recentFeed?.size)
    }

    @Test
    fun `decodes legacy competition detail payload without analytics field`() {
        val raw = """
            {
              "id": "comp-legacy",
              "creatorId": "u1",
              "name": "Legacy 10K",
              "sportCategory": "RUNNING",
              "metricType": "DISTANCE_KM",
              "winCondition": "FIRST_TO_GOAL",
              "targetValue": 10,
              "startTime": "2027-01-01T00:00:00Z",
              "endTime": "2027-01-03T00:00:00Z",
              "status": "ACTIVE",
              "calculatedXpPool": 200,
              "joined": true,
              "payoutBreakdown": { "rule": "WINNER_TAKES_ALL_100", "firstPlaceXp": 200, "secondPlaceXp": 0, "thirdPlaceXp": 0 },
              "participants": []
            }
        """.trimIndent()

        val dto = json.decodeFromString<CompetitionDetailDto>(raw)
        assertEquals("comp-legacy", dto.id)
        assertNull(dto.analytics)
    }
}
