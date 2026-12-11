/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.whatsnew.demos

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import com.blazify.music.R

// Sample lyrics written for the demo, as in the lyrics demo.
private val LINES =
    listOf(
        "City lights are fading slow",
        "I can hear the river call",
        "Hold the moment, let it glow",
    )

/**
 * The lyrics screen: a finger taps Make video, the editor comes up with the video big on the left
 * and its words lighting up, the Looks row and the tool bar beside it; then Poster is picked and
 * the words take the Poster style.
 */
@Composable
internal fun LyricVideoDemo(
    playing: Boolean,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val sourcesIcon = painterResource(R.drawable.lyrics)
    val movie = painterResource(R.drawable.lyric_movie)
    val note = painterResource(R.drawable.music_note)
    val sources = stringResource(R.string.lyrics_sources)
    val make = stringResource(R.string.lyric_make_video)
    val looks =
        listOf(
            stringResource(R.string.lyric_video_look_cover),
            stringResource(R.string.lyric_video_look_photos),
            stringResource(R.string.lyric_video_look_poster),
            stringResource(R.string.year_video_theme_paper),
        )
    val tools =
        listOf(
            painterResource(R.drawable.grid_view) to stringResource(R.string.lyric_tool_look),
            painterResource(R.drawable.timer) to stringResource(R.string.lyric_tool_length),
            painterResource(R.drawable.edit) to stringResource(R.string.lyric_tool_fix),
            painterResource(R.drawable.volume_up) to stringResource(R.string.lyric_tool_sound),
        )
    DemoCanvas(loopMs = 6400, stillAt = 0.80f, playing = playing, modifier = modifier) { t, c ->
        inDesignBox { u ->
            // At the end the editor goes first, then the lyrics come back.
            val reset = 1f - ease(seg(t, 0.93f, 0.96f))
            // How far the editor has come up over the lyrics.
            val editor = ease(seg(t, 0.30f, 0.38f)) * reset
            // The lyrics go first, so the two screens never show at once.
            val lyricsAlpha = ((1f - ease(seg(t, 0.25f, 0.30f))) + ease(seg(t, 0.96f, 0.99f))).coerceAtMost(1f)
            val sw = textWidth(measurer, sources, 8f, u, bold = true) + 26f
            val mw0 = textWidth(measurer, make, 8f, u, bold = true) + 26f
            val capsLeft = (DESIGN_W - sw - mw0 - 6f) / 2f
            val makeX = capsLeft + sw + 6f + mw0 / 2f

            // The lyrics screen, with the Sources and Make video capsules at the top.
            if (lyricsAlpha > 0f) {
                val capsule = c.control.fade(lyricsAlpha)
                val mw = mw0
                val left = capsLeft
                pill(capsule, left, 6f, sw, 18f, u)
                icon(sourcesIcon, left + 10f, 15f, 10f, c.onControl.fade(lyricsAlpha), u)
                text(measurer, sources, left + 18f, 9.5f, 8f, c.onControl.fade(lyricsAlpha), u, bold = true)
                val mx = left + sw + 6f
                val pressMake = press(seg(t, 0.17f, 0.24f))
                pill(capsule, mx - pressMake, 6f - pressMake * 0.5f, mw + pressMake * 2f, 18f + pressMake, u)
                icon(movie, mx + 10f, 15f, 10f, c.onControl.fade(lyricsAlpha), u)
                text(measurer, make, mx + 18f, 9.5f, 8f, c.onControl.fade(lyricsAlpha), u, bold = true)
                LINES.forEachIndexed { i, line ->
                    val active = i == 1
                    centredText(
                        measurer,
                        line,
                        DESIGN_W / 2f,
                        48f + i * 28f,
                        if (active) 14f else 11f,
                        (if (active) c.ink else c.inkSoft.fade(0.45f)).fade(lyricsAlpha),
                        u,
                    )
                }
            }

            if (editor > 0f) {
                val lift = (1f - editor) * 40f
                val chosen = if (t > 0.60f && t < 0.97f) 2 else 0
                val k = ease(seg(t, 0.60f, 0.66f))
                val sung = seg(t, 0.40f, 0.94f)

                // The video, big, with its words.
                preview(measurer, c, note, chosen, k, sung, 20f, 4f + lift, 68f, 122f, u, editor)

                // Make video, top right.
                val mw = textWidth(measurer, make, 8f, u, bold = true) + 20f
                pill(c.accent.fade(editor), DESIGN_W - 12f - mw, 4f + lift, mw, 18f, u)
                centredText(measurer, make, DESIGN_W - 12f - mw / 2f, 13f + lift, 8f, c.onAccent.fade(editor), u)

                // The Looks row.
                val tx = 100f
                looks.forEachIndexed { i, name ->
                    val x = tx + i * 42f
                    val y = 28f + lift
                    thumb(c, i, x, y, 36f, 54f, u, editor)
                    val ring = if (i == chosen) 1f else 0f
                    val ringAlpha = if (i == 2) k else if (i == 0) 1f - k else ring
                    if (ringAlpha > 0f) {
                        drawRoundRect(
                            c.accent.fade(editor * ringAlpha),
                            Offset((x - 2f) * u, (y - 2f) * u),
                            Size(40f * u, 58f * u),
                            CornerRadius(7f * u),
                            style = Stroke(1.6f * u),
                        )
                    }
                    centredText(
                        measurer,
                        name,
                        x + 18f,
                        y + 63f,
                        7f,
                        (if (ringAlpha > 0.5f) c.accent else c.inkSoft).fade(editor),
                        u,
                        bold = ringAlpha > 0.5f,
                    )
                }

                // The tool bar at the foot, Looks chosen.
                tools.forEachIndexed { i, (painter, label) ->
                    val cx = tx + 18f + i * 42f
                    val y = 104f + lift
                    if (i == 0) pill(c.control.fade(editor), cx - 13f, y - 6f, 26f, 13f, u)
                    icon(painter, cx, y + 0.5f, 9f, (if (i == 0) c.onControl else c.inkSoft).fade(editor), u)
                    centredText(measurer, label, cx, y + 14f, 6.5f, (if (i == 0) c.ink else c.inkSoft).fade(editor), u, bold = i == 0)
                }
            }

            // The finger: Make video, then Poster.
            val toMake = ease(seg(t, 0.05f, 0.15f))
            val toPoster = ease(seg(t, 0.46f, 0.56f))
            finger(
                c,
                cx = mix(mix(220f, makeX, toMake), 100f + 2 * 42f + 18f, toPoster),
                cy = mix(mix(110f, 15f, toMake), 55f, toPoster),
                visible = (seg(t, 0.03f, 0.07f) * (1f - seg(t, 0.25f, 0.30f))) + (seg(t, 0.44f, 0.48f) * (1f - seg(t, 0.70f, 0.76f))),
                tap = if (t < 0.4f) seg(t, 0.17f, 0.24f) else seg(t, 0.58f, 0.65f),
                u = u,
            )
        }
    }
}

