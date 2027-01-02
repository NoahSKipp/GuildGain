package com.guildgain.app

import com.guildgain.app.core.auth.withTimezone
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId

class TimezoneHeaderTest {
    @Test
    fun `sends the phone's zone`() {
        val request = Request.Builder().url("https://example.test/api/v1/activities/me").build()
        assertEquals("Europe/Berlin", request.withTimezone(ZoneId.of("Europe/Berlin")).header("X-Timezone"))
    }
}
