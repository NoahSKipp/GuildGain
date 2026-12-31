package com.guildgain.app.ui.recap

import com.guildgain.app.core.network.dto.DayWindowDto
import com.guildgain.app.core.network.dto.RecapDto
import com.guildgain.app.ui.feed.dayWindow
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The local day before the one [now] falls in, which may last 23 or 25 hours. */
fun yesterdayWindow(now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): DayWindowDto =
    dayWindow(now.atZone(zone).minusDays(1).toInstant(), zone)

/** The day a roast was about, if it is over for this viewer; otherwise yesterday. */
fun recapWindow(date: String?, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): DayWindowDto {
    val day = date?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        ?.takeIf { it < now.atZone(zone).toLocalDate() }
        ?: return yesterdayWindow(now, zone)
    return dayWindow(day.atTime(12, 0).atZone(zone).toInstant(), zone)
}

/** The pop-up appears on the first open of a day. */
fun shouldShowRecap(enabled: Boolean, lastShownDate: String?, today: String): Boolean =
    enabled && lastShownDate != today

fun worthShowing(recaps: List<RecapDto>): List<RecapDto> =
    recaps.filter { !it.hidden && it.challenges.isNotEmpty() }

private const val TIMELINE_START_HOUR = 6f
private const val TIMELINE_HOURS = 16f

/** Where a session sits on the 6am to 10pm line, from 0 to 1. */
fun timelinePosition(recordedAt: String, window: DayWindowDto): Float {
    val hours = Duration.between(Instant.parse(window.dayStart), Instant.parse(recordedAt)).toMinutes() / 60f
    return ((hours - TIMELINE_START_HOUR) / TIMELINE_HOURS).coerceIn(0f, 1f)
}

/** One line per person: how it went, at most one tag, then when. */
fun recapLine(status: String, tags: List<String>, times: List<String>): String {
    val sets = when (times.size) {
        0 -> null
        1 -> times.single()
        else -> "${times.size} sets, last ${times.last()}"
    }
    return listOfNotNull(status, tags.firstOrNull(), sets).joinToString(" · ")
}
