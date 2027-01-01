package com.guildgain.app.ui.competitions

import com.guildgain.app.core.network.dto.CompetitionSummaryDto
import com.guildgain.app.core.prefs.UnitSystem
import com.guildgain.app.ui.components.formatMetricValue
import com.guildgain.app.ui.home.ordinal
import com.guildgain.app.ui.home.ringFraction
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** What one row on Compete says. [trailing] is the member's place; null when they are not in. */
data class RowText(val meta: String, val trailing: String?, val progress: Float?, val progressLabel: String?)

fun competitionRow(c: CompetitionSummaryDto, units: UnitSystem, now: Instant, zone: ZoneId): RowText {
    fun date(iso: String) = runCatching { Instant.parse(iso).atZone(zone).toLocalDate() }.getOrNull()
    fun days(n: Long) = if (n == 1L) "1 day" else "$n days"

    val today = now.atZone(zone).toLocalDate()
    val start = date(c.startTime)
    val end = date(c.endTime)
    val timing = if (isInTiebreaker(c)) "tiebreaker on" else when (c.status) {
        "UPCOMING" -> start?.let {
            val n = ChronoUnit.DAYS.between(today, it)
            if (n <= 0) "starts today" else "starts in ${days(n)}"
        }
        "ACTIVE" -> end?.let {
            val n = ChronoUnit.DAYS.between(today, it)
            if (n <= 0) "ends today" else "${days(n)} left"
        }
        else -> end?.let { "ended " + it.format(DateTimeFormatter.ofPattern("MMM d", Locale.US)) }
    }

    fun format(value: Double) = formatMetricValue(value, c.metricType, c.unitLabel, units)
    val running = c.status == "ACTIVE" && c.joined
    val label = c.targetValue?.let { target ->
        val mine = format(c.myCurrentValue)
        val whole = format(target)
        // "7.2 of 10.0 km": say the unit once when both sides use it.
        val number = if (mine.substringAfter(' ') == whole.substringAfter(' ')) mine.substringBefore(' ') else mine
        "$number of $whole"
    } ?: format(c.myCurrentValue)

    return RowText(
        meta = listOfNotNull(c.guildName, timing).joinToString(" · "),
        trailing = c.myRank?.takeIf { c.joined && c.status != "UPCOMING" }?.let(::ordinal),
        progress = if (running) ringFraction(c.myCurrentValue, c.targetValue, c.leaderValue) else null,
        progressLabel = label.takeIf { running },
    )
}
