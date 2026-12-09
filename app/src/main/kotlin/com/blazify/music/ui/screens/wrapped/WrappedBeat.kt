/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Hears the beat of what Wrapped is playing, so the pages can move with it.
 *
 * It sits in the player's sound output and reads every buffer on its way to the speaker: no
 * microphone, no permission (Android's own Visualizer needs the record-audio permission). The bass
 * is followed on its own, and a kick is a jump in bass energy well above its recent average. Each
 * kick is kept with the time it will be heard, in the output's own clock, so the page pulses as
 * the drum is heard rather than when it was decoded, which is a good half second earlier.
 */
@UnstableApi
class BeatMeter(
    sink: AudioSink,
) : ForwardingAudioSink(sink) {
    private var rate = 48_000
    private var channels = 2
    private var encoding = C.ENCODING_PCM_16BIT
    private var lastPts = Long.MIN_VALUE

    private val detector = BeatDetector()
    private var scratch = FloatArray(4096)

    @Volatile private var clockUs = C.TIME_UNSET

    @Volatile private var clockNanos = 0L

    @Volatile private var running = false

    override fun configure(
        inputFormat: Format,
        specifiedBufferSize: Int,
        outputChannels: IntArray?,
    ) {
        rate = inputFormat.sampleRate.takeIf { it > 0 } ?: 48_000
        channels = inputFormat.channelCount.takeIf { it > 0 } ?: 2
        encoding = inputFormat.pcmEncoding
        super.configure(inputFormat, specifiedBufferSize, outputChannels)
    }

    override fun handleBuffer(
        buffer: ByteBuffer,
        presentationTimeUs: Long,
        encodedAccessUnitCount: Int,
    ): Boolean {
        // A buffer the output could not take all of comes back again: read it once.
        if (presentationTimeUs != lastPts) {
            lastPts = presentationTimeUs
            runCatching { analyse(buffer, presentationTimeUs) }
        }
        val now = super.getCurrentPositionUs(false)
        if (now != AudioSink.CURRENT_POSITION_NOT_SET) {
            clockUs = now
            clockNanos = System.nanoTime()
        }
        return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
    }

    override fun play() {
        running = true
        clockNanos = System.nanoTime()
        super.play()
    }

    override fun pause() {
        running = false
        super.pause()
    }

    override fun flush() {
        lastPts = Long.MIN_VALUE
        clockUs = C.TIME_UNSET
        detector.reset()
        super.flush()
    }

    private fun analyse(
        buffer: ByteBuffer,
        ptsUs: Long,
    ) {
        val bytesPerSample =
            when (encoding) {
                C.ENCODING_PCM_16BIT -> 2
                C.ENCODING_PCM_FLOAT -> 4
                else -> return
            }
        val data = buffer.duplicate().order(ByteOrder.nativeOrder())
        val start = data.position()
        val frames = (data.remaining()) / (bytesPerSample * channels)
        detector.rate = rate
        if (scratch.size < frames) scratch = FloatArray(frames)
        val samples = scratch
        for (f in 0 until frames) {
            var mono = 0f
            for (c in 0 until channels) {
                val at = start + (f * channels + c) * bytesPerSample
                mono +=
                    if (bytesPerSample == 2) {
                        data.getShort(at) / 32768f
                    } else {
                        data.getFloat(at)
                    }
            }
            samples[f] = mono / channels
        }
        detector.feed(samples, frames, ptsUs)
    }

    /** Where the output is now, in the same clock as the beats. */
    private fun nowUs(): Long {
        val base = clockUs
        if (base == C.TIME_UNSET) return C.TIME_UNSET
        return if (running) base + (System.nanoTime() - clockNanos) / 1000 else base
    }

    /** 1 the moment a kick is heard, falling away over about a fifth of a second. */
    fun pulse(): Float = nowUs().let { if (it == C.TIME_UNSET) 0f else detector.pulseAt(it) }

    /** How loud the song is right now, 0 to 1, against its own loudest. */
    fun level(): Float = nowUs().let { if (it == C.TIME_UNSET) 0f else detector.levelAt(it) }
}

/**
 * The listening part of [BeatMeter], kept apart so it can be tested on its own: bass followed
 * through a 150 Hz low-pass, a kick when its energy jumps well above the last half second's average.
 */
class BeatDetector {
    var rate = 48_000
    private var low = 0f
    private var lowSum = 0f
    private var allSum = 0f
    private var count = 0
    private var avgLow = 0f
    private var prevLow = 0f
    private var peak = 0.05f
    private var lastBeatUs = Long.MIN_VALUE

    // Read by the UI thread; a torn read only means one frame's glow is a little off.
    private val beats = LongArray(BEATS)
    private val beatStrength = FloatArray(BEATS)

    @Volatile private var beatHead = 0
    private val levelTime = LongArray(LEVELS)
    private val levelValue = FloatArray(LEVELS)

    @Volatile private var levelHead = 0

    fun reset() {
        lastBeatUs = Long.MIN_VALUE
        beatHead = 0
        levelHead = 0
    }

    /** [count] mono samples, the first heard at [ptsUs]. */
    fun feed(
        samples: FloatArray,
        count: Int,
        ptsUs: Long,
    ) {
        val a = 1f - exp(-2f * Math.PI.toFloat() * 150f / rate)
        val hop = rate / 86 // about 11.6 ms
        for (f in 0 until count) {
            val mono = samples[f]
            low += a * (mono - low)
            lowSum += low * low
            allSum += mono * mono
            this.count++
            if (this.count >= hop) {
                window(ptsUs + f * 1_000_000L / rate, sqrt(lowSum / this.count), sqrt(allSum / this.count))
                lowSum = 0f
                allSum = 0f
                this.count = 0
            }
        }
    }

    private fun window(
        timeUs: Long,
        lowRms: Float,
        allRms: Float,
    ) {
        // Loudness, scaled against the loudest the song has been lately.
        peak = maxOf(allRms, peak * 0.9995f, 0.02f)
        val li = levelHead
        levelTime[li % LEVELS] = timeUs
        levelValue[li % LEVELS] = (allRms / peak).coerceIn(0f, 1f)
        levelHead = li + 1

        // A kick: bass well above its average over the last half second, and rising.
        val rise = lowRms - prevLow
        prevLow = lowRms
        val isBeat =
            avgLow > 0.002f &&
                lowRms > avgLow * 1.45f &&
                rise > avgLow * 0.12f &&
                (lastBeatUs == Long.MIN_VALUE || timeUs - lastBeatUs > 270_000)
        avgLow += (lowRms - avgLow) * 0.035f
        if (isBeat) {
            lastBeatUs = timeUs
            val bi = beatHead
            beats[bi % BEATS] = timeUs
            beatStrength[bi % BEATS] = ((lowRms / avgLow - 1.2f) / 1.3f).coerceIn(0.35f, 1f)
            beatHead = bi + 1
        }
    }

    /** Times of the kicks found so far, oldest first (at most the last [BEATS]). */
    fun beatTimes(): List<Long> {
        val head = beatHead
        return (maxOf(0, head - BEATS) until head).map { beats[it % BEATS] }
    }

    fun pulseAt(nowUs: Long): Float {
        val head = beatHead
        for (k in 1..minOf(head, BEATS)) {
            val i = (head - k) % BEATS
            val t = beats[i]
            if (t <= nowUs) {
                val age = (nowUs - t) / 1000f
                return if (age > 900f) 0f else exp(-age / 170f) * beatStrength[i]
            }
        }
        return 0f
    }

    fun levelAt(nowUs: Long): Float {
        val head = levelHead
        for (k in 1..minOf(head, LEVELS)) {
            val i = (head - k) % LEVELS
            if (levelTime[i] <= nowUs) return levelValue[i]
        }
        return 0f
    }

    private companion object {
        const val BEATS = 64
        const val LEVELS = 256
    }
}
