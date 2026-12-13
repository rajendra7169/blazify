/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.lyricvideo

import com.blazify.music.lyrics.LyricsEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EstimatedLyricsTest {
    // Plain lyrics as the lyrics screen holds them: stand-in times far past the song's end.
    private fun plain(vararg text: String) = text.mapIndexed { i, t -> LyricsEntry(1_000_000L + i, t) }

    private val song = plain("मखमली पछ्यौरीले", "साना मुहार छोपेको", "~~~", "लाग्दछ बादलभित्र", "जून लुकेको", "हो हो हो")

    @Test
    fun linesAreSpreadInsideTheSongInOrder() {
        val timed = LyricClip.estimated(song, 361_000L)
        assertNotNull(timed)
        timed!!
        assertEquals(song.size, timed.size)
        assertEquals(song.map { it.text }, timed.map { it.text })
        assertTrue(timed.first().time >= 361_000L * 0.08 - 1)
        assertTrue(timed.all { it.time in 1 until 361_000L })
        assertTrue(timed.zipWithNext().all { (a, b) -> a.time <= b.time })
        assertTrue(LyricClip.synced(timed))
    }

    @Test
    fun aVideoCanBeMadeFromThem() {
        val timed = LyricClip.estimated(song, 361_000L)!!
        val clip = LyricClip.of(timed, listOf(0, 1), 361_000L)
        assertNotNull(clip)
        assertTrue(clip!!.endMs <= 361_000L)
        assertTrue(clip.lines.isNotEmpty())
    }

    @Test
    fun tooShortOrTooFewLinesGiveNothing() {
        assertNull(LyricClip.estimated(song, 20_000L))
        assertNull(LyricClip.estimated(plain("one", "two", "three"), 200_000L))
    }
}
