package com.guildgain.app.core.network

import com.guildgain.app.core.network.dto.CommentRequestDto
import com.guildgain.app.core.network.dto.LogRequestDto
import com.guildgain.app.core.network.dto.LogRequestsResponseDto
import kotlinx.serialization.json.JsonObject
import retrofit2.http.PUT
import com.guildgain.app.core.network.dto.RecapDto
import com.guildgain.app.core.network.dto.RoastDto
import com.guildgain.app.core.network.dto.RoastRequestDto
import com.guildgain.app.core.network.dto.FeedCommentDto
import com.guildgain.app.core.network.dto.LikeSummaryDto
import com.guildgain.app.core.network.dto.LikersResponseDto
import com.guildgain.app.core.network.dto.ActivitiesListResponseDto
import com.guildgain.app.core.network.dto.ActivitySyncRequestDto
import com.guildgain.app.core.network.dto.ActivitySyncResponseDto
import com.guildgain.app.core.network.dto.AvatarUploadResponseDto
import com.guildgain.app.core.network.dto.CompetitionDetailDto
import com.guildgain.app.core.network.dto.CompetitionSummaryDto
import com.guildgain.app.core.network.dto.CompetitionsResponseDto
import com.guildgain.app.core.network.dto.CreateCompetitionRequestDto
import com.guildgain.app.core.network.dto.CreateGuildRequestDto
import com.guildgain.app.core.network.dto.CreateGuildTierRequestDto
import com.guildgain.app.core.network.dto.DiscoverGuildsResponseDto
import com.guildgain.app.core.network.dto.FriendRequestDto
import com.guildgain.app.core.network.dto.UpdateGuildRequestDto
import com.guildgain.app.core.network.dto.FriendsListResponseDto
import com.guildgain.app.core.network.dto.GuildDetailDto
import com.guildgain.app.core.network.dto.GuildFeedResponseDto
import com.guildgain.app.core.network.dto.GuildLeaderboardResponseDto
import com.guildgain.app.core.network.dto.GuildRoleTierDto
import com.guildgain.app.core.network.dto.GuildSummaryDto
import com.guildgain.app.core.network.dto.GuildsResponseDto
import com.guildgain.app.core.network.dto.JoinCompetitionResponseDto
import com.guildgain.app.core.network.dto.JoinGuildRequestDto
import com.guildgain.app.core.network.dto.JoinGuildResponseDto
import com.guildgain.app.core.network.dto.LocalAuthResponseDto
import com.guildgain.app.core.network.dto.LocalLoginRequestDto
import com.guildgain.app.core.network.dto.LocalRegisterRequestDto
import com.guildgain.app.core.network.dto.ManualActivityRequestDto
import com.guildgain.app.core.network.dto.ManualActivityResponseDto
import com.guildgain.app.core.network.dto.MeResponseDto
import com.guildgain.app.core.network.dto.PreviewXpRequestDto
import com.guildgain.app.core.network.dto.PreviewXpResponseDto
import com.guildgain.app.core.network.dto.RotateInviteResponseDto
import com.guildgain.app.core.network.dto.ServerConfigResponseDto
import com.guildgain.app.core.network.dto.TemplatesResponseDto
import com.guildgain.app.core.network.dto.UpdateGuildTierRequestDto
import com.guildgain.app.core.network.dto.UpdateMeRequestDto
import com.guildgain.app.core.network.dto.UpdateMeResponseDto
import com.guildgain.app.core.network.dto.UpdateMemberRoleRequestDto
import com.guildgain.app.core.network.dto.UpdateUserPreferencesRequestDto
import com.guildgain.app.core.network.dto.UserPreferencesResponseDto
import com.guildgain.app.core.network.dto.UsersSearchResponseDto
import com.guildgain.app.core.network.dto.XpHistoryResponseDto
import com.guildgain.app.core.network.dto.CreateGuildPostRequestDto
import com.guildgain.app.core.network.dto.DayStatusDto
import com.guildgain.app.core.network.dto.FeedPostDetailDto
import com.guildgain.app.core.network.dto.FeedPostDto
import com.guildgain.app.core.network.dto.FeedResponseDto
import com.guildgain.app.core.network.dto.FinishDayRequestDto
import com.guildgain.app.core.network.dto.CreateProgressPhotoRequestDto
import com.guildgain.app.core.network.dto.CreateProgressPhotoResponseDto
import com.guildgain.app.core.network.dto.CreateStakeSuggestionRequestDto
import com.guildgain.app.core.network.dto.GuildPostDto
import com.guildgain.app.core.network.dto.GuildPostsResponseDto
import com.guildgain.app.core.network.dto.JoinCompetitionRequestDto
import com.guildgain.app.core.network.dto.NotificationsResponseDto
import com.guildgain.app.core.network.dto.PatchGuildPostRequestDto
import com.guildgain.app.core.network.dto.PhotoUploadResponseDto
import com.guildgain.app.core.network.dto.ProgressPhotosResponseDto
import com.guildgain.app.core.network.dto.ResolveSuggestionRequestDto
import com.guildgain.app.core.network.dto.StakeSuggestionDto
import com.guildgain.app.core.network.dto.StakeSuggestionsResponseDto
import okhttp3.MultipartBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

