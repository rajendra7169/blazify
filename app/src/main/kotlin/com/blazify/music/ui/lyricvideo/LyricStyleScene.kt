/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.lyricvideo

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.icu.text.BreakIterator
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
import androidx.core.graphics.withScale
import androidx.core.graphics.withTranslation
import com.blazify.music.ui.screens.wrapped.share.Ease
import com.blazify.music.ui.screens.wrapped.share.Timeline
import com.blazify.music.ui.screens.wrapped.share.VideoFonts
import com.blazify.music.ui.screens.wrapped.share.VideoLine
import com.blazify.music.ui.screens.wrapped.share.YearScene
import com.blazify.music.ui.screens.wrapped.share.an
import com.blazify.music.ui.screens.wrapped.share.clamp01
import com.blazify.music.ui.screens.wrapped.share.drawLayout
import com.blazify.music.ui.screens.wrapped.share.layout
import com.blazify.music.ui.screens.wrapped.share.lerp
import com.blazify.music.ui.screens.wrapped.share.mixColor
import com.blazify.music.ui.screens.wrapped.share.paint
import com.blazify.music.ui.screens.wrapped.share.rounded
import com.blazify.music.ui.screens.wrapped.share.seg
import com.blazify.music.ui.screens.wrapped.share.withAlpha
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.sin

/** How the words of Your style move. */
enum class LyricTextStyle { KARAOKE, POP, TYPEWRITER, BLUR, RISE, NEON, ONE_WORD }

private const val W = Timeline.W
private const val H = Timeline.H

/** Where the middle of the lyric sits. */
private const val TEXT_Y = 1120f
private const val TEXT_W = 920

/**
 * Your style: the person's own photos (or the song's cover when there are none), each held a
 * moment with a slow push or pan and cut on the lines with a quick zoom and flash, and the words
 * moving in the way picked.
 */
