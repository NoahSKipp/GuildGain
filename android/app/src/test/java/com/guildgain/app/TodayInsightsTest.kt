package com.guildgain.app

import com.guildgain.app.data.repository.rankLabel
import com.guildgain.app.data.repository.shareRanks
import com.guildgain.app.core.database.CachedActivityEntity
import com.guildgain.app.core.database.CachedCompetitionEntity
import com.guildgain.app.core.network.dto.CompetitionDetailDto
import com.guildgain.app.core.network.dto.CompetitionParticipantDto
import com.guildgain.app.core.network.dto.CurrentPeriodDto
import com.guildgain.app.core.network.dto.GuildLeaderboardEntryDto
import com.guildgain.app.core.network.dto.PayoutBreakdownDto
import com.guildgain.app.ui.home.computeCompetitionStandingInsight
import com.guildgain.app.ui.home.activeDaysLabel
import com.guildgain.app.ui.home.computeDailyHealthSummary
import com.guildgain.app.ui.home.deltaVsWeek
import com.guildgain.app.ui.home.computeGuildStandingSummary
import com.guildgain.app.ui.home.formatTimeRemaining
import com.guildgain.app.ui.home.guildCardRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class TodayInsightsTest {

    private val fixedNow = Instant.parse("2026-12-19T12:00:00Z")

    @Test
    fun `daily health summary aggregates today and 7-day averages accurately`() {
        val activities = listOf(
            CachedActivityEntity("1", "HEALTH_CONNECT", "STEPS", 8400.0, "2026-12-19T08:00:00Z"),
            CachedActivityEntity("2", "HEALTH_CONNECT", "STEPS", 1000.0, "2026-12-19T10:30:00Z"),
            CachedActivityEntity("3", "HEALTH_CONNECT", "STEPS", 7000.0, "2026-12-18T12:00:00Z"),
            CachedActivityEntity("4", "HEALTH_CONNECT", "STEPS", 14000.0, "2026-12-17T12:00:00Z"),
            CachedActivityEntity("5", "HEALTH_CONNECT", "DISTANCE_KM", 4.1, "2026-12-19T09:00:00Z"),
            CachedActivityEntity("6", "HEALTH_CONNECT", "DISTANCE_KM", 6.4, "2026-12-15T09:00:00Z"),
            CachedActivityEntity("7", "HEALTH_CONNECT", "ACTIVE_MINUTES", 42.0, "2026-12-19T09:00:00Z"),
            CachedActivityEntity("8", "MANUAL", "VOLUME_KG", 2450.0, "2026-12-19T07:00:00Z"),
            CachedActivityEntity("9", "MANUAL", "VOLUME_KG", 3000.0, "2026-12-10T07:00:00Z"), // outside 7d window
        )

        val summary = computeDailyHealthSummary(activities, now = fixedNow, zone = ZoneOffset.UTC)

        assertEquals(9400, summary.stepsToday)
        // Total 7d steps = 9400 + 7000 + 14000 = 30400 -> avg / 7 = 4343
        assertEquals(4343, summary.steps7dAvg)
        assertEquals(116, summary.stepsDeltaPct)
        assertEquals(4.1, summary.distanceKmToday, 0.01)
        assertEquals(10.5, summary.distanceKm7dTotal, 0.01)
        assertEquals(42, summary.activeMinutesToday)
        assertEquals(6, summary.activeMinutes7dAvg)
        assertEquals(2450, summary.volumeKgToday)
        assertEquals(2450, summary.volumeKg7dTotal)
        assertEquals(4, summary.activeDaysLast7)
        assertEquals(4, summary.healthConnectLogsToday)
        assertEquals("2026-12-19T10:30:00Z", summary.lastHealthSyncIso)
    }

    @Test
    fun `competition standing computes 4-player 75-25 payout and chasing gap`() {
        val comp = CachedCompetitionEntity(
            id = "comp-1",
            guildId = "g1",
            guildName = "Northside",
            name = "10K Weekend Race",
            sportCategory = "RUNNING",
            metricType = "DISTANCE_KM",
            winCondition = "FIRST_TO_GOAL",
            targetValue = 10.0,
            startTime = "2026-12-18T00:00:00Z",
            endTime = "2026-12-21T12:00:00Z", // 2d left
            status = "ACTIVE",
            calculatedXpPool = 640,
            participantCount = 4,
            joined = true,
            myCurrentValue = 7.4,
            myRank = 2,
            myXpAwarded = 0,
            leaderValue = 8.6,
        )
        val detail = CompetitionDetailDto(
            id = "comp-1",
            creatorId = "maya",
            name = "10K Weekend Race",
            sportCategory = "RUNNING",
            metricType = "DISTANCE_KM",
            winCondition = "FIRST_TO_GOAL",
            targetValue = 10.0,
            startTime = "2026-12-18T00:00:00Z",
            endTime = "2026-12-21T12:00:00Z",
            status = "ACTIVE",
            calculatedXpPool = 640,
            joined = true,
            payoutBreakdown = PayoutBreakdownDto("TOP_HEAVY_75_25", 480, 160, 0),
            participants = listOf(
                CompetitionParticipantDto("maya", "maya", "Maya Chen", null, 9, 8.6, 1),
                CompetitionParticipantDto("noah", "noah", "Noah Skipp", null, 8, 7.4, 2),
                CompetitionParticipantDto("sam", "sam", "Sam Patel", null, 6, 5.1, 3),
                CompetitionParticipantDto("elena", "elena", "Elena Novak", null, 7, 3.8, 4),
            ),
        )

        val secondPlace = computeCompetitionStandingInsight(comp, detail, "noah", fixedNow)
        assertEquals("1.2 km behind maya", secondPlace.gapLabel)
        assertEquals("To finish", secondPlace.secondaryMetricTitle)
        assertEquals("2.6 km left", secondPlace.secondaryMetricValue)
        assertEquals("2.6 km to cross the finish line", secondPlace.headline)
        assertTrue(secondPlace.inPayoutZone)
        assertEquals(160, secondPlace.projectedXp)
        assertEquals("+160 XP (2nd · 25%)", secondPlace.payoutLabel)

        val thirdPlace = computeCompetitionStandingInsight(comp, detail, "sam", fixedNow)
        assertFalse(thirdPlace.inPayoutZone)
        assertEquals(0, thirdPlace.projectedXp)
        assertEquals("2.3 km to #2", thirdPlace.payoutLabel)
    }

    @Test
    fun `progressive daily pushups shows todays quota and custom unitLabel instead of blind pace`() {
        val comp = CachedCompetitionEntity(
            id = "comp-pushups",
            guildId = "g1",
            guildName = "Iron Club",
            name = "365 Progressive Pushups",
            sportCategory = "STRENGTH",
            metricType = "REPS",
            winCondition = "DAILY_QUOTA_STREAK",
            targetValue = 66795.0,
            unitLabel = "pushups",
            startTime = "2026-12-19T00:00:00Z",
            endTime = "2027-12-19T00:00:00Z",
            status = "ACTIVE",
            calculatedXpPool = 1200,
            participantCount = 2,
            joined = true,
            myCurrentValue = 0.0,
            myRank = 1,
            myXpAwarded = 0,
            leaderValue = 0.0,
        )
        val detail = CompetitionDetailDto(
            id = "comp-pushups",
            creatorId = "noah",
            name = "365 Progressive Pushups",
            sportCategory = "STRENGTH",
            metricType = "REPS",
            winCondition = "DAILY_QUOTA_STREAK",
            targetValue = 66795.0,
            unitLabel = "pushups",
            currentPeriod = CurrentPeriodDto(
                periodNumber = 1,
                totalPeriods = 365,
                label = "Day 1 of 365",
                target = 1.0,
                effectiveTarget = 1.0,
                myValue = 0.0,
                cumulativeTarget = 1.0,
            ),
            startTime = "2026-12-19T00:00:00Z",
            endTime = "2027-12-19T00:00:00Z",
            status = "ACTIVE",
            calculatedXpPool = 1200,
            joined = true,
            payoutBreakdown = PayoutBreakdownDto("WINNER_TAKES_ALL", 1200, 0, 0),
            participants = listOf(
                CompetitionParticipantDto("noah", "noah", "Noah Skipp", null, 8, 0.0, 1),
                CompetitionParticipantDto("maya", "maya", "Maya Chen", null, 9, 0.0, 1),
            ),
        )

        val insight = computeCompetitionStandingInsight(comp, detail, "noah", fixedNow)
        assertEquals("Today's quota", insight.secondaryMetricTitle)
        assertEquals("0 pushups / 1 pushups", insight.secondaryMetricValue)
        assertEquals("1 pushups left for Day 1 of 365", insight.headline)
        assertFalse(insight.secondaryMetricValue!!.contains("184"))
        assertFalse(insight.secondaryMetricValue!!.contains("reps/day"))

        // Extra reps never put anyone ahead; only cleared days do.
        fun gap(mine: Int, theirs: Int, myRank: Int, theirRank: Int) = computeCompetitionStandingInsight(
            comp,
            detail.copy(
                participants = listOf(
                    CompetitionParticipantDto("noah", "noah", "Noah Skipp", null, 8, 3.0, myRank, completedPeriods = mine),
                    CompetitionParticipantDto("maya", "maya", "Maya Chen", null, 9, 500.0, theirRank, completedPeriods = theirs),
                ),
            ),
            "noah",
            fixedNow,
        ).gapLabel
        assertEquals("Tied with maya", gap(2, 2, 1, 1))
        assertEquals("Lead +1 day", gap(3, 2, 1, 2))
        assertEquals("2 days behind maya", gap(1, 3, 2, 1))
    }

    @Test
    fun `goal completion over multiple days shows daily target rate`() {
        val comp = CachedCompetitionEntity(
            id = "comp-steps-goal",
            guildId = "g1",
            guildName = "Northside",
            name = "7-Day 100K Steps",
            sportCategory = "WALKING",
            metricType = "STEPS",
            winCondition = "GOAL_COMPLETION",
            targetValue = 100000.0,
            startTime = "2026-12-19T00:00:00Z",
            endTime = "2026-12-26T12:00:00Z", // 7 days left
            status = "ACTIVE",
            calculatedXpPool = 500,
            participantCount = 2,
            joined = true,
            myCurrentValue = 30000.0,
            myRank = 1,
            myXpAwarded = 0,
            leaderValue = 30000.0,
        )
        val insight = computeCompetitionStandingInsight(comp, null, "noah", fixedNow)
        assertEquals("Daily target", insight.secondaryMetricTitle)
        assertEquals("10,000 steps/day", insight.secondaryMetricValue)
    }

    @Test
    fun `competition standing uses winner-takes-all for 2-3 players`() {
        val comp = CachedCompetitionEntity(
            id = "comp-2",
            guildId = "g1",
            guildName = "Northside",
            name = "100K Sprint",
            sportCategory = "WALKING",
            metricType = "STEPS",
            winCondition = "FIRST_TO_GOAL",
            targetValue = 100000.0,
            startTime = "2026-12-18T00:00:00Z",
            endTime = "2026-12-23T12:00:00Z",
            status = "ACTIVE",
            calculatedXpPool = 400,
            participantCount = 3,
            joined = true,
            myCurrentValue = 68000.0,
            myRank = 1,
            myXpAwarded = 0,
            leaderValue = 68000.0,
        )
        val detail = CompetitionDetailDto(
            id = "comp-2",
            creatorId = "noah",
            name = "100K Sprint",
            sportCategory = "WALKING",
            metricType = "STEPS",
            winCondition = "FIRST_TO_GOAL",
            targetValue = 100000.0,
            startTime = "2026-12-18T00:00:00Z",
            endTime = "2026-12-23T12:00:00Z",
            status = "ACTIVE",
            calculatedXpPool = 400,
            joined = true,
            payoutBreakdown = PayoutBreakdownDto("WINNER_TAKES_ALL", 400, 0, 0),
            participants = listOf(
                CompetitionParticipantDto("noah", "noah", "Noah", null, 8, 68000.0, 1),
                CompetitionParticipantDto("maya", "maya", "Maya", null, 9, 61500.0, 2),
                CompetitionParticipantDto("sam", "sam", "Sam", null, 6, 52000.0, 3),
            ),
        )

        val leader = computeCompetitionStandingInsight(comp, detail, "noah", fixedNow)
        assertEquals("Lead +6,500 steps", leader.gapLabel)
        assertTrue(leader.inPayoutZone)
        assertEquals(400, leader.projectedXp)
        assertEquals("+400 XP (1st · 100%)", leader.payoutLabel)

        val runnerUp = computeCompetitionStandingInsight(comp, detail, "maya", fixedNow)
        assertFalse(runnerUp.inPayoutZone)
        assertEquals("6,500 steps to #1", runnerUp.payoutLabel)
    }

    @Test
    fun `guild standing and countdown format cleanly`() {
        val entries = listOf(
            GuildLeaderboardEntryDto(1, "maya", "maya", "Maya Chen", null, "ADMIN", 9, 3900, 14, 1420),
            GuildLeaderboardEntryDto(2, "noah", "noah", "Noah Skipp", null, "OWNER", 8, 3420, 11, 1240),
        )
        val standing = computeGuildStandingSummary(entries, "noah", "monthly")
        assertEquals(2, standing.myRank)
        assertEquals(2, standing.totalMembers)
        assertEquals("180 XP behind maya", standing.gapLabel)

        assertEquals("2d 0h left", formatTimeRemaining("2026-12-21T12:00:00Z", fixedNow))
        assertEquals("Ended", formatTimeRemaining("2026-12-19T11:00:00Z", fixedNow))
    }

    @Test
    fun `ties share a place and no score means no place`() {
        fun entry(id: String, score: Int) = GuildLeaderboardEntryDto(9, id, id, id, null, "MEMBER", 1, 0, 0, score)
        val ranked = shareRanks(listOf(entry("a", 50), entry("b", 50), entry("c", 20), entry("d", 0)))
        assertEquals(listOf(1, 1, 3, 4), ranked.map { it.rank })
        assertEquals(listOf("1", "1", "3", "-"), ranked.map(::rankLabel))
        assertEquals("Tied with a", computeGuildStandingSummary(ranked, "b", "monthly").gapLabel)

        val none = computeGuildStandingSummary(shareRanks(listOf(entry("a", 0), entry("b", 0))), "a", "monthly")
        assertEquals(null, none.myRank)
        assertEquals("", none.gapLabel)
    }

    @Test
    fun `guild card rows stop at ten but always include my own`() {
        val entries = (1..14).map {
            GuildLeaderboardEntryDto(it, "u$it", "u$it", "User $it", null, "MEMBER", 1, 0, 0, 100 - it)
        }
        fun ranks(list: List<GuildLeaderboardEntryDto>, me: String?) = guildCardRows(list, me).map { it.rank }

        assertEquals((1..10).toList(), ranks(entries, "u3"))
        assertEquals((1..10).toList() + 13, ranks(entries, "u13"))
        assertEquals((1..10).toList(), ranks(entries, null))
        assertEquals((1..4).toList(), ranks(entries.take(4), "u4"))
    }

    @Test
    fun `disqualified participant sees DQ headline and 0 XP payout`() {
        val comp = CachedCompetitionEntity(
            id = "comp-dq",
            guildId = "g1",
            guildName = "Northside",
            name = "Step Streak",
            sportCategory = "WALKING",
            metricType = "STEPS",
            winCondition = "MOST_IN_TIMEFRAME",
            targetValue = null,
            startTime = "2026-12-15T00:00:00Z",
            endTime = "2026-12-25T00:00:00Z",
            status = "ACTIVE",
            calculatedXpPool = 500,
            participantCount = 2,
            joined = true,
            myCurrentValue = 12000.0,
            myRank = 2,
            myXpAwarded = 0,
            leaderValue = 15000.0,
        )
        val detail = CompetitionDetailDto(
            id = "comp-dq",
            creatorId = "maya",
            name = "Step Streak",
            sportCategory = "WALKING",
            metricType = "STEPS",
            winCondition = "MOST_IN_TIMEFRAME",
            rulesConfig = com.guildgain.app.core.network.dto.CompetitionRulesConfigDto(
                cadence = "NONE",
                eliminateOnMiss = true,
                maxMissedDays = 2,
                missCountMode = "CONSECUTIVE",
            ),
            startTime = "2026-12-15T00:00:00Z",
            endTime = "2026-12-25T00:00:00Z",
            status = "ACTIVE",
            calculatedXpPool = 500,
            joined = true,
            payoutBreakdown = PayoutBreakdownDto("WINNER_TAKES_ALL_100", 500, 0, 0),
            participants = listOf(
                CompetitionParticipantDto("maya", "maya", "Maya", null, 9, 15000.0, 1, missedPeriods = 0, isEliminated = false),
                CompetitionParticipantDto("noah", "noah", "Noah", null, 8, 12000.0, 2, missedPeriods = 2, isEliminated = true),
            ),
        )

        val insight = computeCompetitionStandingInsight(comp, detail, "noah", fixedNow)
        assertEquals("Disqualified — missed day limit reached", insight.headline)
        assertEquals("Disqualified · 0 XP", insight.payoutLabel)
        assertFalse(insight.inPayoutZone)
        assertEquals(0, insight.projectedXp)
        assertEquals("Status", insight.secondaryMetricTitle)
        assertEquals("Disqualified (2/2 missed)", insight.secondaryMetricValue)
    }

    @Test
    fun `daily health summary aligns calendar weekDays to Monday or Sunday`() {
        // fixedNow = 2026-12-19T12:00:00Z (Saturday)
        val mondaySummary = computeDailyHealthSummary(
            activities = listOf(
                CachedActivityEntity("1", "HEALTH_CONNECT", "STEPS", 5000.0, "2026-12-13T10:00:00Z"), // Sunday prev week
                CachedActivityEntity("2", "HEALTH_CONNECT", "STEPS", 8000.0, "2026-12-14T10:00:00Z"), // Monday this week
                CachedActivityEntity("3", "HEALTH_CONNECT", "STEPS", 6000.0, "2026-12-19T10:00:00Z"), // Saturday today
            ),
            now = fixedNow,
            zone = ZoneOffset.UTC,
            weekStartsOn = com.guildgain.app.core.prefs.WeekStartDay.MONDAY,
        )
        assertEquals(7, mondaySummary.weekDays.size)
        assertEquals("2026-12-14", mondaySummary.weekDays.first().date.toString())
        assertEquals("2026-12-20", mondaySummary.weekDays.last().date.toString())
        assertTrue(mondaySummary.weekDays.last().isFuture)
        assertTrue(mondaySummary.weekDays[5].isToday)
        assertEquals(2, mondaySummary.activeDaysThisWeek)

        val sundaySummary = computeDailyHealthSummary(
            activities = listOf(
                CachedActivityEntity("1", "HEALTH_CONNECT", "STEPS", 5000.0, "2026-12-13T10:00:00Z"), // Sunday this week
                CachedActivityEntity("2", "HEALTH_CONNECT", "STEPS", 8000.0, "2026-12-14T10:00:00Z"), // Monday this week
                CachedActivityEntity("3", "HEALTH_CONNECT", "STEPS", 6000.0, "2026-12-19T10:00:00Z"), // Saturday today
            ),
            now = fixedNow,
            zone = ZoneOffset.UTC,
            weekStartsOn = com.guildgain.app.core.prefs.WeekStartDay.SUNDAY,
        )
        assertEquals(7, sundaySummary.weekDays.size)
        assertEquals("2026-12-13", sundaySummary.weekDays.first().date.toString())
        assertEquals("2026-12-19", sundaySummary.weekDays.last().date.toString())
        assertFalse(sundaySummary.weekDays.last().isFuture)
        assertTrue(sundaySummary.weekDays.last().isToday)
        assertEquals(3, sundaySummary.activeDaysThisWeek)
    }

    @Test
    fun `consistency calendar aligns 56 cells to week start with matching headers`() {
        val today = java.time.LocalDate.of(2026, 12, 19) // Saturday
        val active = setOf(today, today.minusDays(2))

        val monHeaders = com.guildgain.app.ui.home.weekdayHeaders(com.guildgain.app.core.prefs.WeekStartDay.MONDAY)
        assertEquals(listOf("M", "T", "W", "T", "F", "S", "S"), monHeaders)
        val monCells = com.guildgain.app.ui.home.buildConsistencyCalendar(
            activeDates = active,
            today = today,
            weekStartsOn = com.guildgain.app.core.prefs.WeekStartDay.MONDAY,
            weeks = 8,
        )
        assertEquals(56, monCells.size)
        assertEquals("2026-12-20", monCells.last().key)
        assertEquals(com.guildgain.app.ui.components.PunchDotState.FUTURE, monCells.last().state)
        assertEquals(com.guildgain.app.ui.components.PunchDotState.TODAY_ACTIVE, monCells[54].state)

        val sunHeaders = com.guildgain.app.ui.home.weekdayHeaders(com.guildgain.app.core.prefs.WeekStartDay.SUNDAY)
        assertEquals(listOf("S", "M", "T", "W", "T", "F", "S"), sunHeaders)
        val sunCells = com.guildgain.app.ui.home.buildConsistencyCalendar(
            activeDates = active,
            today = today,
            weekStartsOn = com.guildgain.app.core.prefs.WeekStartDay.SUNDAY,
            weeks = 8,
        )
        assertEquals(56, sunCells.size)
        assertEquals("2026-12-19", sunCells.last().key)
        assertEquals(com.guildgain.app.ui.components.PunchDotState.TODAY_ACTIVE, sunCells.last().state)
    }

    @Test
    fun `formatMetricValue converts distance and weight for Imperial while preserving custom units`() {
        assertEquals(
            "10.0 km",
            com.guildgain.app.ui.components.formatMetricValue(10.0, "DISTANCE_KM", null, com.guildgain.app.core.prefs.UnitSystem.METRIC),
        )
        assertEquals(
            "6.2 mi",
            com.guildgain.app.ui.components.formatMetricValue(10.0, "DISTANCE_KM", null, com.guildgain.app.core.prefs.UnitSystem.IMPERIAL),
        )
        assertEquals(
            "220 lb",
            com.guildgain.app.ui.components.formatMetricValue(100.0, "VOLUME_KG", null, com.guildgain.app.core.prefs.UnitSystem.IMPERIAL),
        )
        assertEquals(
            "50 pushups",
            com.guildgain.app.ui.components.formatMetricValue(50.0, "REPS", "pushups", com.guildgain.app.core.prefs.UnitSystem.IMPERIAL),
        )
    }

    @Test
    fun `today against the seven day average`() {
        assertEquals(100, deltaVsWeek(listOf(10.0, 10.0, 10.0, 10.0, 10.0, 0.0, 20.0)))
        assertEquals(null, deltaVsWeek(listOf(7.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)))
        assertEquals(-50, deltaVsWeek(listOf(13.0, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0)))
        assertEquals(null, deltaVsWeek(List(7) { 0.0 }))
        assertEquals(null, deltaVsWeek(emptyList()))
    }

    @Test
    fun `active days wording`() {
        assertEquals("1 active day", activeDaysLabel(1))
        assertEquals("0 active days", activeDaysLabel(0))
        assertEquals("4 active days", activeDaysLabel(4))
    }
}
