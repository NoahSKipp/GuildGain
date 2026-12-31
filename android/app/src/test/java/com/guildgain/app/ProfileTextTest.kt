package com.guildgain.app

import com.guildgain.app.ui.profile.levelLine
import com.guildgain.app.ui.profile.recentLogs
import com.guildgain.app.ui.profile.xpLine
import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileTextTest {
    @Test
    fun `xp line`() {
        assertEquals("240 of 500 XP", xpLine(240, 500))
        assertEquals("1,105 of 2,000 XP", xpLine(1105, 2000))
    }

    @Test
    fun `recent logs skip workout counts before taking three`() {
        val types = listOf("WORKOUT_COUNT", "STEPS", "WORKOUT_COUNT", "DISTANCE_KM", "ACTIVE_MINUTES", "STEPS")
        assertEquals(listOf("STEPS", "DISTANCE_KM", "ACTIVE_MINUTES"), recentLogs(types) { it })
    }

    @Test
    fun `level line for the Today header`() {
        assertEquals("Level 3 · 1,040 of 2,000 XP", levelLine(3, 1040, 2000))
    }
}
