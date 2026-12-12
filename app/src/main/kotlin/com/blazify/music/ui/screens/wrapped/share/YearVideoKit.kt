/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
import androidx.core.graphics.withTranslation
import kotlin.random.Random

enum class YearVideoTheme { VINYL, NEON, PAPER }

/** One word of a lyric line: its characters and when it is sung, on the video's clock. */
class VideoWord(val from: Int, val to: Int, val start: Float, val end: Float)

class VideoLine(val text: String, val start: Float, val end: Float, val words: List<VideoWord>)

class VideoSong(
    val id: String,
    /** "05" … "01". */
    val rank: String,
    val title: String,
    val artist: String,
    val cover: Bitmap,
    val photo: Bitmap?,
    /** Taken from the cover; each theme mixes it into its own colours. */
    val color: Int,
    val plays: Int,
    /** The chorus lines shown in this song's scene; empty when the song has no synced lyrics. */
    val lines: List<VideoLine>,
    /** Where in the song the video is at the moment its scene starts (the chorus line), in ms. */
    val chorusMs: Long,
    val durationMs: Long,
)

/** Every word the video shows, read from string resources so the app language decides. */
class VideoStrings(
    val introYour: String,
    val introInMusic: String,
    val minutesLabel: String,
    val days: String,
    val songsPlayed: String,
    val artists: String,
    val topSong: String,
    val plays: (Int) -> String,
    val playsShort: (Int) -> String,
    val artistOfYear: String,
    val artistOfYearLine: (String) -> String,
    val title: String,
    val folio: String,
    val numbers: String,
    val contents: String,
    val number: (String) -> String,
    val inThisIssue: String,
    val issueFor: String,
    val noLyrics: (Int) -> String,
    val recap: String,
)

class YearVideoData(
    val year: Int,
    val minutes: Long,
    val songsPlayed: Int,
    val artistCount: Int,
    val topArtist: String?,
    /** Index 0 is #5, index 4 is #1: the order the video plays them. */
    val songs: List<VideoSong>,
    val strings: VideoStrings,
    val logo: Bitmap,
    val logoWhite: Bitmap,
)

internal fun fmt(n: Long): String = String.format(java.util.Locale.US, "%,d", n)

/** The bundled fonts (SIL OFL, Latin subsets in assets/yearvideo). Other scripts fall back to the system. */
internal class VideoFonts(private val context: Context) {
    private fun load(name: String) = Typeface.createFromAsset(context.assets, "yearvideo/$name.ttf")

    val fraunces = load("fraunces")
    val frauncesItalic = load("fraunces_italic")
    val dmSans = load("dm_sans")
    val bigShoulders = load("big_shoulders")
    val mono = load("jetbrains_mono")
    val serif = load("instrument_serif")
    val serifItalic = load("instrument_serif_italic")
}

internal fun paint(
    tf: Typeface,
    size: Float,
    color: Int,
    weight: Int? = null,
    tracking: Float = 0f,
): TextPaint =
    TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = tf
        textSize = size
        this.color = color
        letterSpacing = tracking
        if (weight != null) fontVariationSettings = "'wght' $weight"
    }

internal fun layout(
    text: CharSequence,
    p: TextPaint,
    width: Int,
    align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
    spacing: Float = 1f,
    maxLines: Int = Int.MAX_VALUE,
): StaticLayout =
    StaticLayout.Builder
        .obtain(text, 0, text.length, p, width)
        .setAlignment(align)
        .setLineSpacing(0f, spacing)
        .setIncludePad(false)
        .setMaxLines(maxLines)
        .setEllipsize(if (maxLines != Int.MAX_VALUE) android.text.TextUtils.TruncateAt.END else null)
        .build()

/** Draws a layout at (x, y) with [alpha], leaving the paint as it found it. */
internal fun Canvas.drawLayout(l: StaticLayout, x: Float, y: Float, alpha: Float = 1f) {
    if (alpha <= 0.004f) return
    val p = l.paint
    val old = p.alpha
    p.alpha = (old * clamp01(alpha)).toInt()
    withTranslation(x, y) { l.draw(this) }
    p.alpha = old
}

