package com.guildgain.app

import com.guildgain.app.ui.profile.xpLine
import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileTextTest {
    @Test
    fun `xp line`() {
        assertEquals("240 of 500 XP", xpLine(240, 500))
        assertEquals("1,105 of 2,000 XP", xpLine(1105, 2000))
    }
}
