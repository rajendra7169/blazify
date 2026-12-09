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

class LyricClipTest {
    /** A line every 4 s from 10 s on, like an ordinary verse. */
    private val song = (0 until 30).map { LyricsEntry(10_000L + it * 4_000L, "line number $it") }

    @Test
    fun startsJustBeforeTheFirstPickedLineAndEndsAfterTheLast() {
        val c = LyricClip.of(song, listOf(3, 5), 200_000)
        assertNotNull(c)
        c!!
        assertEquals(22_000L - LyricClip.LEAD_MS, c.startMs)
        // Ends when the line after the last pick starts, plus the tail.
        assertEquals(34_000L + LyricClip.TAIL_MS, c.endMs)
        // The line in between comes too.
        assertEquals(listOf(3, 4, 5), c.lines)
    }

    @Test
    fun aLongPickIsCutToThirtySeconds() {
        val c = LyricClip.of(song, listOf(0, 20), 200_000)!!
        assertTrue(c.endMs - c.startMs <= LyricClip.MAX_MS)
        assertTrue(c.lines.isNotEmpty())
        assertTrue(song[c.lines.last()].time < c.startMs + LyricClip.MAX_MS)
    }

    @Test
    fun aShortPickRunsOnToSixSeconds() {
        val quick = (0 until 10).map { LyricsEntry(5_000L + it * 1_000L, "quick $it") }
        val c = LyricClip.of(quick, listOf(2), 100_000)!!
        assertEquals(LyricClip.MIN_MS, c.endMs - c.startMs)
    }

    @Test
    fun neverRunsPastTheSong() {
        val c = LyricClip.of(song, listOf(29), 128_000)!!
        assertTrue(c.endMs <= 128_000)
    }

    @Test
    fun lyricsWithoutTimesMakeNoClip() {
        val plain = (0 until 10).map { LyricsEntry(0L, "plain $it") }
        assertNull(LyricClip.of(plain, listOf(1, 2), 100_000))
    }

    @Test
    fun standInTimesPastTheSongMakeNoClip() {
        // Plain lyrics carry times like these: past a six-minute song's end.
        val plain = (0 until 10).map { LyricsEntry(1_000_000L + it, "plain $it") }
        assertNull(LyricClip.of(plain, listOf(4, 5), 362_000))
    }

    @Test
    fun blankLinesAreLeftOut() {
        val withGap = song.toMutableList().also { it[4] = LyricsEntry(it[4].time, "♪") }
        val c = LyricClip.of(withGap, listOf(3, 5), 200_000)!!
        assertEquals(listOf(3, 5), c.lines)
    }

    @Test
    fun aSetLengthRunsThatLongFromTheFirstPickWithEveryLineInIt() {
        val c = LyricClip.of(song, listOf(3), 200_000, ClipLength.S60.ms)!!
        assertEquals(22_000L - LyricClip.LEAD_MS, c.startMs)
        assertEquals(c.startMs + 60_000L, c.endMs)
        assertEquals(3, c.lines.first())
        // Every line that starts at least a second before the end.
        assertTrue(c.lines.all { song[it].time < c.endMs - 1_000 })
        assertEquals(15, c.lines.size)
    }

    @Test
    fun aSetLengthStopsAtTheSongsEnd() {
        val c = LyricClip.of(song, listOf(27), 130_000, ClipLength.S30.ms)!!
        assertEquals(130_000L, c.endMs)
    }
}
