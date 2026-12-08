/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped.share

/**
 * The Year in Music video's clock: 30 s at 30 frames, 1080×1920. Every theme reads the same
 * moments from here, so the three look different but cut on the same beats.
 *
 * 0–2 s opening · 2–5 s minutes · then the top five from #5 to #1, each cut landing on the first
 * word of its chorus line · 26 s the five covers collect · 28.5 s the still end card.
 */
internal object Timeline {
    const val FPS = 30
    const val TOTAL = 30f
    const val STATS = 2f
    val SONG = floatArrayOf(5f, 9f, 13f, 17f, 21f)
    const val COLLECT = 26f
    const val END = 28.5f
    const val W = 1080f
    const val H = 1920f

    /** The camera starts moving a little before the line, so the cut itself lands on the word. */
    fun moveStart(k: Int) = SONG[k] - if (k == 4) 0.40f else 0.35f

    fun moveDur(k: Int) = if (k == 4) 0.75f else 0.65f

    fun songEnd(k: Int) = if (k < 4) moveStart(k + 1) else COLLECT

    /** When each song's chorus is heard: #5 from the very start, the rest from their cut. */
    fun audioStart(k: Int) = if (k == 0) 0f else moveStart(k)

    fun audioEnd(k: Int) = if (k < 4) moveStart(k + 1) else TOTAL
}

/** A cubic-bezier easing, solved by bisection: plain, exact enough, and never unstable at the ends. */
internal class Bezier(x1: Float, y1: Float, x2: Float, y2: Float) : (Float) -> Float {
    private val cx = 3f * x1
    private val bx = 3f * (x2 - x1) - cx
    private val ax = 1f - cx - bx
    private val cy = 3f * y1
    private val by = 3f * (y2 - y1) - cy
    private val ay = 1f - cy - by

    override fun invoke(x: Float): Float {
        if (x <= 0f) return 0f
        if (x >= 1f) return 1f
        var lo = 0f
        var hi = 1f
        repeat(22) {
            val m = (lo + hi) / 2f
            if (((ax * m + bx) * m + cx) * m < x) lo = m else hi = m
        }
        val u = (lo + hi) / 2f
        return ((ay * u + by) * u + cy) * u
    }
}

internal object Ease {
    /** Entrances, reveals, count-ups: lands fast, settles long. */
    val expo = Bezier(.16f, 1f, .3f, 1f)

    /** Text landing (Material emphasized decelerate). */
    val decel = Bezier(.05f, .7f, .1f, 1f)

    /** Quick exits (Material emphasized accelerate). */
    val accel = Bezier(.3f, 0f, .8f, .15f)

    /** Neon camera glides. */
    val quint = Bezier(.83f, 0f, .17f, 1f)

    /** Vinyl and Paper camera moves, slow drifts. */
    val sine = Bezier(.65f, 0f, .35f, 1f)
}

internal fun clamp01(x: Float) = x.coerceIn(0f, 1f)

internal fun seg(t: Float, a: Float, b: Float) = clamp01((t - a) / (b - a))

internal fun lerp(a: Float, b: Float, p: Float) = a + (b - a) * p

/** Eased progress of a [dur]-second move that starts at [start]. */
internal fun an(t: Float, start: Float, dur: Float, e: (Float) -> Float) = e(seg(t, start, start + dur))

/** One step of a keyed value: from whatever it was, to [to], starting at [start]. */
internal class Move(val start: Float, val to: Float, val dur: Float, val ease: (Float) -> Float)

/** A value that moves through [moves] in order; a move only starts once the one before it is done. */
internal fun keyed(t: Float, initial: Float, vararg moves: Move): Float {
    var v = initial
    for (m in moves) {
        if (t <= m.start) break
        val p = m.ease(seg(t, m.start, m.start + m.dur))
        v = lerp(v, m.to, p)
        if (p < 1f) break
    }
    return v
}

/** The rank odometer: 0 before #5 lands, 1 for #5 … 5 for #1. */
internal fun rankIndex(t: Float): Float =
    keyed(t, 0f, *Array(5) { k -> Move(Timeline.SONG[k] - 0.19f, (k + 1).toFloat(), 0.38f, Ease.expo) })

/** Text that lands (rising [dy] px) and leaves (up 32 px, fast). Returns alpha and y offset. */
internal class Landing(var alpha: Float = 0f, var dy: Float = 0f)

internal fun land(
    out: Landing,
    t: Float,
    tin: Float,
    tout: Float?,
    dy: Float = 40f,
): Landing {
    val pi = an(t, tin, .45f, Ease.decel)
    val po = if (tout == null) 0f else an(t, tout, .18f, Ease.accel)
    out.alpha = pi * (1f - po)
    out.dy = (1f - pi) * dy - po * 32f
    return out
}

internal fun mixColor(a: Int, b: Int, p: Float): Int {
    val q = clamp01(p)
    fun ch(s: Int) = (((a shr s) and 0xff) + ((((b shr s) and 0xff) - ((a shr s) and 0xff)) * q)).toInt() and 0xff
    return (0xff shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
}

internal fun withAlpha(c: Int, a: Float) = (((clamp01(a) * 255f).toInt()) shl 24) or (c and 0xffffff)
