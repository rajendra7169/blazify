/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.lyricvideo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.text.Layout
import android.text.StaticLayout
import androidx.core.graphics.withRotation
import androidx.core.graphics.withSave
import androidx.core.graphics.withScale
import androidx.core.graphics.withTranslation
import com.blazify.music.ui.screens.wrapped.share.Ease
import com.blazify.music.ui.screens.wrapped.share.Grain
import com.blazify.music.ui.screens.wrapped.share.LyricBlock
import com.blazify.music.ui.screens.wrapped.share.Timeline
import com.blazify.music.ui.screens.wrapped.share.VideoFonts
import com.blazify.music.ui.screens.wrapped.share.VideoLine
import com.blazify.music.ui.screens.wrapped.share.YearScene
import com.blazify.music.ui.screens.wrapped.share.an
import com.blazify.music.ui.screens.wrapped.share.clamp01
import com.blazify.music.ui.screens.wrapped.share.drawBitmapAt
import com.blazify.music.ui.screens.wrapped.share.drawLayout
import com.blazify.music.ui.screens.wrapped.share.layout
import com.blazify.music.ui.screens.wrapped.share.lerp
import com.blazify.music.ui.screens.wrapped.share.mixColor
import com.blazify.music.ui.screens.wrapped.share.paint
import com.blazify.music.ui.screens.wrapped.share.rounded
import com.blazify.music.ui.screens.wrapped.share.scaledCrop
import com.blazify.music.ui.screens.wrapped.share.seg
import com.blazify.music.ui.screens.wrapped.share.withAlpha

/** The looks a lyric video can take; Your style is the person's photos and text animation. */
enum class LyricVideoLook { COVER, PHOTOS, POSTER, PAPER, CUSTOM }

/** The person's photos, baked to the video's size; the same photos make the same key. */
internal class PhotoSet(
    val uris: List<android.net.Uri>,
    val bitmaps: List<Bitmap>,
) {
    val key: String = if (uris.isEmpty()) "none" else Integer.toHexString(uris.joinToString("|").hashCode())

    companion object {
        val NONE = PhotoSet(emptyList(), emptyList())
    }
}

/**
 * Where Your style's words sit and how big: the middle of the lyric as a share of the frame's
 * width and height, and its size against the style's own. The scene keeps it off the edges.
 */
internal data class TextPlace(
    val x: Float = .5f,
    val y: Float = .583f,
    val scale: Float = 1f,
) {
    val key: String get() = String.format(java.util.Locale.US, "%.3f-%.3f-%.2f", x, y, scale)

    /** Kept between videos as "x,y,scale". */
    fun encode(): String = String.format(java.util.Locale.US, "%.3f,%.3f,%.2f", x, y, scale)

    companion object {
        const val MIN_SCALE = .6f
        const val MAX_SCALE = 1.5f

        fun decode(s: String?): TextPlace? {
            val v = s?.split(',')?.mapNotNull { it.toFloatOrNull() }?.takeIf { it.size == 3 } ?: return null
            return TextPlace(v[0].coerceIn(0f, 1f), v[1].coerceIn(0f, 1f), v[2].coerceIn(MIN_SCALE, MAX_SCALE))
        }
    }
}

/** One video to make: a look, and for Your style how its words and photos look. */
internal class LyricSpec(
    val look: LyricVideoLook,
    val text: TextLook = TextLook(),
    val photos: PhotoSet = PhotoSet.NONE,
) {
    val custom get() = look == LyricVideoLook.CUSTOM

    /** Drawn from the person's choices: Your style and Photos. */
    val styled get() = look == LyricVideoLook.CUSTOM || look == LyricVideoLook.PHOTOS

    val id: String =
        if (styled) {
            "${look.name.lowercase()}-${text.style.name.lowercase()}-" + sha(text.encode() + "|" + photos.key).take(12)
        } else {
            look.name.lowercase()
        }

    /** The frame's height on the 1080-wide drawing. */
    val frameH: Float get() = if (styled) text.shape.h else Timeline.H

    override fun equals(other: Any?) = other is LyricSpec && other.id == id

    override fun hashCode() = id.hashCode()
}

private fun sha(s: String) = java.security.MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

/**
 * Everything one lyric video shows. Times are on the video's clock: 0 is the first frame,
 * [seconds] the last.
 */
