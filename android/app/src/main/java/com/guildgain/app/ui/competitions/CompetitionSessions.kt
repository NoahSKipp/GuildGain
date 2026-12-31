package com.guildgain.app.ui.competitions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.guildgain.app.core.network.dto.ActivityLogDto
import com.guildgain.app.ui.components.TitledSection
import com.guildgain.app.ui.components.formatMetricValue
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val DaysShownByDefault = 5

/**
 * Per-day breakdown of everything the user logged for a challenge: the day total, then each
 * individual session (e.g. 30 push-ups in the morning + 20 in the afternoon = 50 for the day).
 * Sessions the user logged by hand can be removed; synced ones are read-only.
 */
@Composable
fun CompetitionSessionsCard(
    sessions: List<ActivityLogDto>,
    metricType: String,
    unitLabel: String?,
    onDelete: (ActivityLogDto) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (sessions.isEmpty()) return
    val zone = remember { ZoneId.systemDefault() }
    val days = remember(sessions) {
        sessions
            .map { it to Instant.parse(it.recordedAt).atZone(zone) }
            .groupBy { it.second.toLocalDate() }
            .entries
            .sortedByDescending { it.key.toEpochDay() }
    }
    var showAll by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<ActivityLogDto?>(null) }
    val today = remember { LocalDate.now(zone) }
    val timeFormat = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }
    val dateFormat = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    val shown = if (showAll) days else days.take(DaysShownByDefault)

    TitledSection("Your sessions", modifier = modifier) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            shown.forEach { (date, entries) ->
                val total = entries.sumOf { it.first.value }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = when (date) {
                                today -> "Today"
                                today.minusDays(1) -> "Yesterday"
                                else -> dateFormat.format(date)
                            },
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = formatMetricValue(total, metricType, unitLabel),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (date == today) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                    // Oldest first inside a day so it reads morning -> evening
                    entries.sortedBy { it.second.toInstant() }.forEachIndexed { index, (log, at) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "#${index + 1} · ${timeFormat.format(at)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "+" + formatMetricValue(log.value, metricType, unitLabel),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                            )
                            if (log.source == "MANUAL") {
                                IconButton(onClick = { pendingDelete = log }) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Remove session",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (days.size > DaysShownByDefault) {
                TextButton(shape = MaterialTheme.shapes.small, onClick = { showAll = !showAll }) {
                    Text(if (showAll) "Show fewer days" else "Show all ${days.size} days")
                }
            }
        }
    }

    pendingDelete?.let { log ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Remove this session?") },
            text = {
                Text("${formatMetricValue(log.value, metricType, unitLabel)} will be taken off your total for that day.")
            },
            confirmButton = {
                TextButton(shape = MaterialTheme.shapes.small, onClick = { onDelete(log); pendingDelete = null }) { Text("Remove") }
            },
            dismissButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = { pendingDelete = null }) { Text("Cancel") } },
        )
    }
}
