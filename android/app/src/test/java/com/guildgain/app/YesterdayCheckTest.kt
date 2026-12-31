package com.guildgain.app

import com.guildgain.app.core.network.dto.DayWindowDto
import com.guildgain.app.core.network.dto.FeedGoalDto
import com.guildgain.app.core.network.dto.PersonDto
import com.guildgain.app.core.network.dto.RecapChallengeDto
import com.guildgain.app.core.network.dto.RecapDto
import com.guildgain.app.core.network.dto.RecapGuildDto
import com.guildgain.app.core.network.dto.RecapMemberDto
import com.guildgain.app.core.prefs.UnitSystem
import com.guildgain.app.ui.recap.CheckEntry
import com.guildgain.app.ui.recap.DueItem
import com.guildgain.app.ui.recap.defaultEntry
import com.guildgain.app.ui.recap.dueItems
import com.guildgain.app.ui.recap.logRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalTime
import java.time.ZoneOffset

class YesterdayCheckTest {

    private val window = DayWindowDto("2026-12-30", "2026-12-30T00:00:00Z", "2026-12-31T00:00:00Z")
    private val me = PersonDto("me", "Alex", "alex")

    private fun challenge(
        id: String,
        metric: String = "REPS",
        goal: Double? = 100.0,
        status: String = "SHORT",
        total: Double = 60.0,
        period: String = "DAY",
        unit: String? = null,
    ) = RecapChallengeDto(
        id, id, unitLabel = unit, metricType = metric,
        goal = goal?.let { FeedGoalDto(it, period) },
        members = listOf(RecapMemberDto(me, status, total)),
    )

    private fun recap(vararg challenges: RecapChallengeDto) =
        RecapDto("2026-12-30", RecapGuildDto("g", "g"), challenges = challenges.toList())

    @Test
    fun `lists my unfinished and untouched daily challenges only`() {
        val items = dueItems(
            listOf(
                recap(
                    challenge("short"),
                    challenge("untouched", status = "NONE", total = 0.0),
                    challenge("done", status = "DONE", total = 100.0),
                    challenge("weekly", period = "WEEK"),
                    challenge("points", metric = "CUSTOM_POINTS"),
                ),
            ),
            "me",
        )
        assertEquals(listOf("short", "untouched"), items.map { it.challenge.id })
        assertEquals(emptyList<DueItem>(), dueItems(listOf(recap(challenge("short"))), "other"))
    }

    private fun request(item: DueItem, entry: CheckEntry, units: UnitSystem = UnitSystem.METRIC) =
        logRequest(item, entry, window, units, ZoneOffset.UTC)

    @Test
    fun `reps start at what is left and are dated that evening`() {
        val item = DueItem(challenge("c"), 60.0)
        val entry = defaultEntry(item, UnitSystem.METRIC)
        assertEquals("1", entry.sets)
        assertEquals("40", entry.reps)

        val sent = request(item, entry.copy(sets = "2", reps = "20", time = LocalTime.of(7, 30)))!!
        assertEquals(40.0, sent.value!!, 0.0)
        assertEquals(2, sent.sets)
        assertEquals(20, sent.reps)
        assertEquals("c", sent.competitionId)
        assertEquals("2026-12-30T07:30:00Z", sent.recordedAt)
    }

    @Test
    fun `miles are sent as kilometres`() {
        val item = DueItem(challenge("run", "DISTANCE_KM", goal = 5.0, status = "NONE", total = 0.0), 0.0)
        val entry = defaultEntry(item, UnitSystem.IMPERIAL)
        assertEquals("3.11", entry.amount)
        assertEquals(5.0, request(item, entry, UnitSystem.IMPERIAL)!!.value!!, 0.01)
    }

    @Test
    fun `lifting needs sets, reps and weight`() {
        val item = DueItem(challenge("lift", "VOLUME_KG", goal = 1000.0), 0.0)
        assertNull(request(item, defaultEntry(item, UnitSystem.METRIC)))
        val sent = request(item, CheckEntry(sets = "5", reps = "5", weight = "40"))!!
        assertEquals(40.0, sent.weightKg!!, 0.0)
        assertNull(sent.exerciseName)
    }

    @Test
    fun `empty or impossible numbers are not sent`() {
        val item = DueItem(challenge("c"), 60.0)
        assertNull(request(item, CheckEntry(sets = "1", reps = "")))
        assertNull(request(item, CheckEntry(sets = "1", reps = "501")))
        assertNull(request(DueItem(challenge("s", "STEPS"), 0.0), CheckEntry(amount = "0")))
    }
}
