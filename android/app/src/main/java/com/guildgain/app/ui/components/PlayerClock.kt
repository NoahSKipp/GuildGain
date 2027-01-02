package com.guildgain.app.ui.components

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val CLOCK = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

/** "8:40 PM their time (GMT-5)": the wall clock and offset, never the place. */
fun playerClockText(offsetMinutes: Int, now: Instant = Instant.now(), clock: DateTimeFormatter = CLOCK): String {
    val time = clock.format(now.atOffset(ZoneOffset.ofTotalSeconds(offsetMinutes * 60)))
    val size = abs(offsetMinutes)
    val offset = when {
        offsetMinutes == 0 -> ""
        else -> (if (offsetMinutes < 0) "-" else "+") + "${size / 60}" +
            (if (size % 60 == 0) "" else ":%02d".format(Locale.US, size % 60))
    }
    return "$time their time (GMT$offset)"
}
