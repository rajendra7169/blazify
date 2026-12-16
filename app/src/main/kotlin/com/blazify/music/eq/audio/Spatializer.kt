/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.eq.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh

/** How the sound is placed round the listener. */
enum class SpatialMode {
    /**
     * Surround: five speakers round you, as in a cinema. Left, centre and right in front; the width and the room of
     * the song from two speakers behind.
     */
    Speakers,

    /** The pair of speakers slowly travels round your head. */
    Orbit,
}

/**
 * Turns stereo sound into sound that comes from round the head. Each channel is played from a virtual speaker, and
 * each ear hears each speaker the way it would in a room: the speaker on the other side a moment later, quieter and
 * duller (the head is in the way), darker from behind, with a few wall echoes and a little room after it so the
 * sound sits outside the head. Works on live sound, a block at a time, as interleaved stereo floats.
 */
class Spatializer(private val rate: Int) {
    var mode: SpatialMode = SpatialMode.Speakers

    /** Seconds for one trip round the head in [SpatialMode.Orbit]. */
    var orbitSeconds = 12.0

    private val sources = arrayOf(Source(rate), Source(rate))
    private val centre = Source(rate)
    private val rears = arrayOf(Source(rate), Source(rate))
    private val roomRears = arrayOf(Source(rate), Source(rate))
    private val rearLine = Delay((rate * 0.03).toInt() + 2)
    private var rearLow = 0.0
    private val echoes = arrayOf(Source(rate), Source(rate), Source(rate), Source(rate))
    private val echoLine = Delay((rate * 0.05).toInt() + 2)
    private val echoLineR = Delay((rate * 0.05).toInt() + 2)
    private val room = Room(rate)
    private var time = 0L

    // What the speakers so far add up to in each ear, for the frame being worked out. Kept here rather than
    // handed back as a pair: a pair per speaker per frame was eleven small objects, 44,100 times a second, and
    // the memory they took was most of what playing with 3D sound on cost.
    private var sumL = 0.0
    private var sumR = 0.0

    private fun mix(source: Source, x: Double, angle: Double) {
        source.render(x, angle)
        sumL += source.left
        sumR += source.right
    }

    /** Processes [frames] frames from [input] into [output]; both interleaved left, right. */
    fun process(input: FloatArray, output: FloatArray, frames: Int) {
        val orbit = mode == SpatialMode.Orbit
        for (f in 0 until frames) {
            val l = input[f * 2].toDouble()
            val r = input[f * 2 + 1].toDouble()
            val turn = if (orbit) 2 * PI * ((time.toDouble() / rate / orbitSeconds) % 1.0) else 0.0
            time++
            sumL = 0.0
            sumR = 0.0
            if (orbit) {
                // The song as one sound travelling round, a little wide so it stays stereo.
                mix(sources[0], l, turn - ORBIT_SPREAD)
                mix(sources[1], r, turn + ORBIT_SPREAD)
            } else {
                // Surround: what both channels share goes to the centre, the rest to the front pair, and the
                // difference between them (the song's width and room) to the pair behind, a moment later.
                val mid = (l + r) * 0.5
                val sideSig = (l - r) * 0.5
                mix(sources[0], l - 0.35 * mid, -FRONT)
                mix(sources[1], r - 0.35 * mid, FRONT)
                mix(centre, mid * 0.55, 0.0)
                rearLine.push(sideSig)
                val late = rearLine.read(REAR_DELAY * rate)
                rearLow += 0.35 * (late - rearLow)
                mix(rears[0], rearLow * REAR_GAIN, -REAR)
                mix(rears[1], -rearLow * REAR_GAIN, REAR)
            }
            // Echoes off the side walls, arriving from wider angles a few milliseconds later.
            echoLine.push(l)
            echoLineR.push(r)
            for (k in echoes.indices) {
                val fromLeft = k % 2 == 0
                val delay = ECHO_DELAYS[k] * rate
                val s = (if (fromLeft) echoLine else echoLineR).read(delay) * ECHO_GAINS[k]
                val angle = turn + (if (fromLeft) -1 else 1) * ECHO_ANGLES[k]
                mix(echoes[k], s, angle)
            }
            // A small room after it all. In surround it comes from behind, so even a song that's the same in both
            // channels has something round you.
            room.process(l + r)
            val wl = room.left
            val wr = room.right
            if (orbit) {
                sumL += wl
                sumR += wr
            } else {
                mix(roomRears[0], wl * 1.8, -REAR - 0.3)
                mix(roomRears[1], wr * 1.8, REAR + 0.3)
            }
            output[f * 2] = soft(sumL * GAIN).toFloat()
            output[f * 2 + 1] = soft(sumR * GAIN).toFloat()
        }
    }

    private fun soft(x: Double) = if (abs(x) < 0.9) x else tanh(x)

    /** One sound at an angle round the head, as heard by each ear. */
    private class Source(rate: Int) {
        private val line = Delay((rate * 0.0012).toInt() + 4)
        private val sampleTime = 1.0 / rate
        // Splits each ear's sound at about 1.2 kHz: the head hides treble, but bass bends round it.
        private val split = 1 - kotlin.math.exp(-2 * PI * 1200.0 / rate)
        private var farLow = 0.0
        private var nearLow = 0.0
        private var shadowLow = 0.0
        private var darkL = 0.0
        private var darkR = 0.0

        /** What the left and right ear heard in the last [render]. */
        var left = 0.0
            private set
        var right = 0.0
            private set

