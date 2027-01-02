package com.guildgain.app.core.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.guildgain.app.MainActivity
import com.guildgain.app.R
import com.guildgain.app.core.network.dto.NotificationDto

/** The notification shade side of the in-app notification list. */
object PhoneNotifications {
    const val EXTRA_POST_ID = "com.guildgain.app.POST_ID"
    const val EXTRA_COMPETITION_ID = "com.guildgain.app.COMPETITION_ID"
    const val EXTRA_GUILD_ID = "com.guildgain.app.GUILD_ID"
    const val EXTRA_RECAP_DATE = "com.guildgain.app.RECAP_DATE"
    const val EXTRA_APPROVALS_GUILD_ID = "com.guildgain.app.APPROVALS_GUILD_ID"
    private const val CHANNEL = "activity"
    private const val REMINDER_CHANNEL = "reminders"
    private const val PREFS = "phone_notifications"
    private const val SHOWN_UP_TO = "shown_up_to"
    private const val LAST_REMINDER = "last_reminder"

    fun allowed(context: Context): Boolean =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun shownUpTo(context: Context): String? = prefs(context).getString(SHOWN_UP_TO, null)

    fun remember(context: Context, shownUpTo: String) {
        prefs(context).edit().putString(SHOWN_UP_TO, shownUpTo).apply()
    }

    /** Reminders only move forward, so the last one shown is all there is to remember. */
    fun reminded(context: Context, key: String): Boolean = prefs(context).getString(LAST_REMINDER, null) == key

    fun markReminded(context: Context, key: String) {
        prefs(context).edit().putString(LAST_REMINDER, key).apply()
    }

    /** On sign out: the next account must not inherit this one's notifications. */
    fun reset(context: Context) {
        prefs(context).edit().clear().apply()
        NotificationManagerCompat.from(context).cancelAll()
    }

    fun cancel(context: Context, id: String) {
        NotificationManagerCompat.from(context).cancel(id, 0)
    }

    fun show(context: Context, notification: NotificationDto, picture: Bitmap? = null) {
        if (!allowed(context)) return
        val manager = NotificationManagerCompat.from(context)
        // Reminders pop up on screen, and can be silenced apart from everything else.
        val reminder = notification.type == "REMINDER" || notification.type == "RECAP"
        val channel = if (reminder) REMINDER_CHANNEL else CHANNEL
        manager.createNotificationChannel(
            NotificationChannel(
                channel,
                if (reminder) "Challenge reminders" else "Activity",
                if (reminder) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
        val open = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        notification.postId?.let { open.putExtra(EXTRA_POST_ID, it) }
        notification.competitionId?.let { open.putExtra(EXTRA_COMPETITION_ID, it) }
        notification.recapGuildId?.let { open.putExtra(EXTRA_GUILD_ID, it) }
        notification.recapDate?.let { open.putExtra(EXTRA_RECAP_DATE, it) }
        notification.approvalsGuildId?.let { open.putExtra(EXTRA_APPROVALS_GUILD_ID, it) }
        val tap = PendingIntent.getActivity(
            context,
            notification.id.hashCode(),
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val built = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setLargeIcon(picture)
            .setContentTitle(notification.title)
            .setContentText(notification.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(notification.body))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(notification.id, 0, built)
        } catch (_: SecurityException) {
            // Permission was withdrawn between the check and the post.
        }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
