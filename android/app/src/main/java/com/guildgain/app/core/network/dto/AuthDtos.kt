package com.guildgain.app.core.network.dto

import kotlinx.serialization.Serializable

@Serializable
data class ServerConfigResponseDto(
    val appName: String = "GuildGain",
    val serverName: String = "GuildGain",
    val setupRequired: Boolean = false,
    val authMode: String = "LOCAL_AND_OIDC",
    val oidcEnabled: Boolean = false,
    val localAuthEnabled: Boolean = true,
    val publicBaseUrl: String = "",
    val authentikIssuerUrl: String? = null,
    val authentikClientId: String? = null,
    val authentikAndroidClientId: String? = null,
    val webRedirectUri: String? = null,
    val androidRedirectUri: String? = null,
    val apkDownloadUrl: String? = null,
)

@Serializable
data class LocalLoginRequestDto(
    val username: String,
    val password: String,
)

@Serializable
data class LocalRegisterRequestDto(
    val username: String,
    val displayName: String,
    val password: String,
    val email: String? = null,
)

@Serializable
data class LocalAuthResponseDto(
    val accessToken: String,
    val refreshToken: String? = null,
    val expiresIn: Long = 2592000L,
    val tokenType: String = "Bearer",
    val user: UserDto? = null,
)
