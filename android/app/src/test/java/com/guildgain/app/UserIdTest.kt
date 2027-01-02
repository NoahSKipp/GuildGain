package com.guildgain.app

import com.guildgain.app.core.database.CachedUserEntity
import com.guildgain.app.core.database.GuildGainDao
import com.guildgain.app.core.network.GuildGainApi
import com.guildgain.app.core.network.dto.MeResponseDto
import com.guildgain.app.data.repository.GuildGainRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class UserIdTest {

    private val api = mockk<GuildGainApi>()
    private val dao = mockk<GuildGainDao>(relaxed = true)

    private fun repository() = GuildGainRepository(mockk(), api, dao, mockk(), mockk(), mockk())

    @Test
    fun `the saved account answers without asking the server`() = runTest {
        val saved = mockk<CachedUserEntity> { every { id } returns "alex" }
        every { dao.observeUser() } returns flowOf(saved)

        assertEquals("alex", repository().getMyUserId().getOrThrow())
        coVerify(exactly = 0) { api.getMe() }
    }

    @Test
    fun `with nothing saved the server is asked`() = runTest {
        every { dao.observeUser() } returns flowOf(null)
        val me = mockk<MeResponseDto> { every { user.id } returns "morgan" }
        coEvery { api.getMe() } returns me

        assertEquals("morgan", repository().getMyUserId().getOrThrow())
    }
}
