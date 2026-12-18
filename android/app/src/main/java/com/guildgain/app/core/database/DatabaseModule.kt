package com.guildgain.app.core.database

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): GuildGainDatabase =
        Room.databaseBuilder(context, GuildGainDatabase::class.java, "guildgain.db")
            .fallbackToDestructiveMigration()
            .build()

    @Provides
    fun provideDao(db: GuildGainDatabase): GuildGainDao = db.dao()
}