/**
 * A chorus line, laid out once. Sung words go to full strength word by word ([Mode.FADE]), or
 * get a marker stroke growing under them ([Mode.MARKER], the Paper theme).
 */
internal class LyricBlock(
    val line: VideoLine,
    p: TextPaint,
    width: Int,
    align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
    spacing: Float = 1.1f,
) {
    enum class Mode { FADE, MARKER }

    val layout = layout(line.text, p, width, align, spacing, maxLines = 3)
    private val bounds: List<List<RectF>> =
        line.words.map { w ->
            val out = ArrayList<RectF>(1)
            val first = layout.getLineForOffset(w.from)
            val last = layout.getLineForOffset((w.to - 1).coerceAtLeast(w.from))
            for (ln in first..last) {
                val s = if (ln == first) w.from else layout.getLineStart(ln)
                val e = if (ln == last) w.to else layout.getLineEnd(ln)
                val x1 = layout.getPrimaryHorizontal(s)
                val x2 = if (e >= layout.getLineEnd(ln)) layout.getLineRight(ln) else layout.getPrimaryHorizontal(e)
                out += RectF(minOf(x1, x2), layout.getLineTop(ln).toFloat(), maxOf(x1, x2), layout.getLineBottom(ln).toFloat())
            }
            out
        }
    private val marker = Paint(Paint.ANTI_ALIAS_FLAG)

    fun draw(
        c: Canvas,
        x: Float,
        y: Float,
        t: Float,
        alpha: Float,
        mode: Mode,
        markerColor: Int = 0,
    ) {
        if (alpha <= 0.004f) return
        c.withTranslation(x, y) {
            if (mode == Mode.MARKER) {
                marker.color = markerColor
                marker.alpha = (marker.alpha * alpha).toInt()
                line.words.forEachIndexed { i, w ->
                    val f = seg(t, w.start, w.end)
                    if (f <= 0f) return@forEachIndexed
                    for (r in bounds[i]) {
                        val h = r.height()
                        drawRect(r.left, r.top + h * .52f, r.left + (r.width() + 6f) * f, r.bottom - h * .06f, marker)
                    }
                }
                drawLayout(layout, 0f, 0f, alpha)
                return@withTranslation
            }
            drawLayout(layout, 0f, 0f, alpha * .35f)
            line.words.forEachIndexed { i, w ->
                val f = seg(t, w.start, w.end)
                if (f <= 0f) return@forEachIndexed
                for (r in bounds[i]) {
                    withSave {
                        clipRect(r.left - 2f, r.top, r.right + 4f, r.bottom)
                        drawLayout(layout, 0f, 0f, alpha * f)
                    }
                }
            }
        }
    }
}

/**
 * The lines of one song's chorus: one on screen at a time, the next pushing the last up and out
 * in 220 ms. The first lands with the song's title, 0.3 s after the cut.
 */
internal class LyricStack(
    lines: List<VideoLine>,
    p: TextPaint,
    width: Int,
    private val k: Int,
    align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
    spacing: Float = 1.1f,
) {
    val blocks = lines.map { LyricBlock(it, p, width, align, spacing) }
    val isEmpty get() = blocks.isEmpty()

    /** The strongest line's alpha, for things that should follow the lyric (Paper's quote mark). */
    fun visibility(t: Float): Float = blocks.indices.maxOfOrNull { alphaOf(it, t).first } ?: 0f

    private fun alphaOf(j: Int, t: Float): Pair<Float, Float> {
        val b = blocks[j]
        val tin = if (j == 0) Timeline.SONG[k] + .3f else b.line.start - .15f
        val last = j == blocks.lastIndex
        val tout = if (!last) blocks[j + 1].line.start - .15f else Timeline.songEnd(k)
        val pi = if (j == 0) an(t, tin, .45f, Ease.decel) else an(t, tin, .22f, Ease.decel)
        val po = if (!last) an(t, tout, .22f, Ease.accel) else an(t, tout, .18f, Ease.accel)
        return pi * (1f - po) to ((1f - pi) * 32f - po * 32f)
    }

    fun draw(
        c: Canvas,
        x: Float,
        y: Float,
        t: Float,
        mode: LyricBlock.Mode,
        markerColor: Int = 0,
    ) {
        blocks.forEachIndexed { j, b ->
            val (a, dy) = alphaOf(j, t)
            if (a > 0.004f) b.draw(c, x, y + dy, t, a, mode, markerColor)
        }
    }
}

