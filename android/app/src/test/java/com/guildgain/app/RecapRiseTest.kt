package com.guildgain.app

import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.snapshots.Snapshot
import com.guildgain.app.ui.recap.awaitRisen
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The recap's day must not start playing while its card is still sliding up. */
@OptIn(ExperimentalCoroutinesApi::class)
class RecapRiseTest {

    @Test
    fun `waits until the card is all the way up`() = runTest {
        val rise = mutableFloatStateOf(0f)
        var ready = false
        val waiting = launch {
            awaitRisen { rise.floatValue }
            ready = true
        }
        runCurrent()

        rise.floatValue = 0.9f
        Snapshot.sendApplyNotifications()
        runCurrent()
        assertFalse(ready)

        rise.floatValue = 1f
        Snapshot.sendApplyNotifications()
        runCurrent()
        assertTrue(ready)
        waiting.cancel()
    }
}
