package com.guildgain.app

import com.guildgain.app.core.network.dto.CompetitionSummaryDto
import com.guildgain.app.core.network.dto.TiebreakerDto
import com.guildgain.app.core.network.dto.TiebreakerRuleDto
import com.guildgain.app.ui.competitions.TiebreakerFormInput
import com.guildgain.app.ui.competitions.TiebreakerKind
import com.guildgain.app.ui.competitions.buildTiebreakerRule
import com.guildgain.app.ui.competitions.isInTiebreaker
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TiebreakerFormTest {
    private val form = TiebreakerFormInput(exercise = " pushups ")

    @Test
    fun `each kind sends only what it needs`() {
        assertEquals(TiebreakerRuleDto("MOST", "REPS", "pushups", days = 1), buildTiebreakerRule(form))
        assertEquals(
            TiebreakerRuleDto("MOST", "STEPS", days = 2, weekend = true),
            buildTiebreakerRule(form.copy(metricType = "STEPS", weekend = true, daysText = "")),
        )
        assertEquals(
            TiebreakerRuleDto("FIRST_TO", "REPS", "pushups", days = 14, target = 500.0),
            buildTiebreakerRule(form.copy(kind = TiebreakerKind.FIRST_TO, targetText = "500", daysText = "14")),
        )
        assertEquals(
            TiebreakerRuleDto("SUDDEN_DEATH", "REPS", "pushups", target = 20.0, step = 2.5),
            buildTiebreakerRule(form.copy(kind = TiebreakerKind.SUDDEN_DEATH, targetText = "20", stepText = "2,5", daysText = "")),
        )
        assertEquals(
            TiebreakerRuleDto("CUSTOM", days = 3, text = "Coin flip"),
            buildTiebreakerRule(form.copy(kind = TiebreakerKind.CUSTOM, text = " Coin flip ", daysText = "3")),
        )
    }

    @Test
    fun `nothing is sent while something is missing or out of range`() {
        assertNull(buildTiebreakerRule(form.copy(daysText = "0")))
        assertNull(buildTiebreakerRule(form.copy(daysText = "8")))
        assertNull(buildTiebreakerRule(form.copy(kind = TiebreakerKind.FIRST_TO)))
        assertNull(buildTiebreakerRule(form.copy(kind = TiebreakerKind.LONGEST, metricType = "STEPS")))
        assertNull(buildTiebreakerRule(form.copy(kind = TiebreakerKind.CUSTOM, text = "x")))
    }

    @Test
    fun `reads what the server sends`() {
        val parsed = Json { ignoreUnknownKeys = true }.decodeFromString<TiebreakerDto>(
            """{"phase":"VOTE","round":2,"maxRounds":3,"deadline":"2027-01-02T00:00:00.000Z","playerIds":["a","b"],
               "isPlayer":true,"needed":2,"answeredIds":["a"],"myChoices":[],"chosen":null,"metricType":null,
               "exercise":null,"playStart":null,"playEnd":null,"todayTarget":null,"standings":[],"outcome":null,
               "winnerIds":[],"options":[{"id":"o","userId":null,"label":"Split","active":false,"votes":1}]}""",
        )
        assertEquals(1, parsed.options.single().votes)
        assertFalse(parsed.options.single().active)
    }

    @Test
    fun `a challenge counts as running until its tie is decided`() {
        val c = CompetitionSummaryDto(
            id = "c", creatorId = "u", name = "n", sportCategory = "STRENGTH", metricType = "REPS",
            winCondition = "DAILY_QUOTA_STREAK", startTime = "", endTime = "", status = "COMPLETED",
        )
        assertFalse(isInTiebreaker(c))
        assertTrue(isInTiebreaker(c.copy(tiebreakerPhase = "JUDGE")))
        assertFalse(isInTiebreaker(c.copy(tiebreakerPhase = "DONE")))
    }
}