/** Still print/film grain: one tile, its offset changing every other frame (a 15 fps "boil"). */
internal class Grain(seed: Int = 7) {
    private val tile =
        createBitmap(256, 256).also { b ->
            val r = Random(seed)
            val px = IntArray(256 * 256) { (r.nextInt(60, 140) shl 24) or (r.nextInt(256).let { v -> (v shl 16) or (v shl 8) or v }) }
            b.setPixels(px, 0, 256, 0, 0, 256, 256)
        }
    private val p = Paint().apply { shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT) }
    private val m = android.graphics.Matrix()

    fun draw(
        c: Canvas,
        t: Float,
        alpha: Float,
        multiply: Boolean = false,
    ) {
        val f = (t * 15f).toInt()
        m.setTranslate(((f * 37) % 64).toFloat(), ((f * 53) % 64).toFloat())
        p.shader.setLocalMatrix(m)
        p.alpha = (alpha * 255).toInt()
        p.xfermode = if (multiply) PorterDuffXfermode(PorterDuff.Mode.MULTIPLY) else null
        c.drawRect(0f, 0f, Timeline.W, Timeline.H, p)
    }
}

/** The small Blazify flame and name at the bottom: the one fade in the whole video, at the end. */
internal class Wordmark(
    private val logo: Bitmap,
    fonts: VideoFonts,
    color: Int,
) {
    private val text = paint(fonts.dmSans, 36f, color, 700)
    private val w = text.measureText("Blazify")
    private val bp = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val dst = RectF()

    fun draw(
        c: Canvas,
        t: Float,
    ) {
        val p = an(t, Timeline.END, .4f, Ease.decel)
        if (p <= 0f) return
        val total = 44f + 14f + w
        val x = (Timeline.W - total) / 2f
        val y = 1548f + (1f - p) * 12f
        bp.alpha = (p * 255).toInt()
        dst.set(x, y, x + 44f, y + 44f)
        c.drawBitmap(logo, null, dst, bp)
        text.alpha = (p * 255).toInt()
        c.drawText("Blazify", x + 58f, y + 36f, text)
    }
}

/** Rank numbers rolling like an odometer inside a window [cellH] tall. */
internal fun Canvas.odometer(
    cells: List<String>,
    index: Float,
    x: Float,
    y: Float,
    cellH: Float,
    p: Paint,
    width: Float,
    rightAlign: Boolean = false,
    colorOf: (Int) -> Int = { p.color },
    baseline: Float = cellH * .8f,
) {
    withSave {
        clipRect(x, y, x + width, y + cellH)
        val base = p.color
        val first = index.toInt().coerceIn(0, cells.lastIndex)
        for (i in first..(first + 1).coerceAtMost(cells.lastIndex)) {
            val s = cells[i]
            if (s.isEmpty()) continue
            p.color = withAlpha(colorOf(i), (base ushr 24) / 255f)
            val tx = if (rightAlign) x + width - p.measureText(s) else x
            drawText(s, tx, y + (i - index) * cellH + baseline, p)
        }
        p.color = base
    }
}

// ---------- image baking (done once, before the first frame) ----------

