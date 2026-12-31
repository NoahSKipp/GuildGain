package com.guildgain.app.ui.profile

import java.time.Duration
import java.time.Instant
import java.util.Locale

fun xpLine(into: Int, forNext: Int): String = String.format(Locale.US, "%,d of %,d XP", into, forNext)

fun levelLine(level: Int, into: Int, forNext: Int): String = "Level $level · ${xpLine(into, forNext)}"

/** "Just now", "5m ago", "3h ago", "2d ago". */
fun timeAgo(iso: String, now: Instant = Instant.now()): String {
    val then = runCatching { Instant.parse(iso) }.getOrNull() ?: return ""
    val minutes = Duration.between(then, now).toMinutes()
    return when {
        minutes < 1 -> "Just now"
        minutes < 60 -> "${minutes}m ago"
        minutes < 1440 -> "${minutes / 60}h ago"
        else -> "${minutes / 1440}d ago"
    }
}

/** The last three logs; a session's "1 workout" record is not one of them. */
fun <T> recentLogs(logs: List<T>, metricType: (T) -> String): List<T> =
    logs.filter { metricType(it) != "WORKOUT_COUNT" }.take(3)
