package com.guildgain.app.core.network

import com.guildgain.app.core.auth.TokenStorage
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pure helper rewriting an outgoing Retrofit HttpUrl onto a user-configured base URL
 * (scheme, host, port, and optional reverse-proxy subpath prefix without duplication).
 */
fun rewriteUrlToBase(originalUrl: HttpUrl, configuredBaseUrl: HttpUrl): HttpUrl {
    val prefixSegments = configuredBaseUrl.pathSegments.filter { it.isNotBlank() }
    val originalSegments = originalUrl.pathSegments

    val alreadyPrefixed = prefixSegments.isNotEmpty() &&
        originalSegments.size >= prefixSegments.size &&
        originalSegments.take(prefixSegments.size) == prefixSegments

    val builder = originalUrl.newBuilder()
        .scheme(configuredBaseUrl.scheme)
        .host(configuredBaseUrl.host)
        .port(configuredBaseUrl.port)

    if (prefixSegments.isNotEmpty() && !alreadyPrefixed) {
        val mergedPath = (prefixSegments + originalSegments.filter { it.isNotBlank() }).joinToString("/")
        builder.encodedPath("/$mergedPath")
    }

    return builder.build()
}

@Singleton
class DynamicBaseUrlInterceptor @Inject constructor(
    private val tokenStorage: TokenStorage,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val configuredBase = tokenStorage.getApiBaseUrl().toHttpUrlOrNull()
        val updatedRequest = if (configuredBase != null) {
            val rewrittenUrl = rewriteUrlToBase(original.url, configuredBase)
            original.newBuilder().url(rewrittenUrl).build()
        } else {
            original
        }
        return chain.proceed(updatedRequest)
    }
}
