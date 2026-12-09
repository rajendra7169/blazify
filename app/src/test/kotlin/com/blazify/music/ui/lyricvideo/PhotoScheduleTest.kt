/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.lyricvideo

import com.blazify.music.ui.screens.wrapped.share.VideoLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoScheduleTest {
    private fun line(start: Float) = VideoLine("la la", start, start + 2f, emptyList())

    private val lines = listOf(line(.7f), line(3.2f), line(6.1f), line(9.4f))

    @Test
    fun `cuts land on the lines`() {
        val (cuts, _) = schedule(lines, 12f, 4)
        assertEquals(0f, cuts.first())
        assertEquals(12f, cuts.last())
        listOf(3.2f, 6.1f, 9.4f).forEach { s -> assertTrue("cut at $s", cuts.any { kotlin.math.abs(it - (s - .02f)) < .001f }) }
    }

    @Test
    fun `every photo gets a turn and no two in a row are the same`() {
        val (_, pick) = schedule(lines, 12f, 7)
        assertEquals((0 until 7).toSet(), pick.toSet())
        for (i in 1 until pick.size) assertTrue(pick[i] != pick[i - 1])
    }

    @Test
    fun `no picture is held longer than four and a half seconds`() {
        val (cuts, _) = schedule(listOf(line(.7f)), 30f, 2)
        for (i in 1 until cuts.size) assertTrue(cuts[i] - cuts[i - 1] <= 4.5f)
    }

    @Test
    fun `without photos the cover stays the whole time`() {
        val (cuts, pick) = schedule(lines, 12f, 0)
        assertTrue(pick.all { it == 0 })
        assertEquals(12f, cuts.last())
    }
}
