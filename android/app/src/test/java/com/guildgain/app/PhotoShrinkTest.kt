package com.guildgain.app

import com.guildgain.app.core.media.MAX_PHOTO_SIDE
import com.guildgain.app.core.media.needsShrink
import com.guildgain.app.core.media.sampleSizeFor
import com.guildgain.app.core.media.scaledSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoShrinkTest {

    @Test
    fun `a camera photo is scaled to fit, keeping its shape`() {
        assertEquals(1600 to 1200, scaledSize(4000, 3000))
        assertEquals(1200 to 1600, scaledSize(3000, 4000))
    }

    @Test
    fun `a small picture is never enlarged`() {
        assertEquals(800 to 600, scaledSize(800, 600))
    }

    @Test
    fun `a very thin picture keeps at least one pixel`() {
        assertEquals(MAX_PHOTO_SIDE to 1, scaledSize(20_000, 2))
    }

    @Test
    fun `decoding skips pixels but never goes below the target`() {
        assertEquals(1, sampleSizeFor(3000, 2000))
        assertEquals(2, sampleSizeFor(4000, 3000))
        assertEquals(4, sampleSizeFor(8000, 6000))
    }

    @Test
    fun `only pictures that are small and in an accepted format are sent as they are`() {
        assertFalse(needsShrink("image/jpeg", 300_000, 1200, 900))
        assertTrue(needsShrink("image/jpeg", 300_000, 4000, 3000))
        assertTrue(needsShrink("image/png", 3_000_000, 1200, 900))
        assertTrue(needsShrink("image/heic", 300_000, 1200, 900))
    }
}
