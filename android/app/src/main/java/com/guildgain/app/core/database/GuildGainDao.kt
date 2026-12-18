package com.guildgain.app.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface GuildGainDao {
    @Query("SELECT * FROM cached_user LIMIT 1")
    fun observeUser(): Flow<CachedUserEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUser(user: CachedUserEntity)

    @Query("DELETE FROM cached_user")
    suspend fun clearUser()

    @Query("SELECT * FROM cached_guilds ORDER BY name ASC")
    fun observeGuilds(): Flow<List<CachedGuildEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGuilds(guilds: List<CachedGuildEntity>)

    @Query("DELETE FROM cached_guilds")
    suspend fun clearGuilds()

    @Query("SELECT * FROM cached_competitions ORDER BY startTime DESC")
    fun observeCompetitions(): Flow<List<CachedCompetitionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCompetitions(competitions: List<CachedCompetitionEntity>)

    @Query("DELETE FROM cached_competitions")
    suspend fun clearCompetitions()

    @Query("SELECT * FROM cached_activities ORDER BY recordedAt DESC LIMIT 50")
    fun observeActivities(): Flow<List<CachedActivityEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertActivities(activities: List<CachedActivityEntity>)

    @Query("DELETE FROM cached_activities")
    suspend fun clearActivities()
}
