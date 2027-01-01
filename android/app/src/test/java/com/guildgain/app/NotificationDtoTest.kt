package com.guildgain.app

import com.guildgain.app.core.network.dto.NotificationDto
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationDtoTest {

    private fun parse(data: String) = Json.decodeFromString<NotificationDto>(
        """{"id":"n","type":"POST_LIKE","title":"New like","body":"Alex liked your post",
           "createdAt":"2026-12-31T10:00:00.000Z"$data}""",
    )

    @Test
    fun `a like or comment points at its post`() {
        assertEquals("p1", parse(""","data":{"postId":"p1","actorId":"a"}""").postId)
    }

    @Test
    fun `other notifications point nowhere`() {
        assertNull(parse("").postId)
        assertNull(parse(""","data":null""").postId)
        assertNull(parse(""","data":{}""").postId)
        assertNull(parse(""","data":{"postId":5,"amount":2}""").postId)
    }

    @Test
    fun `a stake or tiebreaker points at its challenge`() {
        val parsed = parse(""","data":{"competitionId":"c1"}""")
        assertEquals("c1", parsed.copy(type = "TIEBREAKER").competitionId)
        assertEquals("c1", parsed.copy(type = "STAKE_WON").competitionId)
        assertNull(parsed.competitionId)
    }

    @Test
    fun `a roast points at its guild`() {
        val data = ""","data":{"guildId":"g1","localDate":"2026-12-30"}"""
        val roast = parse(data).copy(type = "ROAST")
        assertEquals("g1", roast.recapGuildId)
        assertEquals("2026-12-30", roast.recapDate)
        assertNull(parse(data).recapDate)
        assertNull(parse(data).recapGuildId)
    }
}
