/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback

import com.blazify.music.extensions.toMediaItem
import com.blazify.music.models.MediaMetadata
import com.blazify.music.playback.queues.Queue
import com.blazify.music.playback.queues.RadioPicks
import com.blazify.music.playback.queues.dropRadioClips
import com.blazify.music.playback.queues.newOnly
import com.blazify.music.playback.queues.withoutRepeats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class RadioPicksTest {
    private fun song(
        id: String,
        title: String = id,
        seconds: Int = 240,
    ) = MediaMetadata(id = id, title = title, artists = emptyList(), duration = seconds).toMediaItem()

    @Test
    fun `trending versions and one-minute cuts after a full song are clips`() {
        assertTrue(RadioPicks.isClip("Tere Sang Yaara (Trending Version)", 240, 300))
        assertTrue(RadioPicks.isClip("Some song - TRENDING VERSION", null, -1))
        assertTrue(RadioPicks.isClip("Kesariya", 63, 300))
        assertFalse(RadioPicks.isClip("Kesariya", 63, 100)) // the seed is short itself
        assertFalse(RadioPicks.isClip("Kesariya", 95, 300))
        assertFalse(RadioPicks.isClip("Kesariya", -1, 300)) // unknown length is not a clip
        assertFalse(RadioPicks.isClip("Kesariya", 0, 300))
    }

    /** Today's phone test: 5 of 9 songs after "Tere Sang Yaara" were 1:03–1:44 cuts. */
    @Test
    fun `clips leave a refill when enough songs remain`() {
        val page =
            listOf(
                song("a", seconds = 63), song("b", seconds = 250), song("c", title = "X (Trending Version)", seconds = 104),
                song("d", seconds = 280), song("e", seconds = 75), song("f", seconds = 300), song("g", seconds = 210),
                song("h", seconds = 80), song("i", seconds = 260), song("j", seconds = 245),
            )
        val kept = page.dropRadioClips(seedDurationSec = 290)
        assertEquals(listOf("b", "d", "f", "g", "i", "j"), kept.map { it.mediaId })
    }

    @Test
    fun `clips stay when dropping them would leave fewer than five songs`() {
        val page = listOf(song("a", seconds = 63), song("b"), song("c"), song("d"), song("e", seconds = 70))
        assertEquals(page, page.dropRadioClips(seedDurationSec = 290))
    }

    @Test
    fun `the tapped song stays even when it is a clip`() {
        val items = listOf(song("tapped", title = "Hook (Trending Version)", seconds = 60)) + (1..6).map { song("s$it") } + song("clip", seconds = 50)
        val status = Queue.Status(title = null, items = items, mediaItemIndex = 0).dropRadioClips(seedDurationSec = 60)
        // The seed is a clip itself (60 s): short songs after it are fine, but the title rule holds for the rest.
        assertEquals("tapped", status.items[status.mediaItemIndex].mediaId)
        assertTrue(status.items.any { it.mediaId == "clip" })
    }

    @Test
    fun `the index follows the tapped song when clips before it go`() {
        val items = listOf(song("c1", seconds = 40), song("c2", seconds = 41), song("tapped")) + (1..6).map { song("s$it") }
        val status = Queue.Status(title = null, items = items, mediaItemIndex = 2).dropRadioClips(seedDurationSec = 240)
        assertEquals(listOf("tapped") + (1..6).map { "s$it" }, status.items.map { it.mediaId })
        assertEquals(0, status.mediaItemIndex)
    }

    @Test
    fun `a refill brings each song once and nothing already queued`() {
        val page = listOf(song("a"), song("b"), song("a"), song("queued"), song("c"), song("b"))
        assertEquals(listOf("a", "b", "c"), page.newOnly(setOf("queued")).map { it.mediaId })
    }

    @Test
    fun `a radio's first page loses its repeats but keeps the tapped song in place`() {
        val items = listOf(song("x"), song("tapped"), song("a"), song("x"), song("tapped"), song("b"), song("a"))
        val status = Queue.Status(title = null, items = items, mediaItemIndex = 1).withoutRepeats()
        assertEquals(listOf("x", "tapped", "a", "b"), status.items.map { it.mediaId })
        assertEquals(1, status.mediaItemIndex)
    }
}