internal fun Bitmap.scaledCrop(w: Int, h: Int): Bitmap {
    val out = createBitmap(w, h)
    val s = maxOf(w.toFloat() / width, h.toFloat() / height)
    val sw = w / s
    val sh = h / s
    val src = Rect(((width - sw) / 2).toInt(), ((height - sh) / 2).toInt(), ((width + sw) / 2).toInt(), ((height + sh) / 2).toInt())
    Canvas(out).drawBitmap(this, src, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
    return out
}

/** Corners baked into the pixels, so frames never clip live (the Redmi lesson). */
internal fun Bitmap.rounded(
    w: Int,
    h: Int,
    r: Float,
): Bitmap {
    val src = scaledCrop(w, h)
    val out = createBitmap(w, h)
    val c = Canvas(out)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    c.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), r, r, p)
    p.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
    c.drawBitmap(src, 0f, 0f, p)
    return out
}

internal fun Bitmap.circle(size: Int): Bitmap = rounded(size, size, size / 2f)

internal fun Bitmap.filtered(matrix: ColorMatrix): Bitmap {
    val out = createBitmap(width, height)
    Canvas(out).drawBitmap(this, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(matrix) })
    return out
}

internal fun grayscale(contrast: Float = 1.15f, brightness: Float = 1f): ColorMatrix =
    ColorMatrix().apply {
        setSaturation(0f)
        val t = (-.5f * contrast + .5f) * 255f
        postConcat(ColorMatrix(floatArrayOf(contrast * brightness, 0f, 0f, 0f, t, 0f, contrast * brightness, 0f, 0f, t, 0f, 0f, contrast * brightness, 0f, t, 0f, 0f, 0f, 1f, 0f)))
    }

/** A cheap, smooth blur: shrink a lot, grow back with filtering. */
internal fun Bitmap.softBlur(factor: Int): Bitmap {
    val small = Bitmap.createScaledBitmap(this, (width / factor).coerceAtLeast(1), (height / factor).coerceAtLeast(1), true)
    val mid = Bitmap.createScaledBitmap(small, (width / (factor / 2).coerceAtLeast(1)).coerceAtLeast(1), (height / (factor / 2).coerceAtLeast(1)).coerceAtLeast(1), true)
    return Bitmap.createScaledBitmap(mid, width, height, true)
}

/** Neon text: a near-white tube with two blurred halos, baked once. Returns the bitmap and its padding. */
internal fun bakeGlowText(
    text: String,
    p: TextPaint,
    glow: Int,
    strength: Float = 1f,
): Pair<Bitmap, Float> {
    val pad = 40f * strength
    val fm = p.fontMetrics
    val w = (p.measureText(text) + pad * 2).toInt().coerceAtLeast(1)
    val h = (fm.descent - fm.ascent + pad * 2).toInt().coerceAtLeast(1)
    val out = createBitmap(w, h)
    val c = Canvas(out)
    val base = -fm.ascent + pad
    val halo = TextPaint(p)
    halo.color = withAlpha(glow, .35f)
    halo.maskFilter = BlurMaskFilter(24f * strength, BlurMaskFilter.Blur.NORMAL)
    c.drawText(text, pad, base, halo)
    halo.color = withAlpha(glow, .7f)
    halo.maskFilter = BlurMaskFilter(6f * strength, BlurMaskFilter.Blur.NORMAL)
    c.drawText(text, pad, base, halo)
    val core = TextPaint(p)
    core.color = mixColor(0xffffffff.toInt(), glow, .45f)
    c.drawText(text, pad, base, core)
    return out to pad
}

// One per thread: up to four workers draw frames at once, and drawBitmapAt changes its alpha.
private val bitmapPaints =
    object : ThreadLocal<Paint>() {
        override fun initialValue() = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    }

internal val bitmapPaint: Paint get() = bitmapPaints.get()!!

internal fun Canvas.drawBitmapAt(
    b: Bitmap,
    x: Float,
    y: Float,
    alpha: Float = 1f,
    w: Float = b.width.toFloat(),
    h: Float = b.height.toFloat(),
) {
    if (alpha <= 0.004f) return
    val paint = bitmapPaint
    paint.alpha = (clamp01(alpha) * 255).toInt()
    drawBitmap(b, null, RectF(x, y, x + w, y + h), paint)
    paint.alpha = 255
}
