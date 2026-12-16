/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback

import com.blazify.innertube.models.WatchEndpoint
import com.blazify.music.playback.queues.ListQueue
import com.blazify.music.playback.queues.Queue
import com.blazify.music.playback.queues.RadioSession
import com.blazify.music.playback.queues.SavedQueueRadio
import com.blazify.music.playback.queues.YouTubeQueue
import com.blazify.music.playback.queues.isBlazifyPick
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedQueueRadioTest {
    private val ids = listOf("oleOle", "kumarSanu1", "uditAlka2", "abhijeet3")

    private fun session() =
        RadioSession("oleOle", 300).apply {
            noteQueued(ids, fromRadioOf = "oleOle")
            noteRadioStarted("oleOle")
            notePlayed("kumarSanu1")
            noteLiked("uditAlka2")
        }

    @Test
    fun `the radio and its seed come back after a restart`() {
        val queue = YouTubeQueue(WatchEndpoint(videoId = "oleOle", playlistId = "RDAMVMoleOle"))
        val saved = SavedQueueRadio.of(ids, queue, session())!!
        val back = SavedQueueRadio.decode(saved.encode())!!
        assertEquals(saved, back)
        assertTrue(back.belongsTo(ids))
        assertEquals("RDAMVMoleOle", back.endpoint!!.playlistId)

        val restored = RadioSession.restore(back.session!!)
        assertEquals("oleOle", restored.seedId)
        assertEquals(300, restored.seedDurationSec)
        assertTrue(restored.radioStarted("oleOle"))
        assertEquals(1, restored.generationOf("kumarSanu1"))
        // Same order as before the restart: the liked song first, the used seed last.
        assertEquals(session().anchorsToTry(), restored.anchorsToTry())
        assertEquals(listOf("uditAlka2", "kumarSanu1", "oleOle"), restored.anchorsToTry())
    }

    @Test
    fun `a file written for another queue is not used`() {
        val saved = SavedQueueRadio.of(ids, ListQueue(items = emptyList()), session())!!
        assertFalse(saved.belongsTo(ids + "oneMore"))
        assertFalse(saved.belongsTo(listOf("other") + ids.drop(1)))
        assertNull(saved.endpoint) // a list has no radio to page, only its seed
    }

    @Test
    fun `nothing is saved for a plain list with no seed`() {
        assertNull(SavedQueueRadio.of(ids, ListQueue(items = emptyList()), null))
        assertNull(SavedQueueRadio.of(emptyList(), YouTubeQueue(WatchEndpoint(videoId = "x")), null))
    }

    @Test
    fun `a damaged file is ignored`() {
        assertNull(SavedQueueRadio.decode("{\"firstId\": 3"))
    }

    @Test
    fun `a restored queue opens with its saved songs and still knows its radio`() {
        val status = Queue.Status(title = "t", items = emptyList(), mediaItemIndex = 2, position = 5_000)
        val queue = YouTubeQueue.restored(WatchEndpoint(videoId = "abhijeet3", playlistId = "RDAMVMoleOle"), "CONT", status)
        assertEquals("oleOle", queue.radioOf)
        assertTrue(queue.hasNextPage())
        assertEquals("CONT", queue.savedContinuation)
        assertEquals(status, runBlocking { queue.getInitialStatus() })
    }

    @Test
    fun `radios and mixes are Blazify's picks, a playlist played through the same queue is not`() {
        assertTrue(YouTubeQueue(WatchEndpoint(videoId = "oleOle")).isBlazifyPick())
        assertTrue(YouTubeQueue(WatchEndpoint(videoId = "oleOle", playlistId = "RDAMVMoleOle")).isBlazifyPick())
        assertTrue(YouTubeQueue(WatchEndpoint(videoId = "x", playlistId = "RDTMAK5uy_supermix")).isBlazifyPick())
        assertFalse(YouTubeQueue(WatchEndpoint(playlistId = "PLsomeonesPlaylist")).isBlazifyPick())
        assertFalse(YouTubeQueue(WatchEndpoint(videoId = "x", playlistId = "OLAK5uy_album")).isBlazifyPick())
        assertFalse(ListQueue(items = emptyList()).isBlazifyPick())
    }
}