        /** Left and right ear ([left], [right]) for [x] coming from [angle] radians clockwise from straight ahead. */
        fun render(x: Double, angle: Double) {
            line.push(x)
            val side = sin(angle)
            val front = cos(angle)
            // Woodworth's round head: how much later it reaches the far ear.
            val lag = HEAD / SOUND * (abs(asin(side.coerceIn(-1.0, 1.0))) + abs(side)) / sampleTime
            val far = line.read(lag)
            val shade = abs(side)
            // Far ear: the bass nearly whole, the treble hidden by the head, the more so the more to one side.
            farLow += split * (far - farLow)
            val farHigh = far - farLow
            shadowLow += (0.9 - 0.75 * shade) * (farHigh - shadowLow)
            val farEar = farLow * (1 - 0.18 * shade) + shadowLow * (1 - 0.8 * shade)
            // Near ear: a touch brighter as the sound turns towards it.
            nearLow += split * (x - nearLow)
            val nearHigh = x - nearLow
            // In front, the outer ear lifts the presence a little; behind, it hides it.
            val presence = 0.18 * front
            val nearEar = nearLow + nearHigh * (1 + 0.25 * shade + presence)
            val farEarLit = farEar + (far - farLow) * presence * (1 - shade) * 0.5
            var earL = if (side >= 0) farEarLit else nearEar
            var earR = if (side >= 0) nearEar else farEarLit
            val behind = (-front).coerceAtLeast(0.0)
            if (behind > 0) {
                val k = 0.2 + 0.6 * (1 - behind)
                darkL += k * (earL - darkL)
                darkR += k * (earR - darkR)
                earL = earL * (1 - 0.4 * behind) + darkL * 0.4 * behind
                earR = earR * (1 - 0.4 * behind) + darkR * 0.4 * behind
            } else {
                darkL = earL
                darkR = earR
            }
            left = earL
            right = earR
        }
    }

    /** A short delay line that can be read between samples. */
    private class Delay(size: Int) {
        private val buffer = DoubleArray(size)
        private var at = 0
        fun push(x: Double) {
            buffer[at] = x
            at = (at + 1) % buffer.size
        }

        /** The sample [samples] ago (0 = the one just pushed). */
        fun read(samples: Double): Double {
            val back = samples.coerceIn(0.0, buffer.size - 2.0)
            val whole = back.toInt()
            val frac = back - whole
            val i0 = (at - 1 - whole + buffer.size * 2) % buffer.size
            val i1 = (i0 - 1 + buffer.size) % buffer.size
            return buffer[i0] * (1 - frac) + buffer[i1] * frac
        }
    }

    /**
     * A small, soft room: a few feedback combs and all-passes for each ear, a little different on each side so the
     * two ears don't hear the same tail (Schroeder's reverb).
     */
    private class Room(rate: Int) {
        private val scale = rate / 44_100.0
        // Arrays walked by index: a list's iterator was another object every frame.
        private val combsL = intArrayOf(1116, 1188, 1277, 1356).let { s -> Array(s.size) { Comb((s[it] * scale).toInt()) } }
        private val combsR = intArrayOf(1139, 1211, 1300, 1379).let { s -> Array(s.size) { Comb((s[it] * scale).toInt()) } }
        private val passL = intArrayOf(556, 441).let { s -> Array(s.size) { AllPass((s[it] * scale).toInt()) } }
        private val passR = intArrayOf(579, 464).let { s -> Array(s.size) { AllPass((s[it] * scale).toInt()) } }
        private val pre = DoubleArray((rate * 0.012).toInt())
        private var preAt = 0

        /** The room's left and right after the last [process]. */
        var left = 0.0
            private set
        var right = 0.0
            private set

        fun process(x: Double) {
            val delayed = pre[preAt]
            pre[preAt] = x
            preAt = (preAt + 1) % pre.size
            val input = delayed * 0.015
            var l = 0.0
            for (i in combsL.indices) l += combsL[i].process(input)
            var r = 0.0
            for (i in combsR.indices) r += combsR[i].process(input)
            for (i in passL.indices) l = passL[i].process(l)
            for (i in passR.indices) r = passR[i].process(r)
            left = l * WET
            right = r * WET
        }

        private class Comb(size: Int) {
            private val buffer = DoubleArray(size.coerceAtLeast(1))
            private var at = 0
            private var low = 0.0
            fun process(x: Double): Double {
                val out = buffer[at]
                low = out * 0.6 + low * 0.4 // walls soak up the treble
                buffer[at] = x + low * 0.78
                at = (at + 1) % buffer.size
                return out
            }
        }

        private class AllPass(size: Int) {
            private val buffer = DoubleArray(size.coerceAtLeast(1))
            private var at = 0
            fun process(x: Double): Double {
                val held = buffer[at]
                val out = -x + held
                buffer[at] = x + held * 0.5
                at = (at + 1) % buffer.size
                return out
            }
        }

        companion object {
            const val WET = 1.0
        }
    }

    companion object {
        private const val HEAD = 0.0875
        private const val SOUND = 343.0
        private const val FRONT = PI / 5.2
        private const val REAR = PI * 0.64
        private const val REAR_DELAY = 0.014
        private const val REAR_GAIN = 0.9
        private const val ORBIT_SPREAD = PI / 9
        private val ECHO_DELAYS = doubleArrayOf(0.009, 0.011, 0.017, 0.021)
        private val ECHO_GAINS = doubleArrayOf(0.28, 0.28, 0.18, 0.18)
        private val ECHO_ANGLES = doubleArrayOf(PI * 0.4, PI * 0.4, PI * 0.6, PI * 0.6)
        private const val GAIN = 0.72
    }
}
