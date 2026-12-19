package com.guildgain.app

import com.guildgain.app.core.auth.normalizeServerBaseUrl
import org.junit.Assert.assertEquals
import org.junit.Test

class ServerUrlNormalizerTest {
    @Test
    fun addsHttpsForPublicDomainsAndTrailingSlash() {
        assertEquals(
            "https://guildgain.example.com/",
            normalizeServerBaseUrl("guildgain.example.com"),
        )
        assertEquals(
            "https://guildgain.example.com/",
            normalizeServerBaseUrl("  https://guildgain.example.com/  "),
        )
    }

    @Test
    fun addsHttpForLocalAndLanAddresses() {
        assertEquals(
            "http://192.168.1.50:8080/",
            normalizeServerBaseUrl("192.168.1.50:8080"),
        )
        assertEquals(
            "http://localhost:8080/",
            normalizeServerBaseUrl("localhost:8080"),
        )
        assertEquals(
            "http://guildgain.local/",
            normalizeServerBaseUrl("guildgain.local"),
        )
    }

    @Test
    fun preservesSubpaths() {
        assertEquals(
            "https://homelab.example.com/guildgain/",
            normalizeServerBaseUrl("homelab.example.com/guildgain"),
        )
    }

    @Test
    fun returnsEmptyForBlankInput() {
        assertEquals("", normalizeServerBaseUrl("   "))
    }
}