class LyricVideoData(
    val id: String,
    val title: String,
    val artist: String,
    val cover: Bitmap,
    /** The cover blurred and darkened to fill the frame, made once and shared by every worker. */
    val backdrop: Bitmap,
    /** Taken from the cover. */
    val color: Int,
    val lines: List<VideoLine>,
    val seconds: Float,
    /** Where the clip starts and ends in the song, in ms, for the player-style bar. */
    val songStartMs: Long,
    val songEndMs: Long,
    val songDurationMs: Long,
    val logo: Bitmap,
    val logoWhite: Bitmap,
    /** Which lyric each line is, for fixing its words. */
    val entryIndex: List<Int> = emptyList(),
) {
    /** The cover filling a tall frame, for Photos before any photo is added. */
    val coverFill: Bitmap by lazy { cover.scaledCrop(540, 960) }
}

internal fun lyricScene(
    spec: LyricSpec,
    data: LyricVideoData,
    fonts: VideoFonts,
    beats: List<Beat> = emptyList(),
): YearScene =
    when (spec.look) {
        LyricVideoLook.COVER -> CoverLyricScene(data, fonts)
        LyricVideoLook.POSTER -> PosterLyricScene(data, fonts)
        LyricVideoLook.PAPER -> PaperLyricScene(data, fonts)
        LyricVideoLook.CUSTOM -> StyleLyricScene(data, spec.photos.bitmaps, spec.text, fonts, beats)
        LyricVideoLook.PHOTOS -> StyleLyricScene(data, spec.photos.bitmaps.ifEmpty { listOf(data.coverFill) }, spec.text, fonts, beats, bare = true, even = true)
    }

private const val W = Timeline.W
private const val H = Timeline.H

/**
 * When line [j] comes in and goes out. A line leaves (taking [OUT_S]) before the next one
 * comes in, so two lines never sit half-faded on top of each other.
 */
internal fun inAt(lines: List<VideoLine>, j: Int) = maxOf(if (j == 0) .15f else 0f, lines[j].start - .12f)

internal fun outAt(lines: List<VideoLine>, j: Int, seconds: Float) =
    if (j < lines.lastIndex) lines[j + 1].start - .12f - OUT_S else seconds - .3f

internal const val OUT_S = .2f

/**
 * The line stills and the live preview are taken from: the first one that stays on screen a
 * while, or -1 when there are none. A part chosen on the song can begin with a line already being
 * sung; that line started before the video (its start is below 0) and is gone in a moment, and a
 * still taken from it fell on the first frame, before the words, the song's name and Blazify's
 * mark have come in.
 */
internal fun leadLine(lines: List<VideoLine>, seconds: Float): Int {
    if (lines.isEmpty()) return -1
    fun shown(j: Int) = outAt(lines, j, seconds) - inAt(lines, j)
    return lines.indices.firstOrNull { shown(it) >= .8f } ?: lines.indices.maxBy { shown(it) }
}

/** The Blazify flame and name, small, in a corner the looks leave free. */
internal class Mark(
    private val logo: Bitmap,
    fonts: VideoFonts,
    color: Int,
) {
    private val text = paint(fonts.dmSans, 34f, color, 700)
    private val w = text.measureText("Blazify")

    fun draw(c: Canvas, x: Float, y: Float, alpha: Float, centred: Boolean = false) {
        val total = 42f + 12f + w
        val left = if (centred) (W - total) / 2f else x
        c.drawBitmapAt(logo, left, y, alpha, 42f, 42f)
        text.alpha = (clamp01(alpha) * 255).toInt()
        c.drawText("Blazify", left + 54f, y + 34f, text)
        text.alpha = 255
    }
}

