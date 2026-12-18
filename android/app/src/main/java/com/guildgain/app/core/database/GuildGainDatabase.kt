package com.guildgain.app.core.database

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        CachedUserEntity::class,
        CachedGuildEntity::class,
        CachedCompetitionEntity::class,
        CachedActivityEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class GuildGainDatabase : RoomDatabase() {
    abstract fun dao(): GuildGainDao
}
