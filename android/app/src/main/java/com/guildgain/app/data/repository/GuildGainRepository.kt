package com.guildgain.app.data.repository

import com.guildgain.app.core.network.dto.RecapDto
import com.guildgain.app.core.network.dto.RoastDto
import com.guildgain.app.core.network.dto.RoastRequestDto
import com.guildgain.app.core.media.shrinkPhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.content.Context
import android.net.Uri
import com.guildgain.app.core.auth.TokenStorage
import com.guildgain.app.core.database.CachedActivityEntity
import com.guildgain.app.core.database.CachedCompetitionEntity
import com.guildgain.app.core.database.CachedGuildEntity
import com.guildgain.app.core.database.CachedUserEntity
import com.guildgain.app.core.database.GuildGainDao
import com.guildgain.app.core.health.HealthConnectAvailability
import com.guildgain.app.core.health.HealthConnectManager
import com.guildgain.app.core.network.GuildGainApi
import com.guildgain.app.core.network.dto.CommentRequestDto
import com.guildgain.app.core.network.dto.FeedCommentDto
import com.guildgain.app.core.network.dto.LikeSummaryDto
import com.guildgain.app.core.network.dto.LikersResponseDto
import com.guildgain.app.core.network.dto.ActivitySyncRequestDto
import com.guildgain.app.core.network.dto.CreateGuildPostRequestDto
import com.guildgain.app.core.network.dto.DayStatusDto
import com.guildgain.app.core.network.dto.DayWindowDto
import com.guildgain.app.core.network.dto.FeedPostDetailDto
import com.guildgain.app.core.network.dto.FeedPostDto
import com.guildgain.app.core.network.dto.FeedResponseDto
import com.guildgain.app.core.network.dto.FinishDayRequestDto
import com.guildgain.app.core.network.dto.CreateProgressPhotoRequestDto
import com.guildgain.app.core.network.dto.CreateProgressPhotoResponseDto
import com.guildgain.app.core.network.dto.CreateStakeSuggestionRequestDto
import com.guildgain.app.core.network.dto.GuildPostsResponseDto
import com.guildgain.app.core.network.dto.JoinCompetitionRequestDto
import com.guildgain.app.core.network.dto.NotificationsResponseDto
import com.guildgain.app.core.network.dto.PatchGuildPostRequestDto
import com.guildgain.app.core.network.dto.ProgressPhotoDto
import com.guildgain.app.core.network.dto.ResolveSuggestionRequestDto
import com.guildgain.app.core.network.dto.StakeSuggestionDto
import com.guildgain.app.core.network.dto.ActivitySyncResponseDto
import com.guildgain.app.core.network.dto.CompetitionDetailDto
import com.guildgain.app.core.network.dto.CompetitionSummaryDto
import com.guildgain.app.core.network.dto.CompetitionTemplateDto
import com.guildgain.app.core.network.dto.CreateCompetitionRequestDto
import com.guildgain.app.core.network.dto.CreateGuildRequestDto
import com.guildgain.app.core.network.dto.CreateGuildTierRequestDto
import com.guildgain.app.core.network.dto.FriendRequestDto
import com.guildgain.app.core.network.dto.UpdateGuildRequestDto
import com.guildgain.app.core.network.dto.FriendsListResponseDto
import com.guildgain.app.core.network.dto.GuildDetailDto
import com.guildgain.app.core.network.dto.GuildEventDto
import com.guildgain.app.core.network.dto.GuildLeaderboardEntryDto
import com.guildgain.app.core.network.dto.GuildRoleTierDto
import com.guildgain.app.core.network.dto.GuildSummaryDto
import com.guildgain.app.core.network.dto.JoinGuildRequestDto
import com.guildgain.app.core.network.dto.UpdateGuildTierRequestDto
import com.guildgain.app.core.network.dto.LocalAuthResponseDto
import com.guildgain.app.core.network.dto.LocalLoginRequestDto
import com.guildgain.app.core.network.dto.LocalRegisterRequestDto
import com.guildgain.app.core.network.dto.ManualActivityRequestDto
import com.guildgain.app.core.network.dto.MeResponseDto
import com.guildgain.app.core.network.dto.PreviewXpRequestDto
import com.guildgain.app.core.network.dto.PreviewXpResponseDto
import com.guildgain.app.core.network.dto.ServerConfigResponseDto
import com.guildgain.app.core.network.dto.UpdateMeRequestDto
import com.guildgain.app.core.network.dto.UpdateMemberRoleRequestDto
import com.guildgain.app.core.network.dto.UpdateUserPreferencesRequestDto
import com.guildgain.app.core.network.dto.UserDto
import com.guildgain.app.core.network.dto.UserPreferencesDto
import com.guildgain.app.core.network.dto.XpLedgerEntryDto
import com.guildgain.app.core.prefs.AppSettingsStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Equal scores share a place and the next one skips ahead: 1, 1, 3. */
fun shareRanks(entries: List<GuildLeaderboardEntryDto>): List<GuildLeaderboardEntryDto> =
    entries.map { e -> e.copy(rank = 1 + entries.count { it.score > e.score }) }

