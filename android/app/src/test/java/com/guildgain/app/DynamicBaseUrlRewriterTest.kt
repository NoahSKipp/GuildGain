package com.guildgain.app.core.network

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Test

class DynamicBaseUrlRewriterTest {

    @Test
    fun `rewrites request to custom HTTPS domain preserving path and query`() {
        val original = "https://placeholder.local/api/v1/competitions?status=ACTIVE".toHttpUrl()
        val configured = "https://guildgain.homelab.dev/".toHttpUrl()

        val result = rewriteUrlToBase(original, configured)
        assertEquals("https://guildgain.homelab.dev/api/v1/competitions?status=ACTIVE", result.toString())
    }

    @Test
    fun `rewrites request to LAN IP and custom port`() {
        val original = "https://guildgain.yourdomain.com/api/v1/me".toHttpUrl()
        val configured = "http://192.168.1.50:8080/".toHttpUrl()

        val result = rewriteUrlToBase(original, configured)
        assertEquals("http://192.168.1.50:8080/api/v1/me", result.toString())
    }

    @Test
    fun `prepends reverse-proxy subpath prefix without duplicating it`() {
        val original = "https://guildgain.yourdomain.com/api/v1/guilds?limit=10".toHttpUrl()
        val configured = "https://homelab.example/guildgain/".toHttpUrl()

        val firstPass = rewriteUrlToBase(original, configured)
        assertEquals("https://homelab.example/guildgain/api/v1/guilds?limit=10", firstPass.toString())

        val secondPass = rewriteUrlToBase(firstPass, configured)
        assertEquals("https://homelab.example/guildgain/api/v1/guilds?limit=10", secondPass.toString())
    }
}
