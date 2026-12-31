package com.guildgain.app

import com.guildgain.app.ui.guilds.guildLine
import org.junit.Assert.assertEquals
import org.junit.Test

class GuildTextTest {
    @Test
    fun `guild line`() {
        assertEquals("8 members · 2 challenges", guildLine(8, 2))
        assertEquals("5 members · 1 challenge", guildLine(5, 1))
        assertEquals("1 member", guildLine(1, 0))
    }
}