internal class StyleLyricScene(
    private val d: LyricVideoData,
    private val photos: List<Bitmap>,
    private val style: LyricTextStyle,
    fonts: VideoFonts,
) : YearScene {
    private val white = 0xffffffff.toInt()
    private val accent = bright(d.color)
    private val photoPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val flash = Paint().apply { color = white }
    private val dim = Paint().apply { color = 0x30000000 }
    private val band =
        Paint().apply {
            shader = LinearGradient(0f, TEXT_Y - 560f, 0f, TEXT_Y + 560f, intArrayOf(0, 0x80000000.toInt(), 0), null, Shader.TileMode.CLAMP)
        }
    private val head = Paint().apply { shader = LinearGradient(0f, 0f, 0f, 340f, 0x80000000.toInt(), 0, Shader.TileMode.CLAMP) }
    private val foot = Paint().apply { shader = LinearGradient(0f, H - 560f, 0f, H, 0, 0xc0000000.toInt(), Shader.TileMode.CLAMP) }
    private val dst = RectF()

    // The pictures: when each one starts, and which photo it is.
    private val cuts: FloatArray
    private val pick: IntArray

    init {
        val (c, p) = schedule(d.lines, d.seconds, photos.size)
        cuts = c
        pick = p
    }

    private val coverArt = if (photos.isEmpty()) d.cover.rounded(460, 460, 28f) else null
    private val footArt = d.cover.rounded(116, 116, 14f)
    private val titleP = paint(fonts.dmSans, 40f, white, 800)
    private val artistP = paint(fonts.dmSans, 32f, withAlpha(white, .75f), 500)
    private val title = layout(d.title, titleP, 700, maxLines = 1)
    private val artist = layout(d.artist, artistP, 700, maxLines = 1)
    private val mark = Mark(d.logoWhite, fonts, withAlpha(white, .92f))

    private val textP: TextPaint =
        when (style) {
            LyricTextStyle.KARAOKE -> paint(fonts.dmSans, 86f, white, 800)
            LyricTextStyle.POP -> paint(fonts.bigShoulders, 132f, white, 800)
            LyricTextStyle.TYPEWRITER -> paint(fonts.mono, 80f, white)
            LyricTextStyle.BLUR -> paint(fonts.serif, 104f, white)
            LyricTextStyle.RISE -> paint(fonts.dmSans, 90f, white, 800)
            LyricTextStyle.NEON -> paint(fonts.dmSans, 90f, white, 700)
            LyricTextStyle.ONE_WORD -> paint(fonts.bigShoulders, 230f, white, 800)
        }
    private val upper = style == LyricTextStyle.POP || style == LyricTextStyle.ONE_WORD
    private val texts = d.lines.map { l -> if (upper) l.text.uppercase().let { if (it.length == l.text.length) it else l.text } else l.text }
    private val space = textP.measureText(" ") / 2f

    /** One line, laid out once, with where each word sits and what its style bakes ahead. */
    private inner class Line(
        val line: VideoLine,
        text: String,
    ) {
        val layout: StaticLayout = layout(text, textP, TEXT_W, Layout.Alignment.ALIGN_CENTER, 1.06f, maxLines = 4)
        val rects: List<List<RectF>> = line.words.map { w -> wordRects(layout, w.from, w.to) }
        val rtl = text.isNotEmpty() && layout.isRtlCharAt(0)
        val pad = 48f
        val blurred: Bitmap? = if (style == LyricTextStyle.BLUR) bake { p -> p.maskFilter = BlurMaskFilter(20f, BlurMaskFilter.Blur.NORMAL) } else null
        val glow: Bitmap? =
            if (style == LyricTextStyle.NEON) {
                bakeMany(
                    { p ->
                        p.color = withAlpha(accent, .6f)
                        p.maskFilter = BlurMaskFilter(30f, BlurMaskFilter.Blur.NORMAL)
                    },
                    { p ->
                        p.color = withAlpha(accent, .95f)
                        p.maskFilter = BlurMaskFilter(9f, BlurMaskFilter.Blur.NORMAL)
                    },
                    { p -> p.color = mixColor(white, accent, .22f) },
                )
            } else {
                null
            }

        /** Grapheme boundaries inside each word, so Devanagari letters type whole. */
        val clusters: List<IntArray>? =
            if (style == LyricTextStyle.TYPEWRITER) {
                val bi = BreakIterator.getCharacterInstance()
                bi.setText(text)
                line.words.map { w ->
                    val out = ArrayList<Int>()
                    out += w.from
                    var b = bi.following(w.from.coerceAtMost(text.length - 1).coerceAtLeast(0))
                    while (b != BreakIterator.DONE && b < w.to) {
                        out += b
                        b = bi.next()
                    }
                    out += w.to
                    out.distinct().toIntArray()
                }
            } else {
                null
            }

        /** Sizes for One word: each word as big as fits. */
        val wordSizes: FloatArray? =
            if (style == LyricTextStyle.ONE_WORD) {
                FloatArray(line.words.size) { k ->
                    val w = line.words[k]
                    val s = text.substring(w.from.coerceAtMost(text.length), w.to.coerceAtMost(text.length))
                    val width = textP.measureText(s).coerceAtLeast(1f)
                    (230f * 940f / width).coerceAtMost(230f).coerceAtLeast(60f)
                }
            } else {
                null
            }
        val words: List<String> = line.words.map { w -> text.substring(w.from.coerceAtMost(text.length), w.to.coerceAtMost(text.length)) }

        private fun bake(setup: (TextPaint) -> Unit): Bitmap = bakeMany(setup)

        private fun bakeMany(vararg passes: (TextPaint) -> Unit): Bitmap {
            val out = createBitmap((layout.width + pad * 2).toInt(), (layout.height + pad * 2).toInt())
            val c = Canvas(out)
            c.translate(pad, pad)
            val p = layout.paint
            val color = p.color
            for (pass in passes) {
                pass(p)
                layout.draw(c)
                p.maskFilter = null
                p.color = color
            }
            return out
        }
    }

    private val lines = d.lines.mapIndexed { j, l -> Line(l, texts[j]) }

    override fun draw(
        c: Canvas,
        t: Float,
    ) {
        if (photos.isEmpty()) drawCover(c, t) else drawPhotos(c, t)
        c.drawRect(0f, 0f, W, H, dim)
        c.drawRect(0f, TEXT_Y - 560f, W, TEXT_Y + 560f, band)
        c.drawRect(0f, 0f, W, 340f, head)
        c.drawRect(0f, H - 560f, W, H, foot)

        lines.forEachIndexed { j, l ->
            val tin = inAt(d.lines, j)
            val tout = outAt(d.lines, j, d.seconds)
            val a = an(t, tin, .3f, Ease.decel) * (1f - an(t, tout, OUT_S, Ease.accel))
            if (a <= .004f) return@forEachIndexed
            if (style == LyricTextStyle.ONE_WORD) {
                oneWord(c, l, t, a)
                return@forEachIndexed
            }
            val dy = (1f - an(t, tin, .3f, Ease.decel)) * 30f - an(t, tout, OUT_S, Ease.accel) * 30f
            c.withTranslation((W - TEXT_W) / 2f, TEXT_Y - l.layout.height / 2f + dy) {
                when (style) {
                    LyricTextStyle.KARAOKE -> karaoke(this, l, t, a)
                    LyricTextStyle.POP -> pop(this, l, t, a)
                    LyricTextStyle.TYPEWRITER -> typewriter(this, l, t, a)
                    LyricTextStyle.BLUR -> blur(this, l, t, a)
                    LyricTextStyle.RISE -> rise(this, l, t, a)
                    LyricTextStyle.NEON -> neon(this, l, t, a)
                    LyricTextStyle.ONE_WORD -> Unit
                }
            }
        }

        // The song's name at the foot, Blazify at the top.
        val fi = an(t, .1f, .5f, Ease.decel)
        bmpPaint.alpha = (fi * 255).toInt()
        c.drawBitmap(footArt, 80f, H - 300f, bmpPaint)
        bmpPaint.alpha = 255
        val tx = 80f + 116f + 30f
        val ty = H - 300f + (116f - title.height - 6f - artist.height) / 2f
        c.drawLayout(title, tx, ty, fi)
        c.drawLayout(artist, tx, ty + title.height + 6f, fi)
        mark.draw(c, 80f, 140f, .92f * fi)
    }

    private fun drawPhotos(
        c: Canvas,
        t: Float,
    ) {
        var i = 0
        while (i < cuts.size - 2 && t >= cuts[i + 1]) i++
        val start = cuts[i]
        val u = seg(t, start, cuts[i + 1])
        var z: Float
        var dx = 0f
        var dy = 0f
        when (i % 4) {
            0 -> z = lerp(1.04f, 1.14f, Ease.sine(u))
            1 -> {
                z = 1.12f
                dx = lerp(-1f, 1f, Ease.sine(u))
            }
            2 -> z = lerp(1.14f, 1.04f, Ease.sine(u))
            else -> {
                z = 1.12f
                dy = lerp(1f, -1f, Ease.sine(u))
            }
        }
        // A cut lands with a quick zoom settling back, and a flash.
        if (i > 0) z *= 1f + .12f * (1f - an(t, start, .4f, Ease.expo))
        val w = W * z
        val h = H * z
        val sx = (w - W) / 2f
        val sy = (h - H) / 2f
        val left = -sx + dx * sx * .8f
        val top = -sy + dy * sy * .8f
        dst.set(left, top, left + w, top + h)
        c.drawBitmap(photos[pick[i]], null, dst, photoPaint)
        if (i > 0) {
            val f = 1f - seg(t, start, start + .16f)
            if (f > 0f) {
                flash.alpha = (f * .42f * 255).toInt()
                c.drawRect(0f, 0f, W, H, flash)
            }
        }
    }

    private fun drawCover(
        c: Canvas,
        t: Float,
    ) {
        val z = 1f + .08f * seg(t, 0f, d.seconds)
        c.withScale(z, z, W / 2f, H / 2f) {
            dst.set(0f, 0f, W, H)
            drawBitmap(d.backdrop, null, dst, photoPaint)
        }
        val art = coverArt ?: return
        val hi = an(t, 0f, .6f, Ease.decel)
        bmpPaint.alpha = (hi * 255).toInt()
        c.drawBitmap(art, (W - 460f) / 2f, 300f + (1f - hi) * 30f, bmpPaint)
        bmpPaint.alpha = 255
    }

    // ---------- the styles: each draws one line at (0, 0) ----------

    /** The line waits dim; a colour sweeps through each word as it is sung. */
    private fun karaoke(
        c: Canvas,
        l: Line,
        t: Float,
        a: Float,
    ) {
        c.drawLayout(l.layout, 0f, 0f, a * .55f)
        val p = l.layout.paint
        l.line.words.forEachIndexed { k, w ->
            val f = seg(t, w.start, w.end)
            if (f <= 0f) return@forEachIndexed
            for (r in l.rects[k]) {
                c.withSave {
                    val reach = (r.width() + 8f) * f
                    if (l.rtl) clipRect(r.right + 4f - reach, r.top - 12f, r.right + 4f, r.bottom + 12f) else clipRect(r.left - 4f, r.top - 12f, r.left - 4f + reach, r.bottom + 12f)
                    p.color = accent
                    drawLayout(l.layout, 0f, 0f, a)
                    p.color = white
                }
            }
        }
    }

    /** Nothing until a word is sung; then it punches in with a little overshoot. */
    private fun pop(
        c: Canvas,
        l: Line,
        t: Float,
        a: Float,
    ) {
        l.line.words.forEachIndexed { k, w ->
            val p = an(t, w.start - .06f, .26f, Ease.expo)
            if (p <= 0f) return@forEachIndexed
            val s = lerp(.55f, 1f, p) + .1f * sin(PI * p).toFloat()
            for (r in l.rects[k]) {
                c.withScale(s, s, r.centerX(), r.centerY()) {
                    withSave {
                        clipRect(r.left - space, r.top - 14f, r.right + space, r.bottom + 14f)
                        drawLayout(l.layout, 0f, 0f, a * clamp01(p * 1.6f))
                    }
                }
            }
        }
    }

    /** Letter by letter as each word is sung, a cursor blinking after the last. */
    private fun typewriter(
        c: Canvas,
        l: Line,
        t: Float,
        a: Float,
    ) {
        var cursor: RectF? = null
        var cursorX = 0f
        val clusters = l.clusters ?: return
        l.line.words.forEachIndexed { k, w ->
            val dur = (w.end - w.start).coerceIn(.12f, .7f)
            val f = seg(t, w.start - .04f, w.start - .04f + dur)
            if (f <= 0f) return@forEachIndexed
            val b = clusters[k]
            val n = (b.size - 1).coerceAtLeast(1)
            val shown = ceil(f * n).toInt().coerceIn(1, n)
            val off = b[shown.coerceAtMost(b.size - 1)]
            val rs = l.rects[k]
            rs.forEachIndexed { ri, r ->
                val last = ri == rs.lastIndex
                val x =
                    if (off >= w.to || !last) {
                        if (l.rtl) r.left else r.right
                    } else {
                        l.layout.getPrimaryHorizontal(off)
                    }
                c.withSave {
                    if (l.rtl) clipRect(x - 2f, r.top - 12f, r.right + 4f, r.bottom + 12f) else clipRect(r.left - 4f, r.top - 12f, x + 2f, r.bottom + 12f)
                    drawLayout(l.layout, 0f, 0f, a)
                }
                if (last) {
                    cursor = r
                    cursorX = x
                }
            }
        }
        val r = cursor ?: return
        if ((t * 2.4f).toInt() % 2 == 0) {
            flash.alpha = 255
            flash.color = withAlpha(accent, a)
            val h = r.height() * .72f
            val x = if (l.rtl) cursorX - 14f else cursorX + 6f
            c.drawRect(x, r.centerY() - h / 2f, x + 8f, r.centerY() + h / 2f, flash)
            flash.color = white
        }
    }

    /** The line waits blurred; each word comes into focus as it is sung. */
    private fun blur(
        c: Canvas,
        l: Line,
        t: Float,
        a: Float,
    ) {
        val soft = l.blurred ?: return
        l.line.words.forEachIndexed { k, w ->
            val f = an(t, w.start - .08f, .4f, Ease.decel)
            for (r in l.rects[k]) {
                if (f < 1f) {
                    c.withSave {
                        clipRect(r.left - space, r.top - outer(l, r, true, 40f), r.right + space, r.bottom + outer(l, r, false, 40f))
                        bmpPaint.alpha = (a * .8f * (1f - f) * 255).toInt()
                        drawBitmap(soft, -l.pad, -l.pad, bmpPaint)
                        bmpPaint.alpha = 255
                    }
                }
                if (f > 0f) {
                    val s = lerp(1.08f, 1f, f)
                    c.withScale(s, s, r.centerX(), r.centerY()) {
                        withSave {
                            clipRect(r.left - space, r.top - 14f, r.right + space, r.bottom + 14f)
                            drawLayout(l.layout, 0f, 0f, a * f)
                        }
                    }
                }
            }
        }
    }

    /** Each word slides up into place from under its own line, as it is sung. */
    private fun rise(
        c: Canvas,
        l: Line,
        t: Float,
        a: Float,
    ) {
        l.line.words.forEachIndexed { k, w ->
            val p = an(t, w.start - .1f, .34f, Ease.decel)
            if (p <= 0f) return@forEachIndexed
            for (r in l.rects[k]) {
                c.withSave {
                    clipRect(r.left - space, r.top - 14f, r.right + space, r.bottom)
                    translate(0f, (1f - p) * (r.height() + 14f))
                    drawLayout(l.layout, 0f, 0f, a * p)
                }
            }
        }
    }

    /** An unlit neon tube; each word flickers on as it is sung and stays glowing. */
    private fun neon(
        c: Canvas,
        l: Line,
        t: Float,
        a: Float,
    ) {
        val p = l.layout.paint
        p.color = withAlpha(mixColor(accent, white, .45f), .26f)
        c.drawLayout(l.layout, 0f, 0f, a)
        p.color = white
        val glow = l.glow ?: return
        l.line.words.forEachIndexed { k, w ->
            val dt = t - (w.start - .03f)
            if (dt <= 0f) return@forEachIndexed
            val flick = if (dt < .24f) (if ((dt * 42f).toInt() % 3 == 1) .25f else 1f) else .93f + .07f * sin(t * 7f + k).toFloat()
            for (r in l.rects[k]) {
                c.withSave {
                    clipRect(r.left - space, r.top - outer(l, r, true, 50f), r.right + space, r.bottom + outer(l, r, false, 50f))
                    bmpPaint.alpha = (clamp01(a * flick) * 255).toInt()
                    drawBitmap(glow, -l.pad, -l.pad, bmpPaint)
                    bmpPaint.alpha = 255
                }
            }
        }
    }

    /** How far a word's glow may reach up or down: all of [pad] at the block's edge, none into another line. */
    private fun outer(
        l: Line,
        r: RectF,
        up: Boolean,
        pad: Float,
    ): Float = if (up) (if (r.top <= .5f) pad else 0f) else (if (r.bottom >= l.layout.height - .5f) pad else 0f)

    /** One word at a time, as big as it fits, landing as it is sung. */
    private fun oneWord(
        c: Canvas,
        l: Line,
        t: Float,
        a: Float,
    ) {
        val sizes = l.wordSizes ?: return
        val k = l.line.words.indexOfLast { t >= it.start - .04f }
        if (k < 0) return
        val w = l.line.words[k]
        val p = an(t, w.start - .04f, .2f, Ease.expo)
        val s = lerp(1.45f, 1f, p)
        val old = textP.textSize
        textP.textSize = sizes[k]
        textP.textAlign = Paint.Align.CENTER
        textP.alpha = (clamp01(a * p * 2f) * 255).toInt()
        c.withScale(s, s, W / 2f, TEXT_Y) { drawText(l.words[k], W / 2f, TEXT_Y + sizes[k] * .34f, textP) }
        textP.alpha = 255
        textP.textAlign = Paint.Align.LEFT
        textP.textSize = old
    }
}