private fun time(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

/**
 * Cover: the song's own art, blurred, fills the frame and slowly comes closer. The cover and
 * title sit at the top above a player's slim bar, and the lyrics scroll like the player's own:
 * the line being sung bright, its words lighting up as they are heard, the others dim around it.
 */
private class CoverLyricScene(
    private val d: LyricVideoData,
    fonts: VideoFonts,
) : YearScene {
    private val art = d.cover.rounded(300, 300, 26f)
    private val titleP = paint(fonts.dmSans, 54f, 0xffffffff.toInt(), 800)
    private val artistP = paint(fonts.dmSans, 38f, 0xc8ffffff.toInt(), 500)
    private val title = layout(d.title, titleP, 600, maxLines = 2)
    private val artist = layout(d.artist, artistP, 600, maxLines = 1)
    private val timeP = paint(fonts.mono, 26f, 0x99ffffff.toInt())
    private val lyricP = paint(fonts.dmSans, 82f, 0xffffffff.toInt(), 800)
    private val blocks = d.lines.map { LyricBlock(it, lyricP, 900, Layout.Alignment.ALIGN_NORMAL, 1.08f) }
    private val tops: List<Float> =
        blocks.runningFold(0f) { acc, b -> acc + b.layout.height + 56f }.dropLast(1)
    private val mark = Mark(d.logoWhite, fonts, 0xe6ffffff.toInt())
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shade =
        Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, H, intArrayOf(0x66000000, 0x22000000, 0x99000000.toInt(), 0xdd000000.toInt()), floatArrayOf(0f, .3f, .7f, 1f), Shader.TileMode.CLAMP)
        }

    override fun draw(c: Canvas, t: Float) {
        // Backdrop, 8 % closer by the end.
        val z = 1f + .08f * seg(t, 0f, d.seconds)
        c.withScale(z, z, W / 2f, H / 2f) { drawBitmap(d.backdrop, null, RectF(0f, 0f, W, H), bitmapFilter) }
        c.drawRect(0f, 0f, W, H, shade)

        // Head: cover, title, artist, the bar.
        val hi = an(t, 0f, .6f, Ease.decel)
        val hy = 150f + (1f - hi) * 30f
        c.drawBitmapAt(art, 90f, hy, hi)
        val tx = 90f + 300f + 44f
        val textTop = hy + (300f - title.height - 12f - artist.height) / 2f
        c.drawLayout(title, tx, textTop, hi)
        c.drawLayout(artist, tx, textTop + title.height + 12f, hi * .9f)
        val by = hy + 300f + 64f
        bar.color = 0x40ffffff
        c.drawRoundRect(90f, by, W - 90f, by + 8f, 4f, 4f, bar.also { it.alpha = (0x40 * hi).toInt() })
        val now = d.songStartMs + (t * 1000).toLong()
        val f = if (d.songDurationMs > 0) clamp01(now / d.songDurationMs.toFloat()) else seg(t, 0f, d.seconds)
        bar.color = withAlpha(mixColor(d.color, 0xffffffff.toInt(), .35f), hi)
        c.drawRoundRect(90f, by, 90f + (W - 180f) * f, by + 8f, 4f, 4f, bar)
        timeP.alpha = (0x99 * hi).toInt()
        c.drawText(time(now), 90f, by + 50f, timeP)
        if (d.songDurationMs > 0) {
            val r = time(d.songDurationMs)
            c.drawText(r, W - 90f - timeP.measureText(r), by + 50f, timeP)
        }

        // Lyrics: the sung line held at the anchor, the list sliding up to it line by line.
        if (blocks.isEmpty()) return
        var focus = tops[0]
        for (j in 1 until blocks.size) focus += an(t, d.lines[j].start - .3f, .5f, Ease.expo) * (tops[j] - tops[j - 1])
        val current = (blocks.indices).lastOrNull { j -> j == 0 || t >= d.lines[j].start - .05f } ?: 0
        val anchor = 1000f
        val show = an(t, inAt(d.lines, 0), .5f, Ease.decel) * (1f - an(t, d.seconds - .35f, .3f, Ease.accel))
        c.withSave {
            clipRect(0f, by + 90f, W, H - 150f)
            blocks.forEachIndexed { j, b ->
                val y = anchor + tops[j] - focus
                if (y > H || y + b.layout.height < by) return@forEachIndexed
                val near = 1f - clamp01(kotlin.math.abs(y - anchor) / 900f)
                val a = (if (j == current) 1f else .38f * near) * show
                b.draw(this, 90f, y, if (j <= current) t else -1f, a, LyricBlock.Mode.FADE)
            }
        }
        mark.draw(c, 90f, H - 120f, .9f * hi)
    }
}

