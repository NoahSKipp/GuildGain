package com.guildgain.app.core.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDateTime
import java.time.ZoneId

/** Alarms rather than WorkManager, which cannot promise times minutes apart. */
object ReminderAlarm {
    private const val ACTION = "com.guildgain.app.REMIND"

    /** Sets the one alarm for the next reminder time, replacing any already set. */
    fun schedule(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val at = nextReminder(LocalDateTime.now()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val fire = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, ReminderReceiver::class.java).setAction(ACTION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, fire)
        } else {
            // Permission withheld: Android picks a moment near the time instead.
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, fire)
        }
    }

    fun isReminder(intent: Intent) = intent.action == ACTION
}

/** Also hears of reboots and clock changes, which drop or shift the alarm. */
class ReminderReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Dependencies {
        fun challengeReminder(): ChallengeReminder
    }

    override fun onReceive(context: Context, intent: Intent) {
        ReminderAlarm.schedule(context)
        if (!ReminderAlarm.isReminder(intent)) return
        val reminder = EntryPointAccessors
            .fromApplication(context.applicationContext, Dependencies::class.java)
            .challengeReminder()
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // A receiver gets about ten seconds.
                withTimeoutOrNull(9_000) { reminder.remind() }
            } finally {
                pending.finish()
            }
        }
    }
}
