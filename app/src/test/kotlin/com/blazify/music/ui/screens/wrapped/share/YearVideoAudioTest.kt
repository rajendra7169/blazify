/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped.share

import androidx.media3.common.util.UnstableApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** The soundtrack must carry each song's samples through unchanged: no dropped or doubled samples. */
@UnstableApi
class YearVideoAudioTest {
    private fun tone(
        rate: Int,
        seconds: Float,
        hz: Double = 1000.0,
    ): FloatArray {
        val n = (rate * seconds).toInt()
        return FloatArray(n * 2) { i -> (.5 * sin(2 * PI * hz * (i / 2) / rate)).toFloat() }
    }

    @Test
    fun sameRateIsAnExactCopy() {
        val src = tone(48_000, 2f)
        val out = FloatArray(48_000 * 2)
        YearVideoAudio.place(src, src.size / 2, 48_000, 12_345.4, out, 48_000)
        for (q in 0 until 48_000) assertEquals(src[(12_345 + q) * 2], out[q * 2], 0f)
    }

    @Test
    fun otherRatesComeOutAsTheSameCleanTone() {
        val src = tone(44_100, 2f)
        val out = FloatArray(48_000 * 2)
        YearVideoAudio.place(src, src.size / 2, 44_100, 1_000.0, out, 48_000)
        var worst = 0.0
        for (q in 0 until 48_000) {
            val expected = .5 * sin(2 * PI * 1000.0 * (1_000.0 + q * 44_100.0 / 48_000) / 44_100)
            worst = maxOf(worst, abs(expected - out[q * 2]))
        }
        // Under -60 dB of error against a full-scale tone.
        assertTrue("worst error $worst", worst < 1e-3)
    }

    @Test
    fun limiterLeavesNormalLevelsAlone() {
        for (x in listOf(-.8f, -.3f, 0f, .5f, .8f)) assertEquals(x, YearVideoAudio.limit(x), 0f)
        assertTrue(YearVideoAudio.limit(3f) <= 1f)
        assertTrue(YearVideoAudio.limit(-3f) >= -1f)
    }
}
