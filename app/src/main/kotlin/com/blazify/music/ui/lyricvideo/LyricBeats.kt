/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.lyricvideo

import kotlin.math.exp
import kotlin.math.sqrt

/** A beat in the clip: when (seconds on the video's clock) and how strong, 0 to 1. */
class Beat(
    val t: Float,
    val strength: Float,
)

/**
 * Finds the beats of a clip already in hand: the kick (bass through a 150 Hz low-pass) and the
 * whole sound, each compared with the 300 ms before it, and the clearest jumps kept at least a
 * quarter of a second apart. Seeing the whole clip at once means no warm-up at its start.
 */
internal object LyricBeats {
    private const val HOP_S = .01f

    fun find(
        pcm: ShortArray,
        rate: Int = 48_000,
    ): List<Beat> {
        val frames = pcm.size / 2
        val hop = (rate * HOP_S).toInt()
        val n = frames / hop
        if (n < 40) return emptyList()
        val lowEnv = FloatArray(n)
        val allEnv = FloatArray(n)
        val a = 1f - exp(-2f * Math.PI.toFloat() * 150f / rate)
        var low = 0f
        for (i in 0 until n) {
            var ls = 0f
            var asum = 0f
            for (f in i * hop until (i + 1) * hop) {
                val mono = (pcm[f * 2] + pcm[f * 2 + 1]) / 65536f
                low += a * (mono - low)
                ls += low * low
                asum += mono * mono
            }
            lowEnv[i] = sqrt(ls / hop)
            allEnv[i] = sqrt(asum / hop)
        }
        val lowOn = onsets(lowEnv)
        val allOn = onsets(allEnv)
        val on = FloatArray(n) { lowOn[it] * .7f + allOn[it] * .3f }

        val mean = on.average().toFloat()
        val sd = sqrt(on.fold(0f) { s, v -> s + (v - mean) * (v - mean) } / n)
        val threshold = mean + .6f * sd
        val max = on.maxOrNull()?.takeIf { it > 0f } ?: return emptyList()
        val out = ArrayList<Beat>()
        val reach = 12 // 120 ms each side
        for (i in 1 until n - 1) {
            val v = on[i]
            if (v < threshold) continue
            var peak = true
            for (j in maxOf(0, i - reach)..minOf(n - 1, i + reach)) {
                if (on[j] > v || (on[j] == v && j < i)) {
                    peak = false
                    break
                }
            }
            if (!peak) continue
            val t = i * HOP_S
            if (out.isNotEmpty() && t - out.last().t < .25f) continue
            out += Beat(t, (v / max).coerceIn(0f, 1f))
        }
        return out
    }

    /** How much each moment jumps above the 300 ms before it, scaled 0 to 1. */
    private fun onsets(env: FloatArray): FloatArray {
        val out = FloatArray(env.size)
        val back = 30
        var sum = 0f
        for (i in env.indices) {
            val count = minOf(i, back)
            val avg = if (count == 0) env[i] else sum / count
            out[i] = (env[i] - avg).coerceAtLeast(0f)
            sum += env[i]
            if (i >= back) sum -= env[i - back]
        }
        val m = out.maxOrNull()?.takeIf { it > 0f } ?: return out
        for (i in out.indices) out[i] /= m
        return out
    }
}
