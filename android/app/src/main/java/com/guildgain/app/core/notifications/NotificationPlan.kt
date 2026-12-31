package com.guildgain.app.core.notifications

import com.guildgain.app.core.network.dto.NotificationDto
import java.util.UUID

private const val MAX_AT_ONCE = 5

data class NotificationPlan(val show: List<NotificationDto>, val shownUpTo: String)

/**
 * Picks what to put in the notification shade. [shownUpTo] is the server time of the newest
 * notification already dealt with, or null before the first check, which shows nothing so that
 * signing in does not replay old news. Server timestamps share one format, so they sort as text.
 */
fun planNotifications(items: List<NotificationDto>, shownUpTo: String?): NotificationPlan {
    val newest = items.maxOfOrNull { it.createdAt }.orEmpty()
    if (shownUpTo == null) return NotificationPlan(emptyList(), newest)
    val fresh = items
        .filter { !it.read && it.createdAt > shownUpTo }
        .sortedBy { it.createdAt }
        .takeLast(MAX_AT_ONCE)
    return NotificationPlan(fresh, maxOf(shownUpTo, newest))
}

/** A post or guild id from a tapped notification, or null if it is not one: any app can send the extra. */
fun validPostId(value: String?): String? =
    value?.takeIf { runCatching { UUID.fromString(it) }.isSuccess }