interface GuildGainApi {
    // Public discovery & local auth
    @GET("api/v1/config")
    suspend fun getServerConfig(): ServerConfigResponseDto

    @POST("api/v1/auth/local/login")
    suspend fun localLogin(@Body request: LocalLoginRequestDto): LocalAuthResponseDto

    @POST("api/v1/auth/local/register")
    suspend fun localRegister(@Body request: LocalRegisterRequestDto): LocalAuthResponseDto

    // Users
    @GET("api/v1/me")
    suspend fun getMe(): MeResponseDto

    @PATCH("api/v1/me")
    suspend fun updateMe(@Body request: UpdateMeRequestDto): UpdateMeResponseDto

    @PATCH("api/v1/me/preferences")
    suspend fun updatePreferences(@Body request: UpdateUserPreferencesRequestDto): UserPreferencesResponseDto

    @Multipart
    @POST("api/v1/me/avatar")
    suspend fun uploadMyAvatar(@Part file: MultipartBody.Part): AvatarUploadResponseDto

    @GET("api/v1/me/xp-history")
    suspend fun getXpHistory(@Query("limit") limit: Int = 30): XpHistoryResponseDto

    @GET("api/v1/users/search")
    suspend fun searchUsers(@Query("q") query: String): UsersSearchResponseDto

    // Friends
    @GET("api/v1/friends")
    suspend fun getFriends(): FriendsListResponseDto

    @POST("api/v1/friends/request")
    suspend fun sendFriendRequest(@Body request: FriendRequestDto)

    @POST("api/v1/friends/{requesterId}/accept")
    suspend fun acceptFriendRequest(@Path("requesterId") requesterId: String)

    @POST("api/v1/friends/{requesterId}/decline")
    suspend fun declineFriendRequest(@Path("requesterId") requesterId: String)

    @DELETE("api/v1/friends/{friendId}")
    suspend fun removeFriend(@Path("friendId") friendId: String)

    // Guilds
    @GET("api/v1/guilds")
    suspend fun getGuilds(): GuildsResponseDto

    @POST("api/v1/guilds")
    suspend fun createGuild(@Body request: CreateGuildRequestDto): GuildSummaryDto

    @GET("api/v1/guilds/discover")
    suspend fun discoverGuilds(@Query("q") query: String? = null): DiscoverGuildsResponseDto

    @POST("api/v1/guilds/{guildId}/join-public")
    suspend fun joinPublicGuild(@Path("guildId") guildId: String): JoinGuildResponseDto

    @PATCH("api/v1/guilds/{guildId}")
    suspend fun updateGuild(
        @Path("guildId") guildId: String,
        @Body request: UpdateGuildRequestDto,
    )

    @POST("api/v1/guilds/join")
    suspend fun joinGuild(@Body request: JoinGuildRequestDto): JoinGuildResponseDto

    @GET("api/v1/guilds/{guildId}")
    suspend fun getGuildDetail(@Path("guildId") guildId: String): GuildDetailDto

    @DELETE("api/v1/guilds/{guildId}")
    suspend fun deleteGuild(@Path("guildId") guildId: String)

    @Multipart
    @POST("api/v1/guilds/{guildId}/avatar")
    suspend fun uploadGuildAvatar(
        @Path("guildId") guildId: String,
        @Part file: MultipartBody.Part,
    ): AvatarUploadResponseDto

    @POST("api/v1/guilds/{guildId}/invite-code/rotate")
    suspend fun rotateInviteCode(@Path("guildId") guildId: String): RotateInviteResponseDto

    @POST("api/v1/guilds/{guildId}/tiers")
    suspend fun createGuildTier(
        @Path("guildId") guildId: String,
        @Body request: CreateGuildTierRequestDto,
    ): GuildRoleTierDto

    @PATCH("api/v1/guilds/{guildId}/tiers/{tierId}")
    suspend fun updateGuildTier(
        @Path("guildId") guildId: String,
        @Path("tierId") tierId: String,
        @Body request: UpdateGuildTierRequestDto,
    ): GuildRoleTierDto

