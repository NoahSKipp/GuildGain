package com.guildgain.app.ui.components

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The zone a challenge counts its days in. The server falls back to UTC, so this does too. */
fun challengeZone(id: String?): ZoneId =
    id?.takeIf { it.isNotBlank() }?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneOffset.UTC

/** "Berlin (GMT+1)", or just "UTC". The offset is the one in force at [now]. */
fun zoneLabel(zone: ZoneId, now: Instant): String {
    if (zone == ZoneOffset.UTC || zone.id in setOf("UTC", "Etc/UTC", "GMT", "Etc/GMT")) return "UTC"
    val seconds = zone.rules.getOffset(now).totalSeconds
    val minutes = Math.abs(seconds) / 60
    val offset = buildString {
        append("GMT")
        if (minutes != 0) {
            append(if (seconds < 0) '-' else '+').append(minutes / 60)
            if (minutes % 60 != 0) append(":%02d".format(Locale.US, minutes % 60))
        }
    }
    if ('/' !in zone.id || zone.id.startsWith("Etc/")) return offset
    return "${zone.id.substringAfterLast('/').replace('_', ' ')} ($offset)"
}

/** When the next day begins in [zone], as the clock will read on a phone in [viewer]. */
fun nextDayStart(zone: ZoneId, viewer: ZoneId, now: Instant): ZonedDateTime =
    now.atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).withZoneSameInstant(viewer)

/** One line on when a challenge's days turn over for this viewer. */
fun challengeDayText(zone: ZoneId, viewer: ZoneId, now: Instant, clock: DateTimeFormatter): String {
    val start = nextDayStart(zone, viewer, now)
    val sameDay = start.toInstant() == nextDayStart(viewer, viewer, now).toInstant()
    val time = if (sameDay) "midnight" else start.format(clock)
    return "Days start at $time your time · runs on ${zoneLabel(zone, now)}"
}

/** Whether a new challenge gives each player their own days; mirrors the server. */
fun usesPersonalDays(winCondition: String, durationHours: Int): Boolean =
    winCondition != "FIRST_TO_GOAL" && durationHours >= 24

fun challengeNote(personal: Boolean, zone: ZoneId, viewer: ZoneId, now: Instant, clock: DateTimeFormatter): String =
    if (personal) "Days follow each player's own phone." else challengeDayText(zone, viewer, now, clock)

@Composable
fun rememberClock(): DateTimeFormatter {
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    return remember(is24Hour) { DateTimeFormatter.ofPattern(if (is24Hour) "HH:mm" else "h:mm a", Locale.US) }
}

@Composable
fun ChallengeDayNote(timezone: String?, personal: Boolean, modifier: Modifier = Modifier) {
    DayNote(
        text = challengeNote(personal, challengeZone(timezone), ZoneId.systemDefault(), Instant.now(), rememberClock()),
        modifier = modifier,
    )
}

/** A line about when days start. */
@Composable
fun DayNote(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.Schedule,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
}
