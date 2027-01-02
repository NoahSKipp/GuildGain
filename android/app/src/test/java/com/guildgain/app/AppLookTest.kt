package com.guildgain.app

import com.guildgain.app.core.auth.TokenStorage
import com.guildgain.app.core.prefs.AppLook
import com.guildgain.app.core.prefs.AppSettingsStore
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Test

class AppLookTest {
    @Test
    fun `phones without a stored choice keep the current look`() {
        assertEquals(listOf(AppLook.MONO, AppLook.MONO, AppLook.SLATE), listOf(null, "?", "slate").map(AppLook::fromRaw))
    }

    @Test
    fun `picking a look shows at once and is kept`() {
        val storage = mockk<TokenStorage>(relaxed = true)
        every { storage.getLook() } returns null
        val store = AppSettingsStore(storage)
        store.setLook(AppLook.SLATE)
        assertEquals(AppLook.SLATE, store.settings.value.look)
        verify { storage.setLook("SLATE") }
    }
}
