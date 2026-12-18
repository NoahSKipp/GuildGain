package com.guildgain.app.core.health

import org.junit.Assert.assertEquals
import org.junit.Test

class StrengthVolumeCalculatorTest {

    @Test
    fun `calculates sets times reps times weightKg accurately`() {
        assertEquals(3200.0, StrengthVolumeCalculator.totalVolumeKg(4, 10, 80.0), 0.001)
        assertEquals(2562.5, StrengthVolumeCalculator.totalVolumeKg(5, 5, 102.5), 0.001)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects zero sets`() {
        StrengthVolumeCalculator.totalVolumeKg(0, 10, 60.0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects negative weight`() {
        StrengthVolumeCalculator.totalVolumeKg(3, 8, -10.0)
    }

    @Test
    fun `computes RPG level XP curve matching backend formula`() {
        assertEquals(100, StrengthVolumeCalculator.xpRequiredForNextLevel(1))
        assertEquals(283, StrengthVolumeCalculator.xpRequiredForNextLevel(2))
        assertEquals(520, StrengthVolumeCalculator.xpRequiredForNextLevel(3))
    }
}
