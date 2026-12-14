/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback

import com.blazify.music.playback.queues.QueueSideList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueSideListTest {
    @Test
    fun `a new queue empties the old album's similar songs`() {
        val similar = QueueSideList<String>()
        assertTrue(similar.fill(similar.ticket(), listOf("nepaliAlbumMix1", "nepaliAlbumMix2")))
        similar.newQueue()
        assertEquals(emptyList<String>(), similar.items.value)
    }

    @Test
    fun `a late answer for an old album does not land in a newer queue`() {
        val similar = QueueSideList<String>()
        val albumTicket = similar.ticket()
        similar.newQueue() // a song is tapped in Search before the album's list arrives
        assertFalse(similar.fill(albumTicket, listOf("nepaliAlbumMix1")))
        assertEquals(emptyList<String>(), similar.items.value)
    }

    @Test
    fun `the album that asked keeps its similar songs`() {
        val similar = QueueSideList<String>()
        // The album page asks right as its queue starts; the fetch takes its ticket after that.
        similar.newQueue()
        val ticket = similar.ticket()
        assertTrue(similar.fill(ticket, listOf("albumMix1", "albumMix2")))
        assertEquals(listOf("albumMix1", "albumMix2"), similar.items.value)
    }
}
