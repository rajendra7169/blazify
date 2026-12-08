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
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.text.TextPaint
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
import com.blazify.music.ui.screens.wrapped.share.Timeline.COLLECT
import com.blazify.music.ui.screens.wrapped.share.Timeline.SONG
import com.blazify.music.ui.screens.wrapped.share.Timeline.STATS
import com.blazify.music.ui.screens.wrapped.share.Timeline.moveStart
import com.blazify.music.ui.screens.wrapped.share.Timeline.songEnd

/**
 * VINYL: a record on a deck. It never stops turning (33⅓ rpm); at each cut the next cover opens
 * on its label like an iris while the old one keeps spinning underneath, the background takes on
 * the new cover's colour, and the rank rolls like an odometer.
 */
internal class VinylScene(
    private val d: YearVideoData,
    private val f: VideoFonts,
) : YearScene {
    private companion object {
        const val BASE = 0xff15100c.toInt()
        const val CREAM = 0xfff3e6d0.toInt()
        const val ORANGE = 0xffe0612f.toInt()
        const val AMBER = 0xffffa726.toInt()
        const val DISC = 980
        const val LABEL = 360
        const val SLOT = 168f
        const val SLOT_Y = 1060f
    }

    private val s = d.strings
    private val songs = d.songs
    private val grain = Grain()
    private val wordmark = Wordmark(d.logo, f, CREAM)
    private val cream65 = withAlpha(CREAM, .65f)

    // ---- baked once ----
    private val disc: Bitmap = bakeDisc()
    private val logoLabel: Bitmap = bakeLogoLabel()
    private val labels = songs.map { it.cover.circle(LABEL) }
    private val labelShaders = (listOf(logoLabel) + labels).map { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
    private val polaroids = songs.map { song -> song.photo?.let { bakePolaroid(it, song.artist) } }
    private val slots = songs.map { it.cover.rounded(SLOT.toInt(), SLOT.toInt(), 12f) }
    private val flyShader = BitmapShader(songs[4].cover.scaledCrop(400, 400), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    private val vignette = Paint().apply {
        shader = RadialGradient(540f, 864f, 1500f, intArrayOf(0, 0, 0x73000000), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP)
    }
    private val sheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = SweepGradient(0f, 0f, intArrayOf(0, 0x17ffffff, 0, 0, 0x12ffffff, 0, 0), floatArrayOf(0f, .105f, .18f, .545f, .605f, .68f, 1f))
    }
    private val bg = Paint()
    private val shapePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66000000; maskFilter = BlurMaskFilter(30f, BlurMaskFilter.Blur.NORMAL) }

    // ---- text ----
    private val titleP = paint(f.fraunces, 76f, CREAM, 650)
    private val artistP = paint(f.dmSans, 34f, cream65, 500)
    private val lyricP = paint(f.dmSans, 58f, CREAM, 700, -.01f)
    private val kickerP = paint(f.dmSans, 28f, AMBER, 700, .12f)
    private val titles = songs.map { layout(it.title, titleP, 936, maxLines = 1) }
    private val artists = songs.map { layout(it.artist, artistP, 936, maxLines = 1) }
    private val lyrics = songs.mapIndexed { k, song -> LyricStack(song.lines, lyricP, 936, k, spacing = 1.12f) }
    private val playsL = songs.map { layout(s.plays(it.plays), paint(f.dmSans, 32f, cream65, 500, .02f), 936) }
    private val kicker = layout(s.topSong.uppercase(), kickerP, 600)
    private val rankP = paint(f.frauncesItalic, 200f, ORANGE, 700, -.02f)
    private val noP = paint(f.fraunces, 64f, ORANGE, 500)
    private val rankCells = listOf("") + songs.map { it.rank } + ""

    private val introKicker = layout(s.title.uppercase(), kickerP, 936)
    private val intro1 = layout(s.introYour, paint(f.fraunces, 150f, CREAM, 650), 1000, maxLines = 1)
    private val intro2 = layout(s.introInMusic, paint(f.frauncesItalic, 150f, AMBER, 500), 1000, maxLines = 1)

    private val statLabel = layout(s.minutesLabel.uppercase(), kickerP, 936)
    private val bigNum = paint(f.fraunces, 290f, CREAM, 700, -.03f).apply { fontFeatureSettings = "tnum" }
    private val statSub = layout(s.days, paint(f.frauncesItalic, 64f, withAlpha(CREAM, .8f), 400), 936)
    private val smallNum = paint(f.fraunces, 64f, CREAM, 700)
    private val statA = layout(s.songsPlayed, artistP, 440)
    private val statB = layout(s.artists, artistP, 440)

    private val headP = paint(f.fraunces, 104f, CREAM, 650)
    private val headYearP = paint(f.frauncesItalic, 104f, AMBER, 650)
    private val slotNumP = paint(f.dmSans, 26f, cream65, 500, .08f)
    private val collectLine = layout(d.topArtist?.let(s.artistOfYearLine) ?: "", paint(f.frauncesItalic, 56f, CREAM, 500), 936)
    private val collectStat = layout(s.recap, artistP, 936)
    private val ld = Landing()

    override fun draw(
        c: Canvas,
        t: Float,
    ) {
        // Background: 40 % of the cover's colour mixed into the deck, crossing over 600 ms at each cut.
        var tint = mixColor(AMBER, BASE, .72f)
        songs.forEachIndexed { k, song -> tint = mixColor(tint, mixColor(song.color, BASE, .6f), an(t, moveStart(k), .6f, Ease.sine)) }
        tint = mixColor(tint, mixColor(AMBER, BASE, .72f), an(t, COLLECT, .6f, Ease.sine))
        bg.shader = RadialGradient(842f, 614f, 1300f, intArrayOf(tint, BASE), floatArrayOf(0f, .72f), Shader.TileMode.CLAMP)
        c.drawColor(BASE)
        c.drawRect(0f, 0f, Timeline.W, Timeline.H, bg)
        c.drawRect(0f, 0f, Timeline.W, Timeline.H, vignette)

        // Polaroids of the artists sit behind the record: odd ranks low, even ranks high.
        songs.indices.forEach { k ->
            val pol = polaroids[k] ?: return@forEach
            val pi = an(t, SONG[k] + .6f, .5f, Ease.expo)
            val po = an(t, songEnd(k), .3f, Ease.accel)
            if (pi <= 0f || po >= 1f) return@forEach
            val yRest = if (k % 2 == 1) 470f else 880f
            c.drawBitmapAt(pol, 720f + (1f - pi) * 420f - 40f, yRest + po * 700f - 40f)
        }

        drawRecord(c, t)

        // Rank, top right.
        val no = an(t, SONG[0] - .19f, .38f, Ease.expo) * (1f - an(t, COLLECT, .2f, Ease.accel))
        val idx = rankIndex(t) + an(t, COLLECT, .38f, Ease.expo)
        val digitsW = rankP.measureText("00")
        c.odometer(rankCells, idx, 1008f - digitsW - 10f, 228f, 200f, rankP, digitsW + 10f, rightAlign = true, colorOf = { if (it == 5) AMBER else ORANGE }, baseline = 172f)
        if (no > 0f) {
            noP.alpha = (no * 255).toInt()
            c.drawText("№", 1008f - digitsW - 24f - noP.measureText("№"), 228f + 94f, noP)
            noP.alpha = 255
        }
        land(ld, t, SONG[4] + .1f, COLLECT)
        c.drawLayout(kicker, 72f, 250f + ld.dy, ld.alpha)

        // Each song's words.
        songs.indices.forEach { k ->
            val tin = SONG[k] - .05f
            val out = songEnd(k)
            if (t < tin - .1f || t > out + .3f) return@forEach
            land(ld, t, tin, out)
            c.drawLayout(titles[k], 72f, 1316f + ld.dy, ld.alpha)
            land(ld, t, tin + .07f, out)
            c.drawLayout(artists[k], 72f, 1404f + ld.dy, ld.alpha)
            if (lyrics[k].isEmpty) {
                land(ld, t, SONG[k] + .3f, out)
                c.drawLayout(playsL[k], 72f, 1478f + ld.dy, ld.alpha)
            } else {
                lyrics[k].draw(c, 72f, 1462f, t, LyricBlock.Mode.FADE)
            }
        }

        // Opening.
        if (t < STATS + .5f) {
            land(ld, t, .4f, STATS)
            c.drawLayout(introKicker, 72f, 1220f + ld.dy, ld.alpha)
            c.drawLayout(intro1, 72f, 1268f + ld.dy, ld.alpha)
            land(ld, t, .47f, STATS)
            c.drawLayout(intro2, 72f, 1420f + ld.dy, ld.alpha)
        }

        // Minutes.
        if (t > STATS && t < moveStart(0) + .4f) {
            val out = moveStart(0)
            land(ld, t, STATS + .2f, out)
            c.drawLayout(statLabel, 72f, 300f + ld.dy, ld.alpha)
            bigNum.alpha = (ld.alpha * 255).toInt()
            c.drawText(fmt((d.minutes * an(t, STATS + .25f, .9f, Ease.expo)).toLong()), 64f, 350f + 250f + ld.dy, bigNum)
            land(ld, t, STATS + 1f, out)
            c.drawLayout(statSub, 72f, 690f + ld.dy, ld.alpha)
            land(ld, t, STATS + 1.1f, out)
            smallStat(c, fmt(d.songsPlayed.toLong()), statA, 72f, ld)
            land(ld, t, STATS + 1.17f, out)
            smallStat(c, fmt(d.artistCount.toLong()), statB, 520f, ld)
        }

        if (t > COLLECT) drawCollect(c, t)
        wordmark.draw(c, t)
        grain.draw(c, t, .06f)
    }

    private fun smallStat(
        c: Canvas,
        n: String,
        label: android.text.StaticLayout,
        x: Float,
        l: Landing,
    ) {
        smallNum.alpha = (l.alpha * 255).toInt()
        c.drawText(n, x, 830f + 60f + l.dy, smallNum)
        c.drawLayout(label, x, 830f + 78f + l.dy, l.alpha)
    }

    private fun drawRecord(
        c: Canvas,
        t: Float,
    ) {
        val m0 = moveStart(0)
        val x = keyed(t, -620f, Move(0f, 370f, .6f, Ease.expo), Move(STATS, 300f, .65f, Ease.sine), Move(m0, 370f, .65f, Ease.sine), Move(COLLECT, 540f, .55f, Ease.expo))
        val y = keyed(t, 780f, Move(0f, 780f, .6f, Ease.expo), Move(STATS, 1560f, .65f, Ease.sine), Move(m0, 780f, .65f, Ease.sine), Move(COLLECT, 660f, .55f, Ease.expo))
        val dia = keyed(t, 980f, Move(COLLECT, 640f, .55f, Ease.expo))
        val sc = dia / DISC
        val angle = (t * 200f) % 360f // 33⅓ rpm, never stops
        c.withSave {
            translate(x, y)
            scale(sc, sc)
            val pad = (disc.width - DISC) / 2f
            drawBitmap(disc, -DISC / 2f - pad, -DISC / 2f - pad, bitmapPaint)
            withSave {
                rotate(-t * 12f)
                drawCircle(0f, 0f, DISC / 2f - 2f, sheen)
            }
            // Labels: #1's is 11 % larger while it plays.
            val lab = 1f + .11f * an(t, moveStart(4), .75f, Ease.expo) - .11f * an(t, COLLECT, .55f, Ease.expo)
            rotate(angle)
            scale(lab, lab)
            drawLabel(0, LABEL / 2f)
            songs.indices.forEach { k ->
                val p = an(t, SONG[k] - .21f, .42f, Ease.expo)
                if (p > 0f) drawLabel(k + 1, p * LABEL / 2f)
            }
            shapePaint.shader = null
            shapePaint.color = BASE
            drawCircle(0f, 0f, 10f, shapePaint)
        }
    }

    private val labelMatrix = Matrix()

    private fun Canvas.drawLabel(
        i: Int,
        r: Float,
    ) {
        labelMatrix.setTranslate(-LABEL / 2f, -LABEL / 2f)
        labelShaders[i].setLocalMatrix(labelMatrix)
        shapePaint.shader = labelShaders[i]
        drawCircle(0f, 0f, r, shapePaint)
    }

    private fun slotX(k: Int) = 72f + (4 - k) * (SLOT + 24f)

    private fun drawCollect(
        c: Canvas,
        t: Float,
    ) {
        land(ld, t, COLLECT + .1f, null)
        headP.alpha = (ld.alpha * 255).toInt()
        headYearP.alpha = headP.alpha
        val head = s.title
        val yr = d.year.toString()
        val at = head.indexOf(yr)
        val base = 236f + 92f + ld.dy
        if (at >= 0) {
            val before = head.substring(0, at)
            val after = head.substring(at + yr.length)
            var x = 72f
            c.drawText(before, x, base, headP)
            x += headP.measureText(before)
            c.drawText(yr, x, base, headYearP)
            x += headYearP.measureText(yr)
            c.drawText(after, x, base, headP)
        } else {
            c.drawText(head, 72f, base, headP)
        }

        songs.indices.reversed().forEach { k ->
            if (k == 4) {
                // #1 flies out of the label into the first slot.
                val p = an(t, COLLECT, .55f, Ease.expo)
                val x = lerp(170f, slotX(k), p)
                val y = lerp(580f, SLOT_Y, p)
                val w = lerp(400f, SLOT, p)
                c.drawRoundRect(RectF(x + 4f, y + 16f, x + w - 4f, y + w + 16f), 12f, 12f, shadow)
                labelMatrix.setScale(w / 400f, w / 400f)
                labelMatrix.postTranslate(x, y)
                flyShader.setLocalMatrix(labelMatrix)
                shapePaint.shader = flyShader
                c.drawRoundRect(RectF(x, y, x + w, y + w), lerp(200f, 12f, p), lerp(200f, 12f, p), shapePaint)
                shapePaint.shader = null
            } else {
                val p = an(t, COLLECT + .12f + (3 - k) * .07f, .5f, Ease.expo)
                if (p > 0f) {
                    val y = SLOT_Y + (1f - p) * 160f
                    shadow.alpha = (p * 0x66).toInt()
                    c.drawRoundRect(RectF(slotX(k) + 4f, y + 16f, slotX(k) + SLOT - 4f, y + SLOT + 16f), 12f, 12f, shadow)
                    shadow.alpha = 0x66
                    c.drawBitmapAt(slots[k], slotX(k), y, p)
                }
            }
            land(ld, t, COLLECT + .3f + (4 - k) * .04f, null, 16f)
            slotNumP.alpha = (ld.alpha * 255).toInt()
            c.drawText(songs[k].rank, slotX(k), SLOT_Y + SLOT + 14f + 26f + ld.dy, slotNumP)
        }
        land(ld, t, COLLECT + .55f, null)
        c.drawLayout(collectLine, 72f, 1300f + ld.dy, ld.alpha)
        land(ld, t, COLLECT + .62f, null)
        c.drawLayout(collectStat, 72f, 1440f + ld.dy, ld.alpha)
    }

    // ---------- baking ----------

    private fun bakeDisc(): Bitmap {
        val pad = 70
        val size = DISC + pad * 2
        val b = createBitmap(size, size)
        val c = Canvas(b)
        val cx = size / 2f
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = 0x99000000.toInt()
        p.maskFilter = BlurMaskFilter(45f, BlurMaskFilter.Blur.NORMAL)
        c.drawCircle(cx, cx + 50f, DISC / 2f, p)
        p.maskFilter = null
        p.color = 0xff0c0c0c.toInt()
        c.drawCircle(cx, cx, DISC / 2f, p)
        // Grooves: fine rings, a little lighter every 4 px.
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.4f
        p.color = 0xff1a1a1a.toInt()
        var r = DISC / 2f * .39f
        while (r < DISC / 2f * .965f) {
            c.drawCircle(cx, cx, r, p)
            r += 4f
        }
        // The smooth run-in at the edge and the ring around the label.
        p.strokeWidth = DISC / 2f * .024f
        p.color = 0x12ffffff
        c.drawCircle(cx, cx, DISC / 2f * .982f, p)
        p.strokeWidth = 3f
        p.color = 0x0dffffff
        c.drawCircle(cx, cx, DISC / 2f * .381f, p)
        p.color = 0xff050505.toInt()
        p.strokeWidth = 2f
        c.drawCircle(cx, cx, DISC / 2f - 1f, p)
        return b
    }

    private fun bakeLogoLabel(): Bitmap {
        val b = createBitmap(LABEL, LABEL)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = RadialGradient(LABEL / 2f, LABEL / 2f, LABEL / 2f, intArrayOf(0xffffb74d.toInt(), AMBER, 0xfff57c00.toInt()), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(LABEL / 2f, LABEL / 2f, LABEL / 2f, p)
        val lw = LABEL * .46f
        c.drawBitmap(d.logoWhite, null, RectF((LABEL - lw) / 2f, (LABEL - lw) / 2f, (LABEL + lw) / 2f, (LABEL + lw) / 2f), Paint(Paint.FILTER_BITMAP_FLAG))
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = 20f
        p.color = 0x2e000000
        c.drawCircle(LABEL / 2f, LABEL / 2f, LABEL / 2f - 10f, p)
        return b
    }

    private fun bakePolaroid(
        photo: Bitmap,
        name: String,
    ): Bitmap {
        val pad = 40
        val b = createBitmap(300 + pad * 2, 380 + pad * 2)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = 0x73000000
        p.maskFilter = BlurMaskFilter(24f, BlurMaskFilter.Blur.NORMAL)
        c.drawRect(pad + 6f, pad + 24f, pad + 294f, pad + 390f, p)
        p.maskFilter = null
        p.color = CREAM
        c.drawRect(pad.toFloat(), pad.toFloat(), pad + 300f, pad + 380f, p)
        val img = photo.scaledCrop(276, 300).filtered(ColorMatrix().apply { setSaturation(.85f) })
        c.drawBitmap(img, pad + 12f, pad + 12f, null)
        val tp: TextPaint = paint(f.frauncesItalic, 28f, 0xff2b1d12.toInt(), 500)
        var label = name
        while (tp.measureText(label) > 270f && label.length > 3) label = label.dropLast(2) + "…"
        c.drawText(label, pad + 150f - tp.measureText(label) / 2f, pad + 312f + 46f, tp)
        return b
    }
}