/**
 * Poster: one bold colour from the cover and huge condensed type. Each word punches in on its
 * beat, so the line builds as it is sung; then the whole line lifts away for the next.
 */
private class PosterLyricScene(
    private val d: LyricVideoData,
    fonts: VideoFonts,
) : YearScene {
    // The cover's colour made deep and rich, so the light type always reads on it.
    private val bg =
        FloatArray(3).let { hsv ->
            android.graphics.Color.colorToHSV(d.color, hsv)
            hsv[1] = hsv[1].coerceAtLeast(.55f)
            hsv[2] = hsv[2].coerceIn(.30f, .46f)
            android.graphics.Color.HSVToColor(hsv)
        }
    private val ink = 0xfffff7e8.toInt()
    private val lyricP = paint(fonts.bigShoulders, 150f, ink, 800)
    private val lines = d.lines.map { line -> line.text.uppercase().let { if (it.length == line.text.length) it else line.text } }
    private val layouts = lines.map { layout(it, lyricP, 920, Layout.Alignment.ALIGN_NORMAL, .92f, maxLines = 5) }
    private val art = d.cover.rounded(150, 150, 16f)
    private val titleP = paint(fonts.dmSans, 38f, ink, 800)
    private val artistP = paint(fonts.dmSans, 32f, withAlpha(ink, .75f), 500)
    private val title = layout(d.title, titleP, 620, maxLines = 1)
    private val artist = layout(d.artist, artistP, 620, maxLines = 1)
    private val mark = Mark(d.logoWhite, fonts, withAlpha(ink, .9f))
    private val grain = Grain(11)
    private val block = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun draw(c: Canvas, t: Float) {
        c.drawColor(bg)
        // A darker band sweeps down behind the type once per line, a beat for the eye.
        layouts.forEachIndexed { j, l ->
            val tin = inAt(d.lines, j)
            val tout = outAt(d.lines, j, d.seconds)
            if (t < tin - .1f || t > tout + .4f) return@forEachIndexed
            val pin = an(t, tin, .35f, Ease.expo)
            val pout = an(t, tout, OUT_S, Ease.accel)
            val top = 640f - l.height / 2f + 260f
            block.color = withAlpha(0xff000000.toInt(), .16f * pin * (1f - pout))
            c.drawRect(0f, top - 60f, W * pin, top + l.height + 60f, block)
            val words = d.lines[j].words
            c.withTranslation(80f, top - pout * 220f) {
                val a = 1f - pout
                if (words.isEmpty()) {
                    drawLayout(l, 0f, (1f - pin) * 60f, a * pin)
                    return@withTranslation
                }
                // Each word: invisible until its beat, then in with a little overshoot. Only the word's
                // own letters are drawn, shaped as in the line: cutting the word out of the whole
                // line also caught the vowel signs of Hindi and Nepali words beside and below it,
                // which stick out past their letters, and showed them early as stray marks.
                words.forEach { w ->
                    val p = an(t, w.start - .06f, .22f, Ease.expo)
                    if (p <= 0f) return@forEach
                    val s = lerp(.78f, 1f, p) + .06f * kotlin.math.sin(p * Math.PI).toFloat()
                    drawWord(l, w.from, w.to, s, a * p)
                }
            }
        }
        // Foot: the cover and its name, and Blazify.
        val fi = an(t, .1f, .5f, Ease.decel)
        c.drawBitmapAt(art, 80f, H - 330f, fi)
        c.drawLayout(title, 80f + 150f + 32f, H - 330f + 30f, fi)
        c.drawLayout(artist, 80f + 150f + 32f, H - 330f + 30f + title.height + 8f, fi)
        mark.draw(c, 80f, 150f, .9f * fi)
        grain.draw(c, t, .05f)
    }
}

/**
 * Draws the letters from [from] to [to] of [l] where the layout puts them, scaled by [scale] about
 * their middle. A word broken over two lines is drawn in both parts.
 */
