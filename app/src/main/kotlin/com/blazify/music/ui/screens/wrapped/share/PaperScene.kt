/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped.share

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
import androidx.core.graphics.withTranslation
import com.blazify.music.ui.screens.wrapped.share.Timeline.COLLECT
import com.blazify.music.ui.screens.wrapped.share.Timeline.SONG
import com.blazify.music.ui.screens.wrapped.share.Timeline.STATS
import com.blazify.music.ui.screens.wrapped.share.Timeline.moveDur
import com.blazify.music.ui.screens.wrapped.share.Timeline.moveStart
import com.blazify.music.ui.screens.wrapped.share.Timeline.songEnd

/**
 * PAPER: a magazine laid out as spreads side by side. Between songs the text and the pictures
 * slide at slightly different times, so the layers peel apart and meet again; the giant rank
 * number never leaves, it rolls to the next one, and at the end shrinks into the contents page.
 * Each new cover arrives with a hard top-to-bottom wipe, like a page being printed.
 */
internal class PaperScene(
    private val d: YearVideoData,
    private val f: VideoFonts,
) : YearScene {
    private companion object {
        const val PAPER = 0xfff4efe6.toInt()
        const val INK = 0xff141210.toInt()
        const val INK2 = 0xff6b645a.toInt()
        const val RULE = 0xffd9d1c3.toInt()
        const val ACC = 0xffe8541e.toInt()
        const val W = 1080f
        const val ROW0 = 480f
        const val STEP = 172f
    }

    private val s = d.strings
    private val songs = d.songs
    private val grain = Grain(5)
    private val wordmark = Wordmark(d.logo, f, INK)
    private val rule = Paint().apply { color = RULE }
    private val ld = Landing()

    private val folioP = paint(f.mono, 24f, INK2, 400, .06f)
    private val capP = paint(f.mono, 22f, INK2, 400, .06f)
    private val serif = { size: Float, color: Int -> paint(f.serif, size, color, tracking = -.01f) }
    private val serifI = { size: Float, color: Int -> paint(f.serifItalic, size, color) }
    private val bodyP = paint(f.dmSans, 32f, INK2, 500)

    // spread 0
    private val h1 = layout(s.introYour + ",", serif(200f, INK), 1000, spacing = .9f, maxLines = 1)
    private val h2 = layout(s.introInMusic, serifI(200f, ACC), 1000, spacing = .9f, maxLines = 1)
    private val h3 = layout(s.issueFor, bodyP, 936)

    // spread 1
    private val bigNum = paint(f.serif, 300f, INK, tracking = -.03f).apply { fontFeatureSettings = "tnum" }
    private val statSub = layout(s.days, serifI(72f, INK), 936, spacing = 1.0f)
    private val midNum = paint(f.serif, 140f, INK)

    // spreads 2–6
    private val arts = songs.map { printed(it.cover.scaledCrop(616, 616)) }
    private val photos = songs.map { song -> song.photo?.let { printed(it.scaledCrop(216, 276).filtered(grayscale(1.15f))) } }
    private val titles = songs.map { layout(it.title, serif(96f, INK), 936, spacing = .95f, maxLines = 1) }
    private val artistsL = songs.map { layout(it.artist, bodyP, 936, maxLines = 1) }
    private val quoteP = serifI(64f, INK)
    private val quotes = songs.mapIndexed { k, song -> LyricStack(song.lines, quoteP, 620, k, spacing = 1.08f) }
    private val noLyrics = songs.map { layout(s.noLyrics(it.plays).uppercase(), paint(f.mono, 26f, INK2, 400, .06f), 560) }
    private val quoteMark = paint(f.serif, 64f, ACC)
    private val marker = withAlpha(ACC, .24f)

    // spread 7
    private val inThisIssue = layout(s.inThisIssue, serif(130f, INK), 936, maxLines = 1)
    private val rowCovers = (4 downTo 0).map { printed(songs[it].cover.scaledCrop(130, 130)) }
    private val rowNum = paint(f.serif, 120f, INK, tracking = -.04f)
    private val rowTitle = paint(f.serif, 56f, INK)
    private val rowArtist = paint(f.dmSans, 26f, INK2, 500)
    private val aoyName = d.topArtist?.let { layout(it, serifI(84f, INK), 936, maxLines = 1) }
    private val recapL = layout(s.recap, bodyP, 936)

    // the numeral
    private val numP = paint(f.serif, 600f, INK, tracking = -.04f)
    private val numCells = listOf("") + songs.map { it.rank }

    private val bg = Paint().apply { color = PAPER }

    override fun draw(
        c: Canvas,
        t: Float,
    ) {
        c.drawRect(0f, 0f, W, Timeline.H, bg)
        val camT = cam(t)
        val camI = cam(t - .06f) // the picture layer peels 60 ms behind the words

        // The giant numeral sits under the pictures.
        val fl = an(t, COLLECT + .1f, .55f, Ease.expo)
        c.withSave {
            translate(lerp(58f, 72f, fl), lerp(300f, ROW0 + 23f, fl))
            scale(lerp(1f, .2f, fl), lerp(1f, .2f, fl))
            odometer(numCells, rankIndex(t), 0f, 0f, 520f, numP, 760f, colorOf = { if (it == 5) ACC else INK }, baseline = 468f)
        }

        // Pictures.
        for (i in 2..7) {
            val x = (i - camI) * W
            if (x <= -W || x >= W) continue
            c.withTranslation(x, 0f) { if (i == 7) drawContentsPictures(this) else drawPictures(this, t, i - 2) }
        }
        // Words.
        for (i in 0..7) {
            val x = (i - camT) * W
            if (x <= -W || x >= W) continue
            c.withTranslation(x, 0f) {
                when (i) {
                    0 -> drawIntro(this, t)
                    1 -> drawStats(this, t)
                    7 -> drawContents(this, t)
                    else -> drawSongWords(this, t, i - 2)
                }
            }
        }
        grain.draw(c, t, .035f)
        wordmark.draw(c, t)
    }

    private fun cam(t: Float): Float {
        val moves = buildList {
            add(Move(STATS, 1f, .65f, Ease.sine))
            songs.indices.forEach { k -> add(Move(moveStart(k), k + 2f, moveDur(k), Ease.sine)) }
            add(Move(COLLECT, 7f, .65f, Ease.sine))
        }
        return keyed(t, 0f, *moves.toTypedArray())
    }

    private fun folio(
        c: Canvas,
        left: String,
        right: String,
        ruleP: Float = 1f,
    ) {
        c.drawText(left, 72f, 252f, folioP)
        c.drawText(right, 1008f - folioP.measureText(right), 252f, folioP)
        c.drawRect(72f, 276f, 72f + 936f * ruleP, 278f, rule)
    }

    private fun drawIntro(
        c: Canvas,
        t: Float,
    ) {
        folio(c, s.folio, "VOL. ${d.year}", an(t, 0f, .5f, Ease.expo))
        land(ld, t, .4f, null)
        c.drawLayout(h1, 72f, 560f + ld.dy, ld.alpha)
        land(ld, t, .47f, null)
        c.drawLayout(h2, 72f, 740f + ld.dy, ld.alpha)
        land(ld, t, .6f, null, 20f)
        c.drawLayout(h3, 72f, 1000f + ld.dy, ld.alpha)
    }

    private fun drawStats(
        c: Canvas,
        t: Float,
    ) {
        folio(c, "${s.folio} ${d.year}", s.numbers)
        c.drawText(fmt((d.minutes * an(t, STATS + .35f, .9f, Ease.expo)).toLong()), 64f, 400f + 250f, bigNum)
        land(ld, t, STATS + 1f, null, 20f)
        c.drawLayout(statSub, 72f, 700f + ld.dy, ld.alpha)
        c.drawRect(72f, 940f, 1008f, 942f, rule)
        stat(c, t, STATS + 1.1f, s.songsPlayed, fmt(d.songsPlayed.toLong()), 72f)
        stat(c, t, STATS + 1.17f, s.artists, fmt(d.artistCount.toLong()), 560f)
    }

    private fun stat(
        c: Canvas,
        t: Float,
        at: Float,
        label: String,
        n: String,
        x: Float,
    ) {
        land(ld, t, at, null, 20f)
        capP.alpha = (ld.alpha * 255).toInt()
        c.drawText(label.uppercase(), x, 1004f + ld.dy, capP)
        capP.alpha = 255
        midNum.alpha = (ld.alpha * 255).toInt()
        c.drawText(n, x, 1130f + ld.dy, midNum)
    }

    private fun drawPictures(
        c: Canvas,
        t: Float,
        k: Int,
    ) {
        val even = k % 2 == 1
        // Hard print wipe, top to bottom, with a slow push-in inside it.
        val p = an(t, moveStart(k) + .15f, .5f, Ease.expo)
        if (p > 0f) {
            c.withSave {
                clipRect(392f, 380f, 1008f, 380f + 616f * p)
                val push = 1f + .04f * seg(t, SONG[k], songEnd(k))
                scale(push, push, 700f, 688f)
                drawBitmap(arts[k], 392f, 380f, bitmapPaint)
            }
        }
        photos[k]?.let { c.drawBitmap(it, if (even) 72f else 792f, 1252f, bitmapPaint) }
    }

    private fun drawSongWords(
        c: Canvas,
        t: Float,
        k: Int,
    ) {
        val song = songs[k]
        val even = k % 2 == 1
        folio(c, "${s.folio} ${d.year}", if (k == 4) s.topSong.uppercase() else s.number(song.rank))
        c.drawLayout(titles[k], 72f, 1034f)
        c.drawLayout(artistsL[k], 72f, 1140f)
        c.drawText(s.plays(song.plays).uppercase(), 72f, 1216f, capP)
        if (photos[k] != null) {
            capP.textSize = 18f
            c.drawText(song.artist.uppercase().take(22), if (even) 72f else 792f, 1556f, capP)
            capP.textSize = 22f
        }
        val qx = if (even) 380f else 72f
        if (quotes[k].isEmpty) {
            c.drawLayout(noLyrics[k], qx, 1250f)
        } else {
            val v = quotes[k].visibility(t)
            quoteMark.alpha = (v * 255).toInt()
            c.drawText("“", qx - 44f, 1236f + 52f, quoteMark)
            quotes[k].draw(c, qx, 1236f, t, LyricBlock.Mode.MARKER, marker)
        }
    }

    private fun drawContentsPictures(c: Canvas) {
        rowCovers.forEachIndexed { i, b -> c.drawBitmap(b, 242f, ROW0 + i * STEP + 10f, bitmapPaint) }
    }

    private fun drawContents(
        c: Canvas,
        t: Float,
    ) {
        folio(c, "${s.folio} ${d.year}", s.contents)
        c.drawLayout(inThisIssue, 72f, 300f)
        (0 until 5).forEach { i ->
            val k = 4 - i
            val song = songs[k]
            val y = ROW0 + i * STEP
            c.drawRect(72f, y, 1008f, y + 2f, rule)
            if (i > 0) c.drawText(song.rank, 72f, y + 23f + 94f, rowNum)
            var title = song.title
            while (rowTitle.measureText(title) > 470f && title.length > 4) title = title.dropLast(2).trimEnd() + "…"
            c.drawText(title, 400f, y + 70f, rowTitle)
            c.drawText(song.artist, 400f, y + 112f, rowArtist)
            val pl = s.playsShort(song.plays).uppercase()
            c.drawText(pl, 1008f - capP.measureText(pl), y + 84f, capP)
        }
        land(ld, t, COLLECT + .7f, null, 20f)
        if (aoyName != null) {
            capP.alpha = (ld.alpha * 255).toInt()
            c.drawText(s.artistOfYear.uppercase(), 72f, 1362f + ld.dy, capP)
            capP.alpha = 255
            land(ld, t, COLLECT + .75f, null, 20f)
            c.drawLayout(aoyName, 72f, 1372f + ld.dy, ld.alpha)
        }
        land(ld, t, COLLECT + .82f, null, 20f)
        c.drawLayout(recapL, 72f, 1478f + ld.dy, ld.alpha)
    }

    /** Pictures printed onto the paper: multiplied into its colour, so whites take the paper's tone. */
    private fun printed(src: Bitmap): Bitmap {
        val out = createBitmap(src.width, src.height)
        val c = Canvas(out)
        c.drawColor(PAPER)
        c.drawBitmap(src, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY) })
        return out
    }
}
