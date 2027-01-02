package com.guildgain.app.ui.approvals

import com.guildgain.app.core.network.dto.CompetitionDetailDto
import com.guildgain.app.core.network.dto.LogRequestDto
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private val DAY_NAME = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)

/** How long after its vote an approved entry's day can still be posted, as on the server. */
private val POST_WINDOW = Duration.ofHours(25)

fun LogRequestDto.stillPostable(now: Instant = Instant.now()): Boolean =
    status == "APPROVED" && now < Instant.parse(closesAt).plus(POST_WINDOW)

/** A running guild challenge I am in that had already begun yesterday. The server has the last word. */
fun CompetitionDetailDto.canAddYesterday(now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): Boolean {
    if (!joined || status != "ACTIVE" || guildId == null) return false
    val today = now.atZone(zone).toLocalDate()
    return Instant.parse(startTime) < today.atStartOfDay(zone).toInstant()
}

/** "yesterday", or the date once it is older than that. */
fun dayName(localDate: String, today: LocalDate = LocalDate.now()): String {
    val day = LocalDate.parse(localDate)
    return if (day == today.minusDays(1)) "yesterday" else DAY_NAME.format(day)
}

/** The time for today, with the date in front for any other day. */
fun whenText(at: String, zone: ZoneId = ZoneId.systemDefault(), today: LocalDate = LocalDate.now(zone)): String {
    val moment = Instant.parse(at).atZone(zone)
    val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(moment)
    return if (moment.toLocalDate() == today) time else "${DAY_NAME.format(moment)}, $time"
}

/** The line under "needs your vote": who from, and how long there is. */
fun voteCardLine(
    waiting: List<LogRequestDto>,
    zone: ZoneId = ZoneId.systemDefault(),
    today: LocalDate = LocalDate.now(zone),
): String {
    val names = waiting.map { it.requester.username }.distinct()
    val from = if (names.size > 2) "${names[0]}, ${names[1]} and others" else names.joinToString(" and ")
    val first = waiting.minOfOrNull { Instant.parse(it.closesAt) } ?: return ""
    // A day that closes at midnight closes tonight, not tomorrow.
    val tonight = first.minusSeconds(1).atZone(zone).toLocalDate() <= today
    return "From $from, closes " + if (tonight) "tonight" else "tomorrow"
}