    @DELETE("api/v1/guilds/{guildId}/tiers/{tierId}")
    suspend fun deleteGuildTier(
        @Path("guildId") guildId: String,
        @Path("tierId") tierId: String,
    )

    @PATCH("api/v1/guilds/{guildId}/members/{userId}")
    suspend fun updateMemberRole(
        @Path("guildId") guildId: String,
        @Path("userId") userId: String,
        @Body request: UpdateMemberRoleRequestDto,
    )

    @DELETE("api/v1/guilds/{guildId}/members/{userId}")
    suspend fun removeGuildMember(
        @Path("guildId") guildId: String,
        @Path("userId") userId: String,
    )

    @GET("api/v1/guilds/{guildId}/leaderboard")
    suspend fun getGuildLeaderboard(
        @Path("guildId") guildId: String,
        @Query("scope") scope: String = "all_time",
    ): GuildLeaderboardResponseDto

    @GET("api/v1/guilds/{guildId}/feed")
    suspend fun getGuildFeed(
        @Path("guildId") guildId: String,
        @Query("limit") limit: Int = 30,
    ): GuildFeedResponseDto

    // Templates & Competitions
    @GET("api/v1/templates")
    suspend fun getTemplates(
        @Query("guildId") guildId: String? = null,
        @Query("sportCategory") sportCategory: String? = null,
    ): TemplatesResponseDto

    @GET("api/v1/competitions")
    suspend fun getCompetitions(
        @Query("status") status: String? = null,
        @Query("guildId") guildId: String? = null,
    ): CompetitionsResponseDto

    @POST("api/v1/competitions")
    suspend fun createCompetition(@Body request: CreateCompetitionRequestDto): CompetitionSummaryDto

    @POST("api/v1/competitions/preview-xp")
    suspend fun previewXp(@Body request: PreviewXpRequestDto): PreviewXpResponseDto

    @GET("api/v1/competitions/{competitionId}")
    suspend fun getCompetitionDetail(@Path("competitionId") competitionId: String): CompetitionDetailDto

    @DELETE("api/v1/competitions/{competitionId}")
    suspend fun deleteCompetition(@Path("competitionId") competitionId: String)

    @PATCH("api/v1/competitions/{competitionId}/tiebreaker")
    suspend fun setTiebreakerEnabled(
        @Path("competitionId") competitionId: String,
        @Body request: com.guildgain.app.core.network.dto.TiebreakerToggleRequestDto,
    )

    @POST("api/v1/competitions/{competitionId}/tiebreaker/vote")
    suspend fun answerTiebreaker(
        @Path("competitionId") competitionId: String,
        @Body request: com.guildgain.app.core.network.dto.TiebreakerVoteRequestDto,
    )

    @POST("api/v1/competitions/{competitionId}/tiebreaker/suggestion")
    suspend fun suggestTiebreaker(
        @Path("competitionId") competitionId: String,
        @Body request: com.guildgain.app.core.network.dto.TiebreakerSuggestionRequestDto,
    )

    @POST("api/v1/competitions/{competitionId}/join")
    suspend fun joinCompetition(
        @Path("competitionId") competitionId: String,
        @Body request: JoinCompetitionRequestDto = JoinCompetitionRequestDto(),
    ): JoinCompetitionResponseDto

    @POST("api/v1/competitions/{competitionId}/leave")
    suspend fun leaveCompetition(@Path("competitionId") competitionId: String)

    // Activities
    @POST("api/v1/activities/sync")
    suspend fun syncActivities(@Body request: ActivitySyncRequestDto): ActivitySyncResponseDto

    @POST("api/v1/activities/manual")
    suspend fun logManualActivity(@Body request: ManualActivityRequestDto): ManualActivityResponseDto

    // Entries for a past day, which the guild votes on
    @GET("api/v1/log-requests")
    suspend fun getLogRequests(): LogRequestsResponseDto

    @POST("api/v1/log-requests")
    suspend fun sendLogRequest(@Body request: ManualActivityRequestDto): LogRequestDto

    // A JsonObject keeps an explicit null, which takes a vote back.
    @PUT("api/v1/log-requests/{requestId}/vote")
    suspend fun voteOnLogRequest(@Path("requestId") requestId: String, @Body vote: JsonObject): LogRequestDto

    @DELETE("api/v1/log-requests/{requestId}")
    suspend fun withdrawLogRequest(@Path("requestId") requestId: String)

    // Daily challenge posts and the activity feed
    @GET("api/v1/competitions/{competitionId}/day")
    suspend fun getDayStatus(
        @Path("competitionId") competitionId: String,
        @Query("localDate") localDate: String,
        @Query("dayStart") dayStart: String,
        @Query("dayEnd") dayEnd: String,
    ): DayStatusDto

