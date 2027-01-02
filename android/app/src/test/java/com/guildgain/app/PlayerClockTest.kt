package com.guildgain.app

import com.guildgain.app.core.network.dto.RecapMemberDto
import com.guildgain.app.ui.components.playerClockText
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

class PlayerClockTest {
    private val clock = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

    @Test
    fun `their time and offset`() {
        val now = Instant.parse("2027-01-05T01:40:00Z")
        assertEquals("8:40 PM their time (GMT-5)", playerClockText(-300, now, clock))
        assertEquals("7:10 AM their time (GMT+5:30)", playerClockText(330, now, clock))
        assertEquals("1:40 AM their time (GMT)", playerClockText(0, now, clock))
    }

    @Test
    fun `a recap from an older server still parses`() {
        val member = Json.decodeFromString<RecapMemberDto>(
            """{"user":{"id":"u","username":"ben","displayName":"Ben"},"status":"NONE"}""",
        )
        assertEquals(false, member.stillGoing)
        assertNull(member.canRoast)
        assertNull(member.dayEndsAt)
    }
}
