/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped.share

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.text.Layout
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
import androidx.core.graphics.withTranslation
import com.blazify.music.ui.screens.wrapped.share.Timeline.COLLECT
import com.blazify.music.ui.screens.wrapped.share.Timeline.SONG
import com.blazify.music.ui.screens.wrapped.share.Timeline.STATS
import com.blazify.music.ui.screens.wrapped.share.Timeline.moveStart
import com.blazify.music.ui.screens.wrapped.share.Timeline.songEnd

/**
 * NEON: one camera gliding down a street of signs. The frame around each cover is a lit tube: it
 * un-draws as the camera leaves, draws itself onto the next cover from the corner, and flickers
 * once. Glow sits on display type only; lyrics stay plain so they can be read.
 */
internal class NeonScene(
    private val d: YearVideoData,
    private val f: VideoFonts,
) : YearScene {
    private companion object {
        const val BG = 0xff07060d.toInt()
        const val BG2 = 0xff140b26.toInt()
        const val CYAN = 0xff3cf2ff.toInt()
        const val MAG = 0xffff3ea5.toInt()
        const val AMBER = 0xffffb347.toInt()
        const val TEXT = 0xfff5f7ff.toInt()
        const val SIGN = 1720f
        val COLS = intArrayOf(CYAN, MAG, CYAN, MAG, AMBER)
    }

    private val s = d.strings
    private val songs = d.songs
    private val grain = Grain(11)
    private val wordmark = Wordmark(d.logo, f, TEXT)
    private val text70 = withAlpha(TEXT, .7f)
    private fun tube(c: Int) = mixColor(0xffffffff.toInt(), c, .45f)

    private val sky = Paint().apply { shader = LinearGradient(0f, 0f, 0f, Timeline.H, BG, BG2, Shader.TileMode.CLAMP) }
    private val scan =
        Paint().apply {
            val b = createBitmap(1, 4)
            b.setPixel(0, 3, 0x08ffffff)
            shader = BitmapShader(b, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        }

    // ---- the cover frame: one path, glow baked per colour ----
    private val frameRect = RectF(136f, 312f, 944f, 1120f)
    private val framePath = Path().apply { addRoundRect(frameRect, 28f, 28f, Path.Direction.CW) }
    private val frameLen = PathMeasure(framePath, true).length
    private val frameMeasure = PathMeasure(framePath, true)
    private val glowFor = mutableMapOf<Int, Bitmap>()
    private fun glow(c: Int) = glowFor.getOrPut(c) { bakeFrameGlow(c) }
    private val tubePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4f; strokeCap = Paint.Cap.ROUND }
    private val seg = Path()

    // ---- signs ----
    private class Sign(
        val back: Bitmap?,
        val art: Bitmap,
        val rank: Pair<Bitmap, Float>,
        val title: Pair<Bitmap, Float>,
        val artist: android.text.StaticLayout,
        val lyric: LyricStack,
        val plays: android.text.StaticLayout,
        val color: Int,
    )

    private val lyricP = paint(f.dmSans, 56f, TEXT, 700, -.01f)
    private val signs =
        songs.mapIndexed { k, song ->
            val c = COLS[k]
            Sign(
                back = song.photo?.let { bakeBackdrop(it, c) },
                art = song.cover.rounded(760, 760, 20f),
                rank = bakeGlowText("#" + song.rank, paint(f.bigShoulders, 96f, TEXT, tracking = .02f), c),
                title = fitGlow(song.title.uppercase(), paint(f.bigShoulders, 112f, TEXT, tracking = .02f), 936f, c),
                artist = layout(song.artist, paint(f.dmSans, 34f, text70, 500), 936, Layout.Alignment.ALIGN_CENTER, maxLines = 1),
                lyric = LyricStack(song.lines, lyricP, 936, k, Layout.Alignment.ALIGN_CENTER, 1.15f),
                plays = layout(s.plays(song.plays).uppercase(), paint(f.mono, 30f, withAlpha(TEXT, .6f), 500, .06f), 936, Layout.Alignment.ALIGN_CENTER),
                color = c,
            )
        }
    private val kick = layout(s.topSong.uppercase(), paint(f.mono, 28f, text70, 500, .08f), 700)

    private val introYour = bakeGlowText(s.introYour.substringBefore(d.year.toString()).trim().uppercase().ifEmpty { s.introYour.uppercase() }, paint(f.bigShoulders, 210f, TEXT), CYAN)
    private val introYear = bakeGlowText(d.year.toString(), paint(f.bigShoulders, 400f, TEXT), AMBER, 1.4f)
    private val introMusic = bakeGlowText(s.introInMusic.trimEnd('.').uppercase(), paint(f.bigShoulders, 210f, TEXT), CYAN)
    private val introName = layout(s.title.uppercase() + " · BLAZIFY", paint(f.mono, 30f, text70, 500, .08f), 936)

    private val statLabel = bakeGlowText(s.minutesLabel.uppercase(), paint(f.mono, 32f, TEXT, 500, .08f), CYAN, .6f)
    private val bigNum = paint(f.bigShoulders, 360f, tube(AMBER)).apply { fontFeatureSettings = "tnum"; setShadowLayer(24f, 0f, 0f, withAlpha(AMBER, .5f)) }
    private val statSub = layout(s.days.uppercase(), paint(f.mono, 32f, text70, 500, .08f), 936)
    private val midNum = paint(f.bigShoulders, 150f, TEXT)
    private val monoSmall = paint(f.mono, 28f, withAlpha(TEXT, .65f), 500, .08f)

    private val head = bakeGlowText(s.title.uppercase(), paint(f.bigShoulders, 130f, TEXT), AMBER)
    private val rowTitles = (4 downTo 0).map { k -> fitGlow(songs[k].title.uppercase(), paint(f.bigShoulders, 60f, TEXT, tracking = .02f), 640f, COLS[k], .6f) }
    private val rowCovers = (4 downTo 0).map { k -> songs[k].cover.rounded(140, 140, 10f) }
    private val rowMeasures = (0 until 5).map { i ->
        val y = 440f + i * 176f
        PathMeasure(Path().apply { addRoundRect(RectF(158f, y - 7f, 322f, y + 157f), 16f, 16f, Path.Direction.CW) }, true)
    }
    private val rowArtist = paint(f.dmSans, 28f, withAlpha(TEXT, .65f), 500)
    private val rowRank = paint(f.mono, 30f, withAlpha(TEXT, .6f), 500)
    private val aoyName = d.topArtist?.let { fitGlow(it.uppercase(), paint(f.bigShoulders, 100f, TEXT), 936f, CYAN) }
    private val recap = layout(s.recap.uppercase(), monoSmall, 936)
    private val aoyLabel = layout(s.artistOfYear.uppercase(), monoSmall, 936)
    private val ld = Landing()
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 4f; strokeCap = Paint.Cap.ROUND }

    override fun draw(
        c: Canvas,
        t: Float,
    ) {
        c.drawRect(0f, 0f, Timeline.W, Timeline.H, sky)
        val moves = buildList {
            add(Move(STATS, 1f, .7f, Ease.quint))
            songs.indices.forEach { k -> add(Move(moveStart(k), k + 2f, .7f, Ease.quint)) }
            add(Move(COLLECT, 7f, .7f, Ease.quint))
        }
        val cam = keyed(t, 0f, *moves.toTypedArray())

        for (i in 0..7) {
            val top = (i - cam) * SIGN
            if (top > Timeline.H || top < -SIGN - 200f) continue
            c.withTranslation(0f, top) {
                when (i) {
                    0 -> drawIntro(this, t)
                    1 -> drawStats(this, t)
                    7 -> drawFinale(this, t)
                    else -> drawSong(this, t, i - 2, cam)
                }
            }
        }
        c.drawRect(0f, 0f, Timeline.W, Timeline.H, scan)
        wordmark.draw(c, t)
        grain.draw(c, t, .045f)
    }

    private fun drawIntro(
        c: Canvas,
        t: Float,
    ) {
        line.color = tube(AMBER)
        line.setShadowLayer(10f, 0f, 0f, withAlpha(AMBER, .8f))
        val p = an(t, 0f, .5f, Ease.expo)
        if (p > 0f) c.drawLine(72f, 1212f, 72f + 936f * p, 1212f, line)
        listOf(introYour to 440f, introYear to 620f, introMusic to 980f).forEachIndexed { i, (g, y) ->
            land(ld, t, .2f + i * .07f, null, 30f)
            c.drawBitmapAt(g.first, 72f - g.second, y - g.second + ld.dy, ld.alpha)
        }
        land(ld, t, .54f, null, 20f)
        c.drawLayout(introName, 72f, 1250f + ld.dy, ld.alpha)
    }

    private fun drawStats(
        c: Canvas,
        t: Float,
    ) {
        land(ld, t, STATS + .3f, null, 20f)
        c.drawBitmapAt(statLabel.first, 72f - statLabel.second, 380f - statLabel.second + ld.dy, ld.alpha)
        land(ld, t, STATS + .3f, null, 30f)
        bigNum.alpha = (ld.alpha * 255).toInt()
        c.drawText(fmt((d.minutes * an(t, STATS + .35f, .9f, Ease.expo)).toLong()), 60f, 440f + 330f + ld.dy, bigNum)
        land(ld, t, STATS + 1.1f, null, 20f)
        c.drawLayout(statSub, 72f, 800f + ld.dy, ld.alpha)
        smallStat(c, t, STATS + 1.1f, fmt(d.songsPlayed.toLong()), s.songsPlayed, 72f)
        smallStat(c, t, STATS + 1.17f, fmt(d.artistCount.toLong()), s.artists, 560f)
    }

    private fun smallStat(
        c: Canvas,
        t: Float,
        at: Float,
        n: String,
        label: String,
        x: Float,
    ) {
        land(ld, t, at, null, 20f)
        midNum.alpha = (ld.alpha * 255).toInt()
        c.drawText(n, x, 960f + 135f + ld.dy, midNum)
        monoSmall.alpha = (ld.alpha * 0.65f * 255).toInt()
        c.drawText(label.uppercase(), x, 960f + 180f + ld.dy, monoSmall)
        monoSmall.alpha = (0.65f * 255).toInt()
    }

    private fun drawSong(
        c: Canvas,
        t: Float,
        k: Int,
        cam: Float,
    ) {
        val g = signs[k]
        // The artist's photo, duotoned, drifting slower than the street.
        g.back?.let { c.drawBitmapAt(it, 0f, -100f + ((k + 2) - cam) * 520f, 1f, Timeline.W, Timeline.H) }

        val push = 1f + .04f * seg(t, SONG[k], songEnd(k))
        c.withSave {
            scale(push, push, 540f, 720f)
            drawBitmap(g.art, 160f, 340f, bitmapPaint)
        }

        val m = moveStart(k)
        val next = if (k < 4) moveStart(k + 1) else COLLECT
        val on = an(t, m + .2f, .35f, Ease.expo)
        val off = an(t, next, .35f, Ease.accel)
        val fl = flicker(t, m + .55f)
        val lit = on * (1f - off) * fl
        if (on > 0f && off < 1f) {
            seg.reset()
            if (off > 0f) frameMeasure.getSegment(frameLen * off, frameLen, seg, true) else frameMeasure.getSegment(0f, frameLen * on, seg, true)
            tubePaint.color = tube(g.color)
            tubePaint.alpha = (fl * 255).toInt()
            c.drawPath(seg, tubePaint)
            val gl = glow(g.color)
            c.drawBitmapAt(gl, frameRect.left - 60f, frameRect.top - 60f, lit)
        }
        val textOn = .25f + .75f * on * fl
        c.drawBitmapAt(g.rank.first, 72f - g.rank.second, 150f - g.rank.second, textOn)
        if (k == 4) c.drawLayout(kick, 250f, 180f, 1f)
        c.drawBitmapAt(g.title.first, 540f - (g.title.first.width) / 2f, 1160f - g.title.second, textOn)
        c.drawLayout(g.artist, 72f, 1284f)
        if (g.lyric.isEmpty) {
            land(ld, t, SONG[k] + .3f, null, 20f)
            c.drawLayout(g.plays, 72f, 1360f + ld.dy, ld.alpha)
        } else {
            g.lyric.draw(c, 72f, 1350f, t, LyricBlock.Mode.FADE)
        }
    }

    private fun drawFinale(
        c: Canvas,
        t: Float,
    ) {
        c.drawBitmapAt(head.first, 72f - head.second, 236f - head.second)
        (0 until 5).forEach { i ->
            val k = 4 - i
            val y = 440f + i * 176f
            val p = an(t, COLLECT + .35f + i * .07f, .35f, Ease.expo)
            val a = .25f + .75f * p
            rowRank.alpha = (a * .6f * 255).toInt()
            c.drawText(songs[k].rank, 72f, y + 86f, rowRank)
            c.drawBitmapAt(rowCovers[i], 170f, y + 5f, a)
            // A small tube draws round each cover, one after another.
            seg.reset()
            rowMeasures[i].getSegment(0f, rowMeasures[i].length * p, seg, true)
            tubePaint.color = tube(COLS[k])
            tubePaint.strokeWidth = 3f
            tubePaint.setShadowLayer(8f, 0f, 0f, withAlpha(COLS[k], .7f))
            c.drawPath(seg, tubePaint)
            tubePaint.clearShadowLayer()
            tubePaint.strokeWidth = 4f
            val tt = rowTitles[i]
            c.drawBitmapAt(tt.first, 350f - tt.second, y + 22f - tt.second, a)
            rowArtist.alpha = (a * .65f * 255).toInt()
            c.drawText(songs[k].artist, 350f, y + 120f, rowArtist)
        }
        land(ld, t, COLLECT + .75f, null, 20f)
        if (aoyName != null) {
            c.drawLayout(aoyLabel, 72f, 1340f + ld.dy, ld.alpha)
            land(ld, t, COLLECT + .8f, null, 20f)
            c.drawBitmapAt(aoyName.first, 72f - aoyName.second, 1382f - aoyName.second + ld.dy, ld.alpha)
        }
        land(ld, t, COLLECT + .87f, null, 20f)
        c.drawLayout(recap, 72f, 1494f + ld.dy, ld.alpha)
    }

    private fun flicker(
        t: Float,
        t0: Float,
    ): Float {
        val x = t - t0
        if (x < 0f || x > .14f) return 1f
        return floatArrayOf(1f, .35f, 1f, .6f, 1f)[(x / .028f).toInt().coerceAtMost(4)]
    }

    // ---------- baking ----------

    /** Shrinks the type until [text] fits [max] px, then bakes it with its glow. */
    private fun fitGlow(
        text: String,
        p: android.text.TextPaint,
        max: Float,
        c: Int,
        strength: Float = 1f,
    ): Pair<Bitmap, Float> {
        while (p.measureText(text) > max && p.textSize > 24f) p.textSize *= .94f
        return bakeGlowText(text, p, c, strength)
    }

    private fun bakeFrameGlow(c: Int): Bitmap {
        val b = createBitmap((frameRect.width() + 120).toInt(), (frameRect.height() + 120).toInt())
        val cv = Canvas(b)
        val r = RectF(60f, 60f, 60f + frameRect.width(), 60f + frameRect.height())
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 6f }
        p.color = withAlpha(c, .35f)
        p.maskFilter = BlurMaskFilter(24f, BlurMaskFilter.Blur.NORMAL)
        cv.drawRoundRect(r, 28f, 28f, p)
        p.color = withAlpha(c, .7f)
        p.maskFilter = BlurMaskFilter(6f, BlurMaskFilter.Blur.NORMAL)
        cv.drawRoundRect(r, 28f, 28f, p)
        return b
    }

    /** Grey photo, shadows dark, highlights in the sign's colour, soft, fading out at top and bottom, at 18 %. */
    private fun bakeBackdrop(
        photo: Bitmap,
        tint: Int,
    ): Bitmap {
        val duo = grayscale(1.2f, .9f).apply {
            postConcat(ColorMatrix().apply { setScale(((tint shr 16) and 0xff) / 255f, ((tint shr 8) and 0xff) / 255f, (tint and 0xff) / 255f, 1f) })
        }
        val g = photo.scaledCrop(540, 960).filtered(duo).softBlur(6)
        val out = createBitmap(540, 960)
        val c = Canvas(out)
        val p = Paint(Paint.FILTER_BITMAP_FLAG)
        p.alpha = (0.18f * 255).toInt()
        c.drawBitmap(g, 0f, 0f, p)
        val fade = Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, 960f, intArrayOf(0, 0xff000000.toInt(), 0xff000000.toInt(), 0), floatArrayOf(0f, .22f, .7f, 1f), Shader.TileMode.CLAMP)
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        c.drawRect(0f, 0f, 540f, 960f, fade)
        return out
    }
}
