package com.guildgain.app

import com.guildgain.app.ui.components.challengeDayText
import com.guildgain.app.ui.components.challengeZone
import com.guildgain.app.ui.components.searchZones
import com.guildgain.app.ui.components.zoneLabel
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

class DayStartTest {
    private val winter = Instant.parse("2027-01-01T12:00:00Z")
    private val clock = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
    private val berlin = ZoneId.of("Europe/Berlin")

    private fun text(zone: ZoneId, viewer: String, now: Instant = winter) =
        challengeDayText(zone, ZoneId.of(viewer), now, clock)

    @Test
    fun viewerInAnotherZoneSeesTheirOwnClock() {
        assertEquals("Days start at 6:00 PM your time · runs on Berlin (GMT+1)", text(berlin, "America/New_York"))
        assertEquals("Days start at 4:30 AM your time · runs on Berlin (GMT+1)", text(berlin, "Asia/Kolkata"))
    }

    @Test
    fun sameClockStillNamesTheZone() {
        assertEquals("Days start at midnight your time · runs on Berlin (GMT+1)", text(berlin, "Europe/Berlin"))
        assertEquals("Days start at midnight your time · runs on Berlin (GMT+1)", text(berlin, "Europe/Paris"))
    }

    @Test
    fun germanChallengeSeenFromColombia() {
        val now = Instant.parse("2027-01-01T00:42:00Z")
        assertEquals("Days start at 6:00 PM your time · runs on Berlin (GMT+1)", text(berlin, "America/Bogota", now))
    }

    @Test
    fun searchFindsCitiesAndPutsThePhoneFirst() {
        val bogota = ZoneId.of("America/Bogota")
        assertEquals(bogota, searchZones("", bogota, winter).first())
        assertEquals(listOf(berlin), searchZones("berlin", bogota, winter))
        assertEquals(listOf(ZoneId.of("America/New_York")), searchZones("new york", bogota, winter))
    }

    @Test
    fun daylightSavingMovesTheStart() {
        val summer = Instant.parse("2027-07-01T12:00:00Z")
        assertEquals("Days start at 1:00 AM your time · runs on UTC", text(ZoneOffset.UTC, "Europe/Berlin"))
        assertEquals("Days start at 2:00 AM your time · runs on UTC", text(ZoneOffset.UTC, "Europe/Berlin", summer))
    }

    @Test
    fun unknownZoneFallsBackToUtcLikeTheServer() {
        assertEquals(ZoneOffset.UTC, challengeZone(null))
        assertEquals(ZoneOffset.UTC, challengeZone("Nowhere/Town"))
    }

    @Test
    fun labelsShowPartHoursAndCityNames() {
        assertEquals("Kolkata (GMT+5:30)", zoneLabel(ZoneId.of("Asia/Kolkata"), winter))
        assertEquals("New York (GMT-5)", zoneLabel(ZoneId.of("America/New_York"), winter))
        assertEquals("London (GMT)", zoneLabel(ZoneId.of("Europe/London"), winter))
        assertEquals("UTC", zoneLabel(ZoneId.of("UTC"), winter))
    }
}
