package com.guildgain.app.core.auth

import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Tells the server where this phone is, so the person's days start at their own midnight. */
fun Request.withTimezone(zone: ZoneId = ZoneId.systemDefault()): Request =
    newBuilder().header("X-Timezone", zone.id).build()

@Singleton
class AuthInterceptor @Inject constructor(
    private val authManager: AuthManager,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val path = original.url.encodedPath
        if (
            original.header("Authorization") != null ||
            path.endsWith("/api/v1/config") ||
            path.contains("/api/v1/auth/local/")
        ) {
            return chain.proceed(original)
        }

        val token = runBlocking { authManager.getFreshAccessToken() }
        val request = if (!token.isNullOrBlank()) {
            original.withTimezone().newBuilder()
                .header("Authorization", "Bearer $token")
                .build()
        } else {
            original
        }
        return chain.proceed(request)
    }
}
