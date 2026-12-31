package com.guildgain.app

import com.guildgain.app.core.network.dto.NotificationDto
import com.guildgain.app.core.notifications.planNotifications
import com.guildgain.app.core.notifications.validPostId
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationPlanTest {

    private fun note(minute: Int, read: Boolean = false) = NotificationDto(
        id = "n$minute",
        type = "POST_LIKE",
        title = "New like",
        body = "Alex liked your post",
        read = read,
        createdAt = "2026-12-31T10:%02d:00.000Z".format(minute),
    )

    @Test
    fun `the first check only notes where to start`() {
        val plan = planNotifications(listOf(note(2), note(1)), shownUpTo = null)
        assertEquals(emptyList<NotificationDto>(), plan.show)
        assertEquals(note(2).createdAt, plan.shownUpTo)
    }

    @Test
    fun `an empty first check still counts as a start`() {
        val start = planNotifications(emptyList(), shownUpTo = null).shownUpTo
        assertEquals(listOf("n1"), planNotifications(listOf(note(1)), start).show.map { it.id })
    }

    @Test
    fun `only unread ones newer than the last check are shown, oldest first`() {
        val items = listOf(note(4), note(3, read = true), note(2), note(1))
        val plan = planNotifications(items, shownUpTo = note(1).createdAt)
        assertEquals(listOf("n2", "n4"), plan.show.map { it.id })
        assertEquals(note(4).createdAt, plan.shownUpTo)
    }

    @Test
    fun `a flood shows the newest five`() {
        val plan = planNotifications((9 downTo 1).map { note(it) }, shownUpTo = "")
        assertEquals(listOf("n5", "n6", "n7", "n8", "n9"), plan.show.map { it.id })
    }

    @Test
    fun `the start point never moves backwards`() {
        // The newest one was deleted, for instance a comment that was taken back.
        val plan = planNotifications(listOf(note(1)), shownUpTo = note(3).createdAt)
        assertEquals(note(3).createdAt, plan.shownUpTo)
        assertEquals(emptyList<NotificationDto>(), plan.show)
    }

    @Test
    fun `a new roast is shown and still knows its guild`() {
        val roast = note(2).copy(
            type = "ROAST",
            data = buildJsonObject { put("guildId", "g1") },
        )
        val plan = planNotifications(listOf(roast), shownUpTo = note(1).createdAt)
        assertEquals("g1", plan.show.single().recapGuildId)
    }

    @Test
    fun `only a real post id is opened`() {
        val id = "0b8e6f0e-1c2d-4a5b-9c3d-2f1e0a9b8c7d"
        assertEquals(id, validPostId(id))
        assertNull(validPostId(null))
        assertNull(validPostId("../settings"))
    }
}
