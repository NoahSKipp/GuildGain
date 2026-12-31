package com.guildgain.app.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface GuildGainDao {
    @Query("SELECT * FROM cached_user LIMIT 1")
    fun observeUser(): Flow<CachedUserEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUser(user: CachedUserEntity)

    @Query("DELETE FROM cached_user")
    suspend fun clearUser()

    /** One row only, or an earlier account on this phone could be the one shown. */
    @Transaction
    suspend fun replaceUser(user: CachedUserEntity) {
        clearUser()
        upsertUser(user)
    }

    @Query("SELECT * FROM cached_guilds ORDER BY name ASC")
    fun observeGuilds(): Flow<List<CachedGuildEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGuilds(guilds: List<CachedGuildEntity>)

    @Query("DELETE FROM cached_guilds")
    suspend fun clearGuilds()

    /** In one transaction, so screens never see the table empty in between. */
    @Transaction
    suspend fun replaceGuilds(guilds: List<CachedGuildEntity>) {
        clearGuilds()
        upsertGuilds(guilds)
    }

    @Query("SELECT * FROM cached_competitions ORDER BY startTime DESC")
    fun observeCompetitions(): Flow<List<CachedCompetitionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCompetitions(competitions: List<CachedCompetitionEntity>)

    @Query("DELETE FROM cached_competitions")
    suspend fun clearCompetitions()

    /** In one transaction, so screens never see the table empty in between. */
    @Transaction
    suspend fun replaceCompetitions(competitions: List<CachedCompetitionEntity>) {
        clearCompetitions()
        upsertCompetitions(competitions)
    }

    @Query("SELECT * FROM cached_activities ORDER BY recordedAt DESC")
    fun observeActivities(): Flow<List<CachedActivityEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertActivities(activities: List<CachedActivityEntity>)

    @Query("DELETE FROM cached_activities")
    suspend fun clearActivities()

    /** In one transaction, so screens never see the table empty in between. */
    @Transaction
    suspend fun replaceActivities(activities: List<CachedActivityEntity>) {
        clearActivities()
        upsertActivities(activities)
    }
}