/** Where a word sits, one box per line it runs over. */
private fun wordRects(
    layout: StaticLayout,
    from: Int,
    to: Int,
): List<RectF> {
    val n = layout.text.length
    if (n == 0) return emptyList()
    val a = from.coerceIn(0, n - 1)
    val b = to.coerceIn(a + 1, n)
    val first = layout.getLineForOffset(a)
    val last = layout.getLineForOffset(b - 1)
    val out = ArrayList<RectF>(1)
    for (ln in first..last) {
        val s = if (ln == first) a else layout.getLineStart(ln)
        val e = if (ln == last) b else layout.getLineEnd(ln)
        val x1 = layout.getPrimaryHorizontal(s)
        val x2 = if (e >= layout.getLineEnd(ln)) layout.getLineRight(ln) else layout.getPrimaryHorizontal(e)
        out += RectF(minOf(x1, x2), layout.getLineTop(ln).toFloat(), maxOf(x1, x2), layout.getLineBottom(ln).toFloat())
    }
    return out
}

/** The cover's colour made light and lively, so it reads on any photo. */
private fun bright(color: Int): Int {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(color, hsv)
    if (hsv[1] < .15f) return 0xffffc46b.toInt()
    hsv[1] = hsv[1].coerceIn(.5f, .8f)
    hsv[2] = 1f
    return android.graphics.Color.HSVToColor(hsv)
}

/**
 * When each picture starts and which photo it shows: a cut on every line, longer stretches
 * split so every photo gets a turn and none stays longer than 4.5 s, the photos taken in turn.
 */
internal fun schedule(
    lines: List<VideoLine>,
    seconds: Float,
    count: Int,
): Pair<FloatArray, IntArray> {
    val b = ArrayList<Float>()
    b += 0f
    lines.forEach { l ->
        val s = l.start - .02f
        if (s - b.last() >= .9f && seconds - s >= .9f) b += s
    }
    b += seconds

    fun longest() = (0 until b.size - 1).maxBy { b[it + 1] - b[it] }

    fun split(i: Int) = b.add(i + 1, b[i] + (b[i + 1] - b[i]) / 2f)
    while (count > 1 && b.size - 1 < count) {
        val i = longest()
        if (b[i + 1] - b[i] < 1.8f) break
        split(i)
    }
    if (count > 0) {
        while (true) {
            val i = longest()
            if (b[i + 1] - b[i] <= 4.5f) break
            split(i)
        }
    }
    val n = b.size - 1
    return b.toFloatArray() to IntArray(n) { if (count == 0) 0 else it % count }
}