/** The video as the editor shows it: Cover (the song's cover, blurred, behind) or Poster. */
private fun DrawScope.preview(
    measurer: TextMeasurer,
    c: DemoColors,
    note: androidx.compose.ui.graphics.painter.Painter,
    chosen: Int,
    k: Float,
    sung: Float,
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    u: Float,
    alpha: Float,
) {
    val (from, to) = c.covers[0]
    // Cover look underneath, Poster fading in over it.
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(from.fade(0.75f), Color.Black.fade(0.9f)), startY = y * u, endY = (y + h) * u),
        topLeft = Offset(x * u, y * u),
        size = Size(w * u, h * u),
        cornerRadius = CornerRadius(8f * u),
        alpha = alpha,
    )
    cover(c, 0, note, x + 6f, y + 7f, 18f, 3f, u, alpha * (1f - k))
    text(measurer, SAMPLE_SONGS[0].title, x + 27f, y + 9f, 6f, Color.White.fade(alpha * (1f - k)), u, bold = true, maxWidth = w - 30f)
    text(measurer, SAMPLE_SONGS[0].artist, x + 27f, y + 17f, 5f, Color.White.fade(0.7f * alpha * (1f - k)), u, maxWidth = w - 30f)
    pill(Color.White.fade(0.25f * alpha * (1f - k)), x + 6f, y + 30f, w - 12f, 1.6f, u)
    pill(Color.White.fade(0.8f * alpha * (1f - k)), x + 6f, y + 30f, (w - 12f) * (0.3f + 0.4f * sung), 1.6f, u)
    if (k > 0f) {
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(c.accent, to), startY = y * u, endY = (y + h) * u),
            topLeft = Offset(x * u, y * u),
            size = Size(w * u, h * u),
            cornerRadius = CornerRadius(8f * u),
            alpha = alpha * k,
        )
        cover(c, 0, note, x + 6f, y + h - 24f, 14f, 2f, u, alpha * k)
        text(measurer, SAMPLE_SONGS[0].title, x + 23f, y + h - 22f, 5f, c.onAccent.fade(alpha * k), u, bold = true, maxWidth = w - 26f)
    }

    // The line being sung lights up word by word; Poster sets it in big capitals.
    val line = LINES[1]
    val poster = k > 0.5f
    val words = if (poster) line.uppercase() else line
    val style =
        TextStyle(
            fontSize = ((if (poster) 10f else 8.5f) * u).toSp(),
            fontWeight = if (poster) FontWeight.Black else FontWeight.Bold,
            textAlign = TextAlign.Start,
            lineHeight = ((if (poster) 11f else 10.5f) * u).toSp(),
        )
    val layout = measurer.measure(words, style, constraints = Constraints(maxWidth = ((w - 12f) * u).toInt().coerceAtLeast(1)))
    val left = (x + 6f) * u
    val top = (y + if (poster) 26f else 46f) * u
    val ink = if (poster) c.onAccent else Color.White
    drawText(layout, color = ink.fade(0.35f * alpha), topLeft = Offset(left, top))
    // Fill each text line in turn, the way the karaoke words light up.
    val lines = layout.lineCount
    val per = 1f / lines
    for (i in 0 until lines) {
        val fill = seg(sung, i * per, (i + 1) * per)
        if (fill <= 0f) continue
        val l = layout.getLineLeft(i)
        val r = layout.getLineRight(i)
        clipRect(
            left = left + l,
            top = top + layout.getLineTop(i),
            right = left + l + (r - l) * fill,
            bottom = top + layout.getLineBottom(i),
        ) { drawText(layout, color = ink.fade(alpha), topLeft = Offset(left, top)) }
    }
    if (!poster) {
        // The next line only where it fits above the mark.
        val nextTop = top + layout.size.height + 4f * u
        val room = (y + h - 16f) * u - nextTop
        val next = measurer.measure(LINES[2], style.copy(fontSize = (8.5f * u).toSp()), constraints = Constraints(maxWidth = ((w - 12f) * u).toInt().coerceAtLeast(1)))
        val fit = (0 until next.lineCount).lastOrNull { next.getLineBottom(it) <= room }
        if (fit != null) {
            clipRect(left = left, top = nextTop, right = left + next.size.width, bottom = nextTop + next.getLineBottom(fit)) {
                drawText(next, color = Color.White.fade(0.3f * alpha), topLeft = Offset(left, nextTop))
            }
        }
    }
    // Blazify's mark in the corner, as on every video.
    centredText(measurer, "Blazify", x + 18f, y + h - 8f, 5f, (if (poster) c.onAccent else Color.White).fade(0.85f * alpha), u)
}

