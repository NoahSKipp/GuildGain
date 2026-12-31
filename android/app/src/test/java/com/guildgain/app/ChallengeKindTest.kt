package com.guildgain.app

import com.guildgain.app.ui.feed.ChallengeKind
import com.guildgain.app.ui.feed.challengeKind
import org.junit.Assert.assertEquals
import org.junit.Test

class ChallengeKindTest {
    @Test
    fun `the name picks the kind first`() {
        assertEquals(ChallengeKind.PUSHUP, challengeKind("100 Push-ups a day", null, "REPS"))
        assertEquals(ChallengeKind.PUSHUP, challengeKind("pushup war", null, "REPS"))
        assertEquals(ChallengeKind.PULLUP, challengeKind("Pull up ladder", null, "REPS"))
        assertEquals(ChallengeKind.SQUAT, challengeKind("Squat month", null, "REPS"))
        assertEquals(ChallengeKind.SWIM, challengeKind("Lake swim", null, "DISTANCE_KM"))
        assertEquals(ChallengeKind.SWIM, challengeKind("Pool laps", "laps", "REPS"))
        assertEquals(ChallengeKind.CYCLE, challengeKind("Bike to work", null, "DISTANCE_KM"))
        assertEquals(ChallengeKind.WALK, challengeKind("Lunch walks", null, "DISTANCE_KM"))
        assertEquals(ChallengeKind.STRETCH, challengeKind("Plank hold", null, "DURATION_SECONDS"))
    }

    @Test
    fun `the unit label counts too`() {
        assertEquals(ChallengeKind.PUSHUP, challengeKind("December grind", "pushups", "REPS"))
    }

    @Test
    fun `otherwise the metric decides`() {
        assertEquals(ChallengeKind.RUN, challengeKind("challenge 1", null, "DISTANCE_KM"))
        assertEquals(ChallengeKind.WALK, challengeKind("challenge 1", null, "STEPS"))
        assertEquals(ChallengeKind.STRENGTH, challengeKind("challenge 1", null, "VOLUME_KG"))
        assertEquals(ChallengeKind.STRENGTH, challengeKind("challenge 1", null, "REPS"))
        assertEquals(ChallengeKind.TIME, challengeKind("challenge 1", null, "ACTIVE_MINUTES"))
        assertEquals(ChallengeKind.BURN, challengeKind("challenge 1", null, "CALORIES_KCAL"))
        assertEquals(ChallengeKind.OTHER, challengeKind("challenge 1", null, "CUSTOM_POINTS"))
        assertEquals(ChallengeKind.OTHER, challengeKind("challenge 1", null, null))
    }

    @Test
    fun `a word inside another word does not count`() {
        assertEquals(ChallengeKind.STRENGTH, challengeKind("Brunch crew", null, "REPS"))
    }

    @Test
    fun `the chosen sport beats the metric but not the name`() {
        assertEquals(ChallengeKind.SWIM, challengeKind("Morning laps", null, "DISTANCE_KM", "SWIMMING"))
        assertEquals(ChallengeKind.CYCLE, challengeKind("Big month", null, "DISTANCE_KM", "CYCLING"))
        assertEquals(ChallengeKind.WALK, challengeKind("Big month", null, "DISTANCE_KM", "WALKING"))
        assertEquals(ChallengeKind.STRENGTH, challengeKind("Big month", null, "ACTIVE_MINUTES", "STRENGTH"))
        assertEquals(ChallengeKind.PUSHUP, challengeKind("Push-up war", null, "REPS", "SWIMMING"))
        // Running is the form's default, so it says nothing on its own.
        assertEquals(ChallengeKind.BURN, challengeKind("Big month", null, "CALORIES_KCAL", "RUNNING"))
    }
}
