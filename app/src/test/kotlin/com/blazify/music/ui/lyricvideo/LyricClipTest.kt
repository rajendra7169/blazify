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

    @Test
    fun aChosenPartShowsTheLinesSungInIt() {
        // 1:32 to 1:55 of the song: lines start every 4 s from 10 s on.
        val c = LyricClip.range(song, 92_000, 115_000, 200_000)!!
        assertEquals(92_000L, c.startMs)
        assertEquals(115_000L, c.endMs)
        // The line still being sung at 1:32 (started 1:30) counts; one starting at 1:54 does not.
        assertEquals(song.indices.filter { song[it].time in 90_000L..110_000L }, c.lines)
    }

    @Test
    fun aChosenPartWithNoWordsMakesNoClip() {
        assertNull(LyricClip.range(song, 0, 8_000, 200_000))
    }

    @Test
    fun aChosenPartStopsAtTheSongsEnd() {
        val c = LyricClip.range(song, 120_000, 180_000, 130_000)!!
        assertEquals(130_000L, c.endMs)
    }

    @Test
    fun customLengthOnlyCountsWithBothEnds() {
        assertNull(ClipEdits(length = ClipLength.CUSTOM).range)
        assertEquals(1_000L to 9_000L, ClipEdits(length = ClipLength.CUSTOM, fromMs = 1_000, toMs = 9_000).range)
        assertNull(ClipEdits(length = ClipLength.S30, fromMs = 1_000, toMs = 9_000).range)
    }
}
