package com.guildgain.app.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "cached_user")
data class CachedUserEntity(
    @PrimaryKey val id: String,
    val username: String,
    val displayName: String,
    val email: String?,
    val avatarUrl: String?,
    val totalXp: Int,
    val level: Int,
    val currentStreak: Int,
    val longestStreak: Int,
    val xpIntoCurrentLevel: Int,
    val xpForNextLevel: Int,
    val activeCompetitions: Int,
    val competitionsWon: Int,
    val guildsCount: Int,
)

@Entity(tableName = "cached_guilds")
data class CachedGuildEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String?,
    val avatarUrl: String?,
    val inviteCode: String,
    val inviteLink: String,
    val myRole: String,
    val memberCount: Int,
    val activeCompetitionsCount: Int,
)

@Entity(tableName = "cached_competitions")
data class CachedCompetitionEntity(
    @PrimaryKey val id: String,
    val guildId: String?,
    val guildName: String?,
    val name: String,
    val sportCategory: String,
    val metricType: String,
    val winCondition: String,
    val targetValue: Double?,
    val unitLabel: String? = null,
    val startTime: String,
    val endTime: String,
    val status: String,
    val calculatedXpPool: Int,
    val participantCount: Int,
    val joined: Boolean,
    val myCurrentValue: Double,
    val myRank: Int?,
    val myXpAwarded: Int,
    val leaderValue: Double,
)

@Entity(tableName = "cached_activities")
data class CachedActivityEntity(
    @PrimaryKey val id: String,
    val source: String,
    val metricType: String,
    val value: Double,
    val recordedAt: String,
    val title: String? = null,
)
