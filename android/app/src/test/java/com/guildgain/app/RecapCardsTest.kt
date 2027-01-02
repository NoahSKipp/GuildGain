package com.guildgain.app

import com.guildgain.app.core.network.dto.DayWindowDto
import com.guildgain.app.core.network.dto.FeedGoalDto
import com.guildgain.app.core.network.dto.PersonDto
import com.guildgain.app.core.network.dto.RecapChallengeDto
import com.guildgain.app.core.network.dto.RecapMemberDto
import com.guildgain.app.core.network.dto.RecapSessionDto
import com.guildgain.app.core.network.dto.RoastDto
import com.guildgain.app.ui.recap.RecapStamp
import com.guildgain.app.ui.recap.recapSections
import com.guildgain.app.ui.recap.totalAt
import org.junit.Assert.assertEquals
import org.junit.Test

class RecapCardsTest {

    private val window = DayWindowDto("2026-12-30", "2026-12-30T00:00:00Z", "2026-12-31T00:00:00Z")

    private fun at(time: String, value: Double) = RecapSessionDto(value, "2026-12-30T$time:00Z")

    private fun member(
        name: String,
        vararg sets: RecapSessionDto,
        status: String? = null,
        tags: List<String> = emptyList(),
        roasts: List<RoastDto> = emptyList(),
    ): RecapMemberDto {
        val total = sets.sumOf { it.value }
        val worked = status ?: if (sets.isEmpty()) "NONE" else if (total >= 100) "DONE" else "SHORT"
        return RecapMemberDto(PersonDto(name, name, name), worked, total, sets.toList(), tags, roasts)
    }

    private fun challenge(vararg members: RecapMemberDto, id: String = "c", goal: Double? = 100.0) =
        RecapChallengeDto(
            id = id,
            name = "Push-up century",
            goal = goal?.let { FeedGoalDto(it, "DAY") },
            members = members.toList(),
        )

    private fun entries(vararg members: RecapMemberDto, goal: Double? = 100.0) =
        recapSections(listOf(challenge(*members, goal = goal)), window).single().entries

    private fun phrase(member: RecapMemberDto) = entries(member).single().phrase

    @Test
    fun `finishers come first in the order they finished, then short, then nothing`() {
        val shown = entries(
            member("none"),
            member("late", at("10:00", 50.0), at("21:40", 50.0)),
            member("little", at("13:00", 30.0)),
            member("early", at("07:10", 40.0), at("18:20", 60.0)),
            member("more", at("13:00", 70.0)),
        )
        assertEquals(listOf("early", "late", "more", "little", "none"), shown.map { it.member.user.id })
        assertEquals(listOf(1, 2, null, null, null), shown.map { it.rank })
        assertEquals(
            listOf(RecapStamp.WELL_DONE, RecapStamp.WELL_DONE, RecapStamp.NOT_DONE, RecapStamp.NOT_DONE, RecapStamp.NO_SHOW),
            shown.map { it.stamp },
        )
    }

    @Test
    fun `each card gets the first phrase that fits`() {
        assertEquals("Never showed up", phrase(member("a")))
        assertEquals("So close", phrase(member("a", at("12:00", 80.0))))
        assertEquals("Halfway hero", phrase(member("a", at("12:00", 40.0))))
        assertEquals("Barely warmed up", phrase(member("a", at("12:00", 39.0))))
        assertEquals("Cutting it close", phrase(member("a", at("21:30", 200.0), tags = listOf("CUTTING_IT_CLOSE"))))
        assertEquals("Overachiever", phrase(member("a", at("08:00", 150.0), tags = listOf("ONE_GO"))))
        assertEquals("Done in one go", phrase(member("a", at("08:00", 100.0), tags = listOf("FIRST_IN", "ONE_GO"))))
        assertEquals("Early bird", phrase(member("a", at("07:00", 50.0), at("08:59", 50.0), tags = listOf("FIRST_IN"))))
        assertEquals("First in", phrase(member("a", at("07:00", 50.0), at("12:00", 50.0), tags = listOf("FIRST_IN"))))
        assertEquals("Got it done", phrase(member("a", at("10:00", 50.0), at("12:00", 50.0))))
    }

    @Test
    fun `without a daily goal only phrases that need no goal are used`() {
        val shown = entries(member("a", at("07:00", 5.0), status = "DONE"), goal = null)
        assertEquals("Got it done", shown.single().phrase)
    }

    @Test
    fun `someone who never showed up appears once, with their roasts`() {
        val roast = RoastDto("r", PersonDto("b", "b", "b"), "Zero reps.", "now")
        val idle = member("idle", roasts = listOf(roast))
        val worker = member("worker", at("12:00", 100.0))
        val sections = recapSections(listOf(challenge(idle, worker), challenge(idle, id = "d")), window)

        assertEquals(listOf("c"), sections.map { it.challenge.id })
        assertEquals(listOf(roast), sections[0].entries.last().roasts)
    }

    @Test
    fun `roasts are listed only on a person's first missed card`() {
        val roast = RoastDto("r", PersonDto("b", "b", "b"), "Zero reps.", "now")
        val short = member("a", at("12:00", 10.0), roasts = listOf(roast))
        val sections = recapSections(listOf(challenge(short), challenge(short, id = "d")), window)

        assertEquals(listOf(listOf(roast), emptyList()), sections.map { it.entries.single().roasts })
    }

    @Test
    fun `the replay adds each set when its time comes, untimed totals from the start`() {
        val member = member("a", RecapSessionDto(20.0), at("05:00", 10.0), at("14:00", 30.0), at("23:00", 40.0))
        assertEquals(30.0, totalAt(member, window, 0f), 0.001)
        assertEquals(60.0, totalAt(member, window, 0.5f), 0.001)
        assertEquals(100.0, totalAt(member, window, 1f), 0.001)
    }

    @Test
    fun `someone whose day is open is still going, not a no-show`() {
        val waiting = RecapMemberDto(PersonDto("w", "W", "w"), "NONE", stillGoing = true)
        val missed = RecapMemberDto(PersonDto("m", "M", "m"), "SHORT", 3.0)
        val entries = recapSections(
            listOf(RecapChallengeDto("c", "Push-up Ladder", members = listOf(missed, waiting))), window,
        ).single().entries
        assertEquals(listOf("w", "m"), entries.map { it.member.user.id })
        assertEquals(RecapStamp.STILL_GOING, entries.first().stamp)
    }
}