private fun Canvas.drawWord(
    l: StaticLayout,
    from: Int,
    to: Int,
    scale: Float,
    alpha: Float,
) {
    if (alpha <= .004f) return
    val text = l.text
    val start = from.coerceIn(0, text.length)
    val end = to.coerceIn(start, text.length)
    if (end <= start) return
    val p = l.paint
    val old = p.alpha
    p.alpha = (old * alpha.coerceIn(0f, 1f)).toInt()
    var ln = l.getLineForOffset(start)
    while (ln < l.lineCount) {
        val ls = l.getLineStart(ln)
        val le = l.getLineEnd(ln)
        if (ls >= end) break
        val a0 = maxOf(start, ls)
        var a1 = minOf(end, le)
        while (a1 > a0 && text[a1 - 1].isWhitespace()) a1--
        if (a1 > a0) {
            val rtl = l.getParagraphDirection(ln) == Layout.DIR_RIGHT_TO_LEFT
            val x1 = l.getPrimaryHorizontal(a0)
            val x2 = if (a1 >= le) (if (rtl) l.getLineLeft(ln) else l.getLineRight(ln)) else l.getPrimaryHorizontal(a1)
            val left = minOf(x1, x2)
            val cx = (x1 + x2) / 2f
            val cy = (l.getLineTop(ln) + l.getLineBottom(ln)) / 2f
            withScale(scale, scale, cx, cy) {
                drawTextRun(text, a0, a1, ls, le, left, l.getLineBaseline(ln).toFloat(), rtl, p)
            }
        }
        ln++
    }
    p.alpha = old
}

/**
 * Paper: warm paper, the cover as a tilted photo print, and the lyric set in a serif, a marker
 * stroke growing under each word as it is sung, in the cover's colour.
 */
private class PaperLyricScene(
    private val d: LyricVideoData,
    fonts: VideoFonts,
) : YearScene {
    private val paper = 0xfff4efe4.toInt()
    private val ink = 0xff1d1a16.toInt()
    private val markerColor = withAlpha(mixColor(d.color, 0xffffffff.toInt(), .45f), .85f)
    private val print = d.cover.rounded(520, 520, 4f)
    private val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xfffffdf8.toInt() }
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x22000000 }
    private val titleP = paint(fonts.serifItalic, 64f, ink)
    private val artistP = paint(fonts.mono, 26f, withAlpha(ink, .7f), tracking = .12f)
    private val title = layout(d.title, titleP, 900, Layout.Alignment.ALIGN_CENTER, maxLines = 2)
    private val artist = layout(d.artist.uppercase(), artistP, 900, Layout.Alignment.ALIGN_CENTER, maxLines = 1)
    private val lyricP = paint(fonts.serif, 96f, ink)
    private val blocks = d.lines.map { LyricBlock(it, lyricP, 900, Layout.Alignment.ALIGN_CENTER, 1.05f) }
    private val mark = Mark(d.logo, fonts, withAlpha(ink, .85f))
    private val grain = Grain(5)

    override fun draw(c: Canvas, t: Float) {
        c.drawColor(paper)
        val pi = an(t, 0f, .7f, Ease.decel)
        // The print drops onto the page, turned a little.
        val px = (W - 560f) / 2f
        val py = 170f + (1f - pi) * -40f
        c.withRotation(-4f + (1f - pi) * -3f, W / 2f, py + 300f) {
            drawRect(px + 10f, py + 14f, px + 570f, py + 654f, shadow)
            drawRect(px, py, px + 560f, py + 640f, frame)
            drawBitmapAt(print, px + 20f, py + 20f, pi)
        }
        c.drawLayout(title, 90f, 900f, pi)
        c.drawLayout(artist, 90f, 900f + title.height + 18f, pi)
        // One line at a time, in from below, out above.
        val base = 1280f
        blocks.forEachIndexed { j, b ->
            val tin = inAt(d.lines, j)
            val tout = outAt(d.lines, j, d.seconds)
            val a = an(t, tin, .3f, Ease.decel) * (1f - an(t, tout, OUT_S, Ease.accel))
            if (a <= .004f) return@forEachIndexed
            val dy = (1f - an(t, tin, .3f, Ease.decel)) * 36f - an(t, tout, OUT_S, Ease.accel) * 36f
            b.draw(c, 90f, base - b.layout.height / 2f + dy, t, a, LyricBlock.Mode.MARKER, markerColor)
        }
        mark.draw(c, 0f, H - 130f, .85f * pi, centred = true)
        grain.draw(c, t, .04f)
    }
}

private val bitmapFilter = Paint(Paint.FILTER_BITMAP_FLAG)
