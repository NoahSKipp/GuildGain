package com.guildgain.app.ui.components

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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

/** Zones whose city, region or offset matches [query], the phone's own first. */
fun searchZones(query: String, own: ZoneId, now: Instant): List<ZoneId> {
    val words = query.trim().lowercase(Locale.US).split(' ').filter { it.isNotEmpty() }
    return ZoneId.getAvailableZoneIds()
        .filter { it == "UTC" || ('/' in it && !it.startsWith("Etc/") && !it.startsWith("SystemV/") && !it.startsWith("US/")) }
        .map(ZoneId::of)
        .filter { zone ->
            val text = "${zone.id.replace('_', ' ').replace('/', ' ')} ${zoneLabel(zone, now)}".lowercase(Locale.US)
            words.all { it in text }
        }
        .sortedWith(compareBy({ it.id != own.id }, { zoneLabel(it, now) }, { it.id }))
}

@Composable
fun rememberClock(): DateTimeFormatter {
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    return remember(is24Hour) { DateTimeFormatter.ofPattern(if (is24Hour) "HH:mm" else "h:mm a", Locale.US) }
}

@Composable
fun ChallengeDayNote(timezone: String?, modifier: Modifier = Modifier, onChange: ((String) -> Unit)? = null) {
    val zone = challengeZone(timezone)
    DayNote(
        text = challengeDayText(zone, ZoneId.systemDefault(), Instant.now(), rememberClock()),
        zone = zone,
        modifier = modifier,
        onChange = onChange,
    )
}

/** A line about when days start, with a button to pick another timezone when [onChange] is given. */
@Composable
fun DayNote(text: String, zone: ZoneId, modifier: Modifier = Modifier, onChange: ((String) -> Unit)? = null) {
    var picking by remember { mutableStateOf(false) }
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
        if (onChange != null) {
            TextButton(onClick = { picking = true }) { Text("Change") }
        }
    }
    if (picking && onChange != null) {
        TimezoneDialog(
            selected = zone,
            onPick = {
                picking = false
                if (it != zone) onChange(it.id)
            },
            onDismiss = { picking = false },
        )
    }
}

@Composable
private fun TimezoneDialog(selected: ZoneId, onPick: (ZoneId) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val now = remember { Instant.now() }
    val own = remember { ZoneId.systemDefault() }
    val zones = remember(query) { searchZones(query, own, now) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Challenge timezone") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Each day starts at midnight there, for everyone. Days already logged are recounted.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search city") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(modifier = Modifier.fillMaxWidth().height(260.dp)) {
                    items(zones, key = { it.id }) { zone ->
                        Text(
                            text = zoneLabel(zone, now) + if (zone.id == own.id) " · your phone" else "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (zone.id == selected.id) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(zone) }
                                .padding(vertical = 12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