/** A look's thumbnail in the Looks row. */
private fun DrawScope.thumb(
    c: DemoColors,
    look: Int,
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    u: Float,
    alpha: Float,
) {
    val (from, to) = c.covers[0]
    val brush =
        when (look) {
            0 -> Brush.verticalGradient(listOf(from.fade(0.7f), Color.Black), startY = y * u, endY = (y + h) * u)
            1 -> Brush.linearGradient(listOf(c.covers[2].first, c.covers[3].second), Offset(x * u, y * u), Offset((x + w) * u, (y + h) * u))
            2 -> Brush.verticalGradient(listOf(c.accent, to), startY = y * u, endY = (y + h) * u)
            else -> Brush.verticalGradient(listOf(Color(0xFFF3EDE2), Color(0xFFE9E1D3)), startY = y * u, endY = (y + h) * u)
        }
    drawRoundRect(brush, Offset(x * u, y * u), Size(w * u, h * u), CornerRadius(5f * u), alpha = alpha)
    val ink = if (look == 3) Color(0xFF3A3328) else if (look == 2) c.onAccent else Color.White
    when (look) {
        0 -> {
            pill(from.fade(alpha), x + 4f, y + 4f, 9f, 9f, u, radius = 1.5f)
            pill(ink.fade(0.8f * alpha), x + 4f, y + 26f, w - 10f, 3f, u)
            pill(ink.fade(0.4f * alpha), x + 4f, y + 32f, w - 16f, 3f, u)
        }
        1 -> {
            pill(ink.fade(0.85f * alpha), x + 6f, y + 26f, w - 12f, 3f, u)
            pill(ink.fade(0.5f * alpha), x + 9f, y + 32f, w - 18f, 3f, u)
        }
        2 -> {
            pill(ink.fade(0.9f * alpha), x + 4f, y + 10f, w - 8f, 4.5f, u, radius = 1f)
            pill(ink.fade(0.9f * alpha), x + 4f, y + 16f, w - 14f, 4.5f, u, radius = 1f)
            pill(from.fade(alpha), x + 4f, y + h - 11f, 7f, 7f, u, radius = 1.5f)
        }
        else -> {
            pill(Color.White.fade(alpha), x + 9f, y + 5f, w - 18f, 16f, u, radius = 1f)
            pill(from.fade(alpha), x + 11f, y + 7f, w - 22f, 12f, u, radius = 1f)
            pill(ink.fade(0.7f * alpha), x + 6f, y + 30f, w - 12f, 2.5f, u)
            pill(ink.fade(0.5f * alpha), x + 9f, y + 35f, w - 18f, 2.5f, u)
        }
    }
}
