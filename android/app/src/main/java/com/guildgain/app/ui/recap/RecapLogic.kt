package com.guildgain.app.ui.recap

import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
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

/** Which line under the timeline each time goes on, so that none overlaps. [lefts] are in time order. */
fun labelRows(lefts: List<Float>, width: Float): List<Int> {
    val ends = mutableListOf<Float>()
    return lefts.map { left ->
        val free = ends.indexOfFirst { left >= it }
        val row = if (free >= 0) free else ends.size.also { ends.add(0f) }
        ends[row] = left + width
        row
    }
}

/** Returns once [rise] reaches 1, the card's resting place. */
suspend fun awaitRisen(rise: () -> Float) {
    snapshotFlow(rise).first { it >= 1f }
}
