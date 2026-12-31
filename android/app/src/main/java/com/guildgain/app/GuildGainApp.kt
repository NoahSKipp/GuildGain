package com.guildgain.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.guildgain.app.core.health.HealthSyncScheduler
import com.guildgain.app.core.notifications.NotificationScheduler
import com.guildgain.app.core.prefs.AppSettingsStore
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class GuildGainApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var appSettingsStore: AppSettingsStore

    @Inject
    lateinit var healthSyncScheduler: HealthSyncScheduler

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        val prefs = appSettingsStore.settings.value
        healthSyncScheduler.applySchedule(
            enabled = prefs.backgroundSyncEnabled,
            intervalHours = prefs.backgroundSyncIntervalHours,
        )
        NotificationScheduler.schedule(this)
    }
}
