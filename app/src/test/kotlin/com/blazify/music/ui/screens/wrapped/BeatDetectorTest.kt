/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

class BeatDetectorTest {
    private val rate = 48_000

    /** 120 BPM: a 60 Hz kick every 500 ms, hi-hats on the eighths, a held 440 Hz tone throughout. */
    private fun song(
        seconds: Int,
        kicks: Boolean = true,
    ): FloatArray {
        val random = Random(7)
        return FloatArray(rate * seconds) { i ->
            val t = i.toDouble() / rate
            val inBeat = t % 0.5
            val kick = if (kicks) 0.8 * exp(-inBeat / 0.06) * sin(2 * PI * 60 * inBeat) else 0.0
            val inEighth = t % 0.25
            val hat = 0.25 * exp(-inEighth / 0.015) * (random.nextDouble() * 2 - 1)
            val tone = 0.15 * sin(2 * PI * 440 * t)
            (kick + hat + tone).toFloat()
        }
    }

    private fun feed(
        detector: BeatDetector,
        samples: FloatArray,
    ) {
        // In decoder-sized pieces, as the player hands them over.
        val piece = 1024
        var at = 0
        while (at < samples.size) {
            val n = minOf(piece, samples.size - at)
            detector.feed(samples.copyOfRange(at, at + n), n, at * 1_000_000L / rate)
            at += n
        }
    }

    @Test
    fun findsEveryKickOnTime() {
        val detector = BeatDetector().apply { rate = this@BeatDetectorTest.rate }
        feed(detector, song(8))
        // The first second is spent learning the song's level.
        val beats = detector.beatTimes().filter { it > 1_000_000 }
        assertEquals("kicks in seconds 1–8 at 120 BPM", 14.0, beats.size.toDouble(), 1.0)
        beats.forEach { t ->
            val offMs = ((t % 500_000) / 1000).let { minOf(it, 500 - it) }
            assertTrue("kick at ${t / 1000} ms is $offMs ms off the beat", offMs <= 40)
        }
    }

    @Test
    fun hiHatsAndTonesAloneAreNotKicks() {
        val detector = BeatDetector().apply { rate = this@BeatDetectorTest.rate }
        feed(detector, song(6, kicks = false))
        assertTrue("found ${detector.beatTimes().size} kicks in a song with none", detector.beatTimes().size <= 1)
    }

    @Test
    fun pulseFallsAwayAfterAKick() {
        val detector = BeatDetector().apply { rate = this@BeatDetectorTest.rate }
        feed(detector, song(4))
        val kick = detector.beatTimes().last()
        val at = detector.pulseAt(kick)
        val later = detector.pulseAt(kick + 300_000)
        assertTrue("pulse at the kick $at", at >= 0.35f)
        assertTrue("pulse 300 ms later $later", later < at * 0.25f)
        assertEquals(0f, detector.pulseAt(kick - 1 - (kick - detector.beatTimes().first())), 0f)
    }

    @Test
    fun silenceHasNoLevelAndNoKicks() {
        val detector = BeatDetector().apply { rate = this@BeatDetectorTest.rate }
        feed(detector, FloatArray(rate * 3))
        assertTrue(detector.beatTimes().isEmpty())
        assertTrue(abs(detector.levelAt(2_000_000)) < 0.01f)
    }
}