    @POST("api/v1/competitions/{competitionId}/finish-day")
    suspend fun finishDay(
        @Path("competitionId") competitionId: String,
        @Body request: FinishDayRequestDto,
    ): FeedPostDto

    // Daily guild recap
    @GET("api/v1/guilds/{guildId}/recap")
    suspend fun getRecap(
        @Path("guildId") guildId: String,
        @Query("localDate") localDate: String,
        @Query("dayStart") dayStart: String,
        @Query("dayEnd") dayEnd: String,
    ): RecapDto

    @POST("api/v1/guilds/{guildId}/recap/roasts")
    suspend fun roast(@Path("guildId") guildId: String, @Body request: RoastRequestDto): RoastDto

    @DELETE("api/v1/guilds/{guildId}/recap/roasts/{roastId}")
    suspend fun deleteRoast(@Path("guildId") guildId: String, @Path("roastId") roastId: String)

    @GET("api/v1/feed")
    suspend fun getFeed(@Query("before") before: String? = null): FeedResponseDto

    @GET("api/v1/feed/{postId}")
    suspend fun getFeedPost(@Path("postId") postId: String): FeedPostDetailDto

    @POST("api/v1/feed/{postId}/like")
    suspend fun likeFeedPost(@Path("postId") postId: String): LikeSummaryDto

    @DELETE("api/v1/feed/{postId}/like")
    suspend fun unlikeFeedPost(@Path("postId") postId: String): LikeSummaryDto

    @GET("api/v1/feed/{postId}/likes")
    suspend fun getFeedLikes(@Path("postId") postId: String): LikersResponseDto

    @POST("api/v1/feed/{postId}/comments")
    suspend fun addFeedComment(
        @Path("postId") postId: String,
        @Body body: CommentRequestDto,
    ): FeedCommentDto

    @DELETE("api/v1/feed/{postId}/comments/{commentId}")
    suspend fun deleteFeedComment(
        @Path("postId") postId: String,
        @Path("commentId") commentId: String,
    )

    // Social: photos, guild board, suggestions, notifications
    @Multipart
    @POST("api/v1/uploads/photo")
    suspend fun uploadPhoto(@Part file: MultipartBody.Part): PhotoUploadResponseDto

    @GET("api/v1/guilds/{guildId}/posts")
    suspend fun getGuildPosts(@Path("guildId") guildId: String): GuildPostsResponseDto

    @POST("api/v1/guilds/{guildId}/posts")
    suspend fun createGuildPost(
        @Path("guildId") guildId: String,
        @Body request: CreateGuildPostRequestDto,
    ): GuildPostDto

    @PATCH("api/v1/guilds/{guildId}/posts/{postId}")
    suspend fun patchGuildPost(
        @Path("guildId") guildId: String,
        @Path("postId") postId: String,
        @Body request: PatchGuildPostRequestDto,
    )

    @DELETE("api/v1/guilds/{guildId}/posts/{postId}")
    suspend fun deleteGuildPost(
        @Path("guildId") guildId: String,
        @Path("postId") postId: String,
    )

    @GET("api/v1/competitions/{competitionId}/progress-photos")
    suspend fun getProgressPhotos(@Path("competitionId") competitionId: String): ProgressPhotosResponseDto

    @POST("api/v1/competitions/{competitionId}/progress-photos")
    suspend fun createProgressPhoto(
        @Path("competitionId") competitionId: String,
        @Body request: CreateProgressPhotoRequestDto,
    ): CreateProgressPhotoResponseDto

    @GET("api/v1/competitions/{competitionId}/suggestions")
    suspend fun getSuggestions(@Path("competitionId") competitionId: String): StakeSuggestionsResponseDto

    @POST("api/v1/competitions/{competitionId}/suggestions")
    suspend fun createSuggestion(
        @Path("competitionId") competitionId: String,
        @Body request: CreateStakeSuggestionRequestDto,
    ): StakeSuggestionDto

    @POST("api/v1/competitions/{competitionId}/suggestions/{suggestionId}/resolve")
    suspend fun resolveSuggestion(
        @Path("competitionId") competitionId: String,
        @Path("suggestionId") suggestionId: String,
        @Body request: ResolveSuggestionRequestDto,
    )

    @GET("api/v1/notifications")
    suspend fun getNotifications(): NotificationsResponseDto

    @POST("api/v1/notifications/read")
    suspend fun markNotificationsRead()

    @GET("api/v1/activities/me")
    suspend fun getMyActivities(
        @Query("limit") limit: Int = 50,
        @Query("competitionId") competitionId: String? = null,
    ): ActivitiesListResponseDto

    @DELETE("api/v1/activities/{activityId}")
    suspend fun deleteActivity(@Path("activityId") activityId: String)
}
