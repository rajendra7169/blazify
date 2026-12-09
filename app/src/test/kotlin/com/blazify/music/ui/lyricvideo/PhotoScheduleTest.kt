/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.lyricvideo

import com.blazify.music.ui.screens.wrapped.share.VideoLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

class PhotoScheduleTest {
    private fun line(start: Float) = VideoLine("la la", start, start + 2f, emptyList())

    private val lines = listOf(line(.7f), line(3.2f), line(6.1f), line(9.4f))

    // A beat every half second, the ones on the bar stronger.
    private val beats = (1 until 24).map { Beat(it * .5f, if (it % 4 == 0) 1f else .5f) }

    @Test
    fun `every change lands on a beat`() {
        val (cuts, _) = schedule(lines, 12f, 5, beats)
        for (c in cuts.drop(1).dropLast(1)) assertTrue("cut at $c", beats.any { abs(it.t - c) < .001f })
    }

    @Test
    fun `without beats changes fall on lines where they can`() {
        val (cuts, _) = schedule(lines, 12f, 4)
        assertTrue(cuts.any { abs(it - 3.2f) < .001f } || cuts.any { abs(it - 6.1f) < .001f })
    }

    @Test
    fun `every photo gets a turn and no two in a row are the same`() {
        val (_, pick) = schedule(lines, 12f, 6, beats)
        assertEquals((0 until 6).toSet(), pick.toSet())
        for (i in 1 until pick.size) assertTrue(pick[i] != pick[i - 1])
    }

    @Test
    fun `no photo is held much longer than three seconds`() {
        val (cuts, _) = schedule(listOf(line(.7f)), 30f, 3, beats)
        for (i in 1 until cuts.size) assertTrue("${cuts[i - 1]}..${cuts[i]}", cuts[i] - cuts[i - 1] <= 3.2f * 1.45f + .01f)
    }

    @Test
    fun `one photo or none never changes`() {
        assertEquals(2, schedule(lines, 12f, 1, beats).first.size)
        assertEquals(2, schedule(lines, 12f, 0, beats).first.size)
    }

    @Test
    fun `finds the kicks of a simple drum loop`() {
        val rate = 48_000
        val seconds = 6
        val pcm = ShortArray(rate * seconds * 2)
        val kicks = (0 until 12).map { .25f + it * .5f }
        for (k in kicks) {
            val at = (k * rate).toInt()
            for (i in 0 until rate / 8) {
                val v = (sin(2 * PI * 60 * i / rate) * exp(-i / (rate * .04)) * 20_000).toInt().toShort()
                pcm[(at + i) * 2] = v
                pcm[(at + i) * 2 + 1] = v
            }
        }
        val found = LyricBeats.find(pcm, rate)
        val hit = kicks.drop(1).count { k -> found.any { abs(it.t - k) < .06f } }
        assertTrue("found ${found.map { it.t }}", hit >= 9)
    }

    @Test
    fun `photos share the time equally, each once and in order`() {
        val (cuts, pick) = evenSchedule(lines, 30f, 3)
        assertEquals(listOf(0, 1, 2), pick.toList())
        assertEquals(4, cuts.size)
        assertEquals(30f, cuts.last())
        // Without beats or lines close by, each gets exactly a third.
        assertEquals(10f, cuts[1], .61f)
        assertEquals(20f, cuts[2], .61f)
    }

    @Test
    fun `an equal share moves onto a beat close by`() {
        val (cuts, _) = evenSchedule(lines, 11.8f, 2, beats)
        // Half of 11.8 s is 5.9 s; the strong beat at 6 s is in reach.
        assertEquals(6f, cuts[1], .001f)
    }

    @Test
    fun `one photo stays the whole time`() {
        val (cuts, pick) = evenSchedule(lines, 12f, 1, beats)
        assertEquals(listOf(0f, 12f), cuts.toList())
        assertEquals(listOf(0), pick.toList())
    }

    @Test
    fun `many photos in a short clip still each get a turn in order`() {
        val (cuts, pick) = evenSchedule(lines, 6f, 10, beats)
        assertEquals((0 until 10).toList(), pick.toList())
        for (i in 1 until cuts.size) assertTrue(cuts[i] > cuts[i - 1])
    }
}