/** A place means nothing with no score. */
fun rankLabel(entry: GuildLeaderboardEntryDto): String = if (entry.score > 0) "${entry.rank}" else "-"

@Singleton
class GuildGainRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: GuildGainApi,
    private val dao: GuildGainDao,
    private val healthConnectManager: HealthConnectManager,
    private val tokenStorage: TokenStorage,
    private val appSettingsStore: AppSettingsStore,
) {
    val cachedUser: Flow<CachedUserEntity?> = dao.observeUser()
    val cachedGuilds: Flow<List<CachedGuildEntity>> = dao.observeGuilds()
    val cachedCompetitions: Flow<List<CachedCompetitionEntity>> = dao.observeCompetitions()
    val cachedActivities: Flow<List<CachedActivityEntity>> = dao.observeActivities()

    suspend fun fetchServerConfig(): Result<ServerConfigResponseDto> = runCatching { api.getServerConfig() }

    suspend fun loginLocal(username: String, password: String): Result<LocalAuthResponseDto> = runCatching {
        api.localLogin(LocalLoginRequestDto(username = username.trim(), password = password))
    }

    suspend fun registerLocal(
        username: String,
        password: String,
    ): Result<LocalAuthResponseDto> = runCatching {
        api.localRegister(
            LocalRegisterRequestDto(
                username = username.trim(),
                displayName = username.trim(),
                password = password,
            ),
        )
    }

    fun getLastHealthSync(): Instant? = tokenStorage.getLastHealthSync()
    fun checkHealthConnectAvailability(): HealthConnectAvailability = healthConnectManager.checkAvailability()
    fun requiredHealthPermissions(): Set<String> = healthConnectManager.requiredPermissions
    suspend fun hasAllHealthPermissions(): Boolean = healthConnectManager.hasAllPermissions()

    suspend fun refreshDashboard(): Result<MeResponseDto> = runCatching {
        val me = api.getMe()
        me.user.preferences?.let { appSettingsStore.applyServerPreferences(it) }
        dao.upsertUser(
            CachedUserEntity(
                id = me.user.id,
                username = me.user.username,
                displayName = me.user.displayName,
                email = me.user.email,
                avatarUrl = me.user.avatarUrl,
                totalXp = me.user.totalXp,
                level = me.user.level,
                currentStreak = me.user.currentStreak,
                longestStreak = me.user.longestStreak,
                xpIntoCurrentLevel = me.levelProgress.xpIntoCurrentLevel,
                xpForNextLevel = me.levelProgress.xpForNextLevel,
                activeCompetitions = me.stats.activeCompetitions,
                competitionsWon = me.stats.competitionsWon,
                guildsCount = me.stats.guildsCount,
            ),
        )
        coroutineScope {
            launch { refreshCompetitions() }
            launch { refreshActivities() }
        }
        me
    }

    suspend fun getMe(): Result<MeResponseDto> = runCatching {
        val me = api.getMe()
        me.user.preferences?.let { appSettingsStore.applyServerPreferences(it) }
        me
    }

    suspend fun updateProfile(username: String): Result<UserDto> = runCatching {
        val res = api.updateMe(
            UpdateMeRequestDto(
                displayName = username.trim(),
                username = username.trim(),
            ),
        )
        res.user.preferences?.let { appSettingsStore.applyServerPreferences(it) }
        refreshDashboard()
        res.user
    }

    suspend fun updateUserPreferences(
        request: UpdateUserPreferencesRequestDto,
    ): Result<UserPreferencesDto> = runCatching {
        val res = api.updatePreferences(request)
        appSettingsStore.applyServerPreferences(res.preferences)
        res.preferences
    }

    suspend fun getXpHistory(): Result<List<XpLedgerEntryDto>> = runCatching { api.getXpHistory().entries }

    suspend fun uploadUserAvatar(uri: Uri): Result<String> = runCatching {
        val part = uriToMultipart(uri) ?: error("Unable to read selected image")
        api.uploadMyAvatar(part).avatarUrl
    }

    private fun activityTitle(meta: kotlinx.serialization.json.JsonObject?): String? {
        fun str(key: String) = (meta?.get(key) as? kotlinx.serialization.json.JsonPrimitive)
            ?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
        return str("title") ?: str("exerciseName") ?: str("exerciseTypeName")
    }

    suspend fun refreshActivities(): Result<Unit> = runCatching {
        val list = api.getMyActivities(limit = 150).activities
        dao.clearActivities()
        dao.upsertActivities(
            list.map {
                CachedActivityEntity(
                    id = it.id,
                    source = it.source,
                    metricType = it.metricType,
                    value = it.value,
                    recordedAt = it.recordedAt,
                    title = activityTitle(it.metadata),
                )
            },
        )
    }

    suspend fun syncHealthConnect(): Result<ActivitySyncResponseDto> = runCatching {
        val since = tokenStorage.getLastHealthSync() ?: Instant.now().minus(14, ChronoUnit.DAYS)
        val records = healthConnectManager.readRecordsSince(since)
        if (records.isEmpty()) {
            val now = Instant.now()
            tokenStorage.setLastHealthSync(now)
            return@runCatching ActivitySyncResponseDto(0, 0, emptyList(), now.toString())
        }
        val response = api.syncActivities(ActivitySyncRequestDto(records))
        tokenStorage.setLastHealthSync(Instant.parse(response.syncedAt))
        refreshCompetitions()
        refreshActivities()
        response
    }

    suspend fun logManualStrengthVolume(
        competitionId: String?,
        exerciseName: String,
        sets: Int,
        reps: Int,
        weightKg: Double,
        progressPhotoId: String? = null,
    ): Result<Unit> = logManualActivity(
        ManualActivityRequestDto(
            competitionId = competitionId,
            metricType = "VOLUME_KG",
            exerciseName = exerciseName,
            sets = sets,
            reps = reps,
            weightKg = weightKg,
            recordedAt = Instant.now().toString(),
            progressPhotoId = progressPhotoId,
        ),
    )

    suspend fun logManualActivity(req: ManualActivityRequestDto): Result<Unit> = runCatching {
        api.logManualActivity(req.copy(recordedAt = req.recordedAt ?: Instant.now().toString()))
        refreshCompetitions()
        refreshActivities()
    }

    // Competitions & Templates
    suspend fun refreshCompetitions(status: String? = null): Result<List<CompetitionSummaryDto>> = runCatching {
        val list = api.getCompetitions(status = status).competitions
        if (status == null) {
            dao.clearCompetitions()
        }
        dao.upsertCompetitions(
            list.map {
                CachedCompetitionEntity(
                    id = it.id,
                    guildId = it.guildId,
                    guildName = it.guildName,
                    name = it.name,
                    sportCategory = it.sportCategory,
                    metricType = it.metricType,
                    winCondition = it.winCondition,
                    targetValue = it.targetValue,
                    unitLabel = it.unitLabel,
                    startTime = it.startTime,
                    endTime = it.endTime,
                    status = it.status,
                    calculatedXpPool = it.calculatedXpPool,
                    participantCount = it.participantCount,
                    joined = it.joined,
                    myCurrentValue = it.myCurrentValue,
                    myRank = it.myRank,
                    myXpAwarded = it.myXpAwarded,
                    leaderValue = it.leaderValue,
                )
            },
        )
        list
    }

    suspend fun getTemplates(): Result<List<CompetitionTemplateDto>> = runCatching { api.getTemplates().templates }
    suspend fun getCompetitionDetail(id: String): Result<CompetitionDetailDto> = runCatching { api.getCompetitionDetail(id) }
    suspend fun createCompetition(req: CreateCompetitionRequestDto): Result<CompetitionSummaryDto> = runCatching {
        api.createCompetition(req).also { refreshCompetitions() }
    }
    suspend fun previewXp(req: PreviewXpRequestDto): Result<PreviewXpResponseDto> = runCatching { api.previewXp(req) }
    suspend fun joinCompetition(id: String, acceptStake: Boolean = false): Result<Unit> = runCatching {
        api.joinCompetition(id, JoinCompetitionRequestDto(acceptStake = acceptStake))
        refreshCompetitions()
    }

    // Photos, board, suggestions, notifications
    suspend fun uploadPhoto(uri: Uri): Result<String> = runCatching {
        val part = uriToMultipart(uri) ?: error("Unable to read selected image")
        api.uploadPhoto(part).url
    }

    suspend fun createProgressPhoto(
        competitionId: String,
        imageUrl: String,
        caption: String?,
        shareToGuild: Boolean? = null,
    ): Result<CreateProgressPhotoResponseDto> = runCatching {
        api.createProgressPhoto(
            competitionId,
            CreateProgressPhotoRequestDto(imageUrl = imageUrl, caption = caption, shareToGuild = shareToGuild),
        )
    }

    suspend fun getCompetitionSessions(competitionId: String): Result<List<com.guildgain.app.core.network.dto.ActivityLogDto>> =
        runCatching { api.getMyActivities(limit = 200, competitionId = competitionId).activities }

    suspend fun deleteActivity(activityId: String): Result<Unit> =
        runCatching { api.deleteActivity(activityId) }

    suspend fun getProgressPhotos(competitionId: String): Result<List<ProgressPhotoDto>> =
        runCatching { api.getProgressPhotos(competitionId).photos }

    suspend fun getSuggestions(competitionId: String): Result<List<StakeSuggestionDto>> =
        runCatching { api.getSuggestions(competitionId).suggestions }

    suspend fun createSuggestion(competitionId: String, kind: String, text: String): Result<Unit> = runCatching {
        api.createSuggestion(competitionId, CreateStakeSuggestionRequestDto(kind = kind, text = text))
        Unit
    }

    suspend fun resolveSuggestion(competitionId: String, suggestionId: String, accept: Boolean): Result<Unit> =
        runCatching { api.resolveSuggestion(competitionId, suggestionId, ResolveSuggestionRequestDto(accept)) }

    // Daily challenge posts and the activity feed
    suspend fun getDayStatus(competitionId: String, window: DayWindowDto): Result<DayStatusDto> =
        runCatching { api.getDayStatus(competitionId, window.localDate, window.dayStart, window.dayEnd) }

    suspend fun finishDay(
        competitionId: String,
        window: DayWindowDto,
        text: String?,
        imageUrl: String?,
    ): Result<FeedPostDto> = runCatching {
        api.finishDay(
            competitionId,
            FinishDayRequestDto(window.localDate, window.dayStart, window.dayEnd, text, imageUrl),
        )
    }

    // Daily guild recap
    suspend fun getMyUserId(): Result<String> = runCatching { api.getMe().user.id }

    suspend fun getGuildIds(): Result<List<String>> = runCatching { api.getGuilds().guilds.map { it.id } }

    suspend fun getRecap(guildId: String, window: DayWindowDto): Result<RecapDto> =
        runCatching { api.getRecap(guildId, window.localDate, window.dayStart, window.dayEnd) }

    suspend fun roast(guildId: String, window: DayWindowDto, targetUserId: String, text: String): Result<RoastDto> =
        runCatching {
            api.roast(
                guildId,
                RoastRequestDto(window.localDate, window.dayStart, window.dayEnd, targetUserId, text),
            )
        }

    suspend fun deleteRoast(guildId: String, roastId: String): Result<Unit> =
        runCatching { api.deleteRoast(guildId, roastId) }

    suspend fun getFeed(before: String? = null): Result<FeedResponseDto> = runCatching { api.getFeed(before) }

    suspend fun getFeedPost(postId: String): Result<FeedPostDetailDto> = runCatching { api.getFeedPost(postId) }

    suspend fun setLike(postId: String, liked: Boolean): Result<LikeSummaryDto> =
        runCatching { if (liked) api.likeFeedPost(postId) else api.unlikeFeedPost(postId) }

    suspend fun getLikers(postId: String): Result<LikersResponseDto> = runCatching { api.getFeedLikes(postId) }

    suspend fun addComment(postId: String, text: String): Result<FeedCommentDto> =
        runCatching { api.addFeedComment(postId, CommentRequestDto(text)) }

    suspend fun deleteComment(postId: String, commentId: String): Result<Unit> =
        runCatching { api.deleteFeedComment(postId, commentId) }

    suspend fun getGuildPosts(guildId: String): Result<GuildPostsResponseDto> =
        runCatching { api.getGuildPosts(guildId) }

    suspend fun createGuildPost(guildId: String, text: String?, imageUrl: String?): Result<Unit> = runCatching {
        api.createGuildPost(guildId, CreateGuildPostRequestDto(text = text, imageUrl = imageUrl))
        Unit
    }

    suspend fun setGuildPostVisible(guildId: String, postId: String, visible: Boolean): Result<Unit> =
        runCatching { api.patchGuildPost(guildId, postId, PatchGuildPostRequestDto(visible)) }

    suspend fun deleteGuildPost(guildId: String, postId: String): Result<Unit> =
        runCatching { api.deleteGuildPost(guildId, postId) }

    suspend fun getNotifications(): Result<NotificationsResponseDto> = runCatching { api.getNotifications() }
    suspend fun markNotificationsRead(): Result<Unit> = runCatching { api.markNotificationsRead() }
    suspend fun leaveCompetition(id: String): Result<Unit> = runCatching {
        api.leaveCompetition(id)
        refreshCompetitions()
    }
    suspend fun deleteCompetition(id: String): Result<Unit> = runCatching {
        api.deleteCompetition(id)
        refreshCompetitions()
    }

    // Guilds & Friends
    suspend fun refreshGuilds(): Result<List<GuildSummaryDto>> = runCatching {
        val list = api.getGuilds().guilds
        dao.clearGuilds()
        dao.upsertGuilds(
            list.map {
                CachedGuildEntity(
                    id = it.id,
                    name = it.name,
                    description = it.description,
                    avatarUrl = it.avatarUrl,
                    inviteCode = it.inviteCode,
                    inviteLink = it.inviteLink,
                    myRole = it.myRole,
                    memberCount = it.memberCount,
                    activeCompetitionsCount = it.activeCompetitionsCount,
                )
            },
        )
        list
    }

    suspend fun createGuild(
        name: String,
        description: String?,
        avatarUri: Uri?,
        isPublic: Boolean = true,
    ): Result<GuildSummaryDto> = runCatching {
        val cleanName = name.trim()
        val cleanDescription = description?.trim()?.ifBlank { null }
        val created = api.createGuild(CreateGuildRequestDto(cleanName, cleanDescription, isPublic))
        if (avatarUri != null) {
            uriToMultipart(avatarUri)?.let { api.uploadGuildAvatar(created.id, it) }
        }
        refreshGuilds()
        created
    }

    suspend fun discoverGuilds(query: String?): Result<List<com.guildgain.app.core.network.dto.DiscoverGuildDto>> =
        runCatching { api.discoverGuilds(query?.trim()?.ifBlank { null }).guilds }

    suspend fun joinPublicGuild(guildId: String): Result<String> = runCatching {
        val res = api.joinPublicGuild(guildId)
        refreshGuilds()
        res.guildId
    }

    suspend fun setGuildPublic(guildId: String, isPublic: Boolean): Result<Unit> = runCatching {
        api.updateGuild(guildId, UpdateGuildRequestDto(isPublic = isPublic))
        refreshGuilds()
        Unit
    }

    suspend fun joinGuild(inviteCode: String): Result<String> = runCatching {
        val res = api.joinGuild(JoinGuildRequestDto(inviteCode.trim()))
        refreshGuilds()
        res.guildId
    }

    suspend fun getGuildDetail(guildId: String): Result<GuildDetailDto> = runCatching { api.getGuildDetail(guildId) }
    suspend fun getGuildLeaderboard(guildId: String, scope: String): Result<List<GuildLeaderboardEntryDto>> =
        runCatching { shareRanks(api.getGuildLeaderboard(guildId, scope).entries) }
    suspend fun getGuildFeed(guildId: String): Result<List<GuildEventDto>> = runCatching { api.getGuildFeed(guildId).events }
    suspend fun rotateInviteCode(guildId: String): Result<String> = runCatching { api.rotateInviteCode(guildId).inviteCode }
    suspend fun updateMemberRole(guildId: String, userId: String, role: String): Result<Unit> =
        runCatching { api.updateMemberRole(guildId, userId, UpdateMemberRoleRequestDto(role = role)) }
    suspend fun assignMemberTier(guildId: String, userId: String, tierId: String): Result<Unit> =
        runCatching { api.updateMemberRole(guildId, userId, UpdateMemberRoleRequestDto(tierId = tierId)) }
    suspend fun deleteGuild(guildId: String): Result<Unit> = runCatching {
        api.deleteGuild(guildId)
        refreshGuilds()
        refreshCompetitions()
    }
    suspend fun createGuildTier(
        guildId: String,
        name: String,
        description: String?,
        color: String?,
        position: Int,
        isDefault: Boolean,
        permissions: List<String>,
    ): Result<GuildRoleTierDto> = runCatching {
        api.createGuildTier(
            guildId,
            CreateGuildTierRequestDto(
                name = name.trim(),
                description = description?.trim()?.ifBlank { null },
                color = color,
                position = position,
                isDefault = isDefault,
                permissions = permissions,
            ),
        )
    }
    suspend fun updateGuildTier(
        guildId: String,
        tierId: String,
        name: String?,
        description: String?,
        color: String?,
        position: Int?,
        isDefault: Boolean?,
        permissions: List<String>?,
    ): Result<GuildRoleTierDto> = runCatching {
        api.updateGuildTier(
            guildId,
            tierId,
            UpdateGuildTierRequestDto(
                name = name?.trim(),
                description = description?.trim()?.ifBlank { null },
                color = color,
                position = position,
                isDefault = isDefault,
                permissions = permissions,
            ),
        )
    }
    suspend fun deleteGuildTier(guildId: String, tierId: String): Result<Unit> =
        runCatching { api.deleteGuildTier(guildId, tierId) }
    suspend fun removeGuildMember(guildId: String, userId: String): Result<Unit> =
        runCatching { api.removeGuildMember(guildId, userId) }

    suspend fun getFriends(): Result<FriendsListResponseDto> = runCatching { api.getFriends() }
    suspend fun searchUsers(query: String): Result<List<UserDto>> = runCatching { api.searchUsers(query).users }
    suspend fun sendFriendRequest(username: String): Result<Unit> =
        runCatching { api.sendFriendRequest(FriendRequestDto(username = username)) }
    suspend fun acceptFriend(requesterId: String): Result<Unit> = runCatching { api.acceptFriendRequest(requesterId) }
    suspend fun cancelFriendRequest(userId: String): Result<Unit> = runCatching { api.removeFriend(userId) }
    suspend fun declineFriend(requesterId: String): Result<Unit> = runCatching { api.declineFriendRequest(requesterId) }

    suspend fun clearLocalCache() {
        dao.clearUser()
        dao.clearGuilds()
        dao.clearCompetitions()
        dao.clearActivities()
    }

    private suspend fun uriToMultipart(uri: Uri): MultipartBody.Part? = withContext(Dispatchers.IO) {
        val type = context.contentResolver.getType(uri) ?: "image/jpeg"
        val original = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return@withContext null
        val shrunk = shrinkPhoto(original, type)
        val mime = shrunk?.mimeType ?: type
        val bytes = shrunk?.bytes ?: original
        val ext = when {
            mime.contains("png") -> "png"
            mime.contains("webp") -> "webp"
            else -> "jpg"
        }
        val body = bytes.toRequestBody(mime.toMediaTypeOrNull())
        MultipartBody.Part.createFormData("file", "avatar.$ext", body)
    }
}
