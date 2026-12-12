/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.whatsnew.demos

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import com.blazify.music.R
import com.blazify.music.ui.theme.BlazeGradientEnd
import com.blazify.music.ui.theme.BlazeThemeColor
import kotlin.math.PI
import kotlin.math.sin

/** The link that gets pasted: a made-up Spotify playlist. */
private const val LINK = "open.spotify.com/playlist/37i9dQ…"

/**
 * Import playlist as it is: the six apps' marks above one link field; a Spotify link goes in,
 * its mark pops into the field and lifts out of the row, the finger taps Import. Then Blazify's
 * flame fills with the amber wave while the songs come in beside it, each with its tick (one
 * with a cross, as in a real import), and the tick lands on the flame at the end.
 */
@Composable
internal fun ImportDemo(
    playing: Boolean,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val logos =
        listOf(
            painterResource(R.drawable.import_logo_spotify),
            painterResource(R.drawable.import_logo_applemusic),
            painterResource(R.drawable.import_logo_ytmusic),
            painterResource(R.drawable.import_logo_jiosaavn),
            painterResource(R.drawable.import_logo_deezer),
            painterResource(R.drawable.import_logo_gaana),
        )
    val linkIcon = painterResource(R.drawable.link)
    val note = painterResource(R.drawable.music_note)
    val check = painterResource(R.drawable.check)
    val cross = painterResource(R.drawable.close)
    val flame = painterResource(R.drawable.blaze_logo)
    val flameWhite = painterResource(R.drawable.blaze_logo_white)
    val title = stringResource(R.string.import_playlist)
    val paste = stringResource(R.string.import_playlist_paste)
    val action = stringResource(R.string.import_action)
    val spotify = Color(0xFF1ED760)

    DemoCanvas(loopMs = 7500, stillAt = 0.80f, playing = playing, modifier = modifier) { t, c ->
        inDesignBox { u ->
            val reset = 1f - seg(t, 0.95f, 0.99f)
            drawRoundRect(c.raised, Offset(0f, 0f), Size(DESIGN_W * u, DESIGN_H * u), CornerRadius(12f * u))

            // ---- First the dialog: the apps, the field, the link going in, Import.
            val first = 1f - seg(t, 0.40f, 0.46f)
            if (first > 0f) {
                val typed = ease(seg(t, 0.10f, 0.22f))
                val found = overshoot(seg(t, 0.22f, 0.30f))
                // The row of marks; Spotify's lifts and the rest fade back once the link is read.
                val size = 18f
                val step = size * 0.62f
                val rowX = DESIGN_W / 2f - (size + step * 5f) / 2f
                logos.forEachIndexed { i, logo ->
                    val picked = i == 0
                    val s = if (picked) 1f + 0.22f * found else 1f
                    val lift = if (picked) 3.5f * found else 0f
                    val a = (if (picked) 1f else 1f - 0.65f * seg(t, 0.22f, 0.28f)) * first
                    roundMark(logo, rowX + step * i + size / 2f, 16f - lift, size / 2f * s, c.raised, u, a)
                }
                centredText(measurer, title, DESIGN_W / 2f, 38f, 11f, c.ink.fade(first), u)

                // The field and its Import button, joined with nearly square inner edges.
                val fy = 54f
                val fh = 22f
                val bw = 50f
                val fw = DESIGN_W - 32f - bw - 3f
                halfPill(c.panel.fade(first), 16f, fy, fw, fh, roundLeft = true, u = u)
                if (found > 0f) {
                    roundMark(logos[0], 28f, fy + fh / 2f, 6.5f * found.coerceAtMost(1.15f), c.panel, u, first)
                } else {
                    icon(linkIcon, 28f, fy + fh / 2f, 10f, c.inkSoft.fade(first), u)
                }
                if (typed <= 0f) {
                    text(measurer, paste, 38f, fy + 6.5f, 7.5f, c.inkSoft.fade(first), u, maxWidth = fw - 30f)
                } else {
                    val shown = LINK.take((LINK.length * typed).toInt().coerceAtLeast(1))
                    text(measurer, shown, 38f, fy + 6.5f, 7.5f, c.ink.fade(first), u, maxWidth = fw - 30f)
                }
                val bx = 16f + fw + 3f
                val ready = seg(t, 0.24f, 0.28f)
                val tap = press(seg(t, 0.32f, 0.38f))
                halfPill((if (ready > 0.5f) c.accent else c.line).fade(first * (1f - 0.15f * tap)), bx, fy, bw, fh, roundLeft = false, u = u)
                centredText(measurer, action, bx + bw / 2f, fy + fh / 2f, 7.5f, (if (ready > 0.5f) c.onAccent else c.inkSoft).fade(first), u)

                finger(
                    c,
                    cx = mix(250f, bx + bw / 2f, ease(seg(t, 0.26f, 0.32f))),
                    cy = mix(118f, fy + fh / 2f, ease(seg(t, 0.26f, 0.32f))),
                    visible = seg(t, 0.25f, 0.28f) * (1f - seg(t, 0.38f, 0.42f)),
                    tap = seg(t, 0.32f, 0.38f),
                    u = u,
                )
            }

            // ---- Then the import: the filling flame on the left, the songs on the right.
            val second = seg(t, 0.42f, 0.48f) * reset
            if (second > 0f) {
                val fill = ease(seg(t, 0.46f, 0.86f))
                val done = seg(t, 0.86f, 0.90f)
                val cx = 60f
                val cy = 68f
                val r = 36f
                fillingFlame(c, flame, flameWhite, note, logos[0], spotify, cx, cy, r, fill, done, t, u, second)
                // The tick landing on the window's edge.
                val pop = overshoot(seg(t, 0.86f, 0.92f))
                if (pop > 0f) {
                    drawCircle(c.raised.fade(second), (8.5f * pop) * u, Offset((cx + r * 0.72f) * u, (cy + r * 0.72f) * u))
                    drawCircle(BlazeThemeColor.fade(second), (7f * pop) * u, Offset((cx + r * 0.72f) * u, (cy + r * 0.72f) * u))
                    icon(check, cx + r * 0.72f, cy + r * 0.72f, 10f * pop, Color(0xFF2A1700).fade(second), u)
                }

                // Songs arriving one after another, each with its cover and a tick or a cross.
                val listX = 116f
                val rowH = 30f
                val count = 4
                SAMPLE_SONGS.take(count).forEachIndexed { i, song ->
                    val arrive = ease(seg(t, 0.50f + i * 0.08f, 0.56f + i * 0.08f))
                    if (arrive <= 0f) return@forEachIndexed
                    // Older rows slide up as new ones come in, so three stay in view.
                    val shift = (ease(seg(t, 0.74f, 0.80f))) * rowH
                    val y = 20f + i * rowH - shift + (1f - arrive) * 8f
                    val a = arrive * second * (if (y < 14f) ((y - 4f) / 10f).coerceIn(0f, 1f) else 1f)
                    if (a <= 0f) return@forEachIndexed
                    cover(c, i, note, listX, y, 22f, 5f, u, alpha = a)
                    songLines(measurer, c, song, listX + 28f, y + 2f, u, titleSize = 8f, maxWidth = 100f, alpha = a)
                    val settled = seg(t, 0.54f + i * 0.08f, 0.58f + i * 0.08f)
                    val markX = DESIGN_W - 20f
                    val markY = y + 11f
                    if (settled <= 0f) {
                        // Still being looked for.
                        drawArc(
                            BlazeThemeColor.fade(a),
                            startAngle = t * 2400f,
                            sweepAngle = 260f,
                            useCenter = false,
                            topLeft = Offset((markX - 6f) * u, (markY - 6f) * u),
                            size = Size(12f * u, 12f * u),
                            style = Stroke(1.6f * u),
                        )
                    } else {
                        val s = overshoot(settled)
                        val missing = i == 2
                        drawCircle(
                            (if (missing) c.line else BlazeThemeColor).fade(a),
                            6.5f * s * u,
                            Offset(markX * u, markY * u),
                        )
                        icon(
                            if (missing) cross else check,
                            markX,
                            markY,
                            9f * s,
                            (if (missing) c.inkSoft else Color(0xFF2A1700)).fade(a),
                            u,
                        )
                    }
                }
            }
        }
    }
}

/**
 * The field (round on the left) or the Import button (round on the right) in one shape, so a
 * see-through colour has no darker strip where two shapes would overlap. The inner edge keeps a
 * small corner, as in the dialog.
 */
private fun DrawScope.halfPill(
    color: Color,
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    roundLeft: Boolean,
    u: Float,
) {
    if (color.alpha <= 0f) return
    val round = CornerRadius(h / 2f * u)
    val inner = CornerRadius(h * 0.14f * u)
    val path =
        Path().apply {
            addRoundRect(
                RoundRect(
                    Rect(Offset(x * u, y * u), Size(w * u, h * u)),
                    topLeft = if (roundLeft) round else inner,
                    bottomLeft = if (roundLeft) round else inner,
                    topRight = if (roundLeft) inner else round,
                    bottomRight = if (roundLeft) inner else round,
                ),
            )
        }
    drawPath(path, color)
}

/** One app's mark as a round coin with a thin ring of [ring] around it. */
private fun DrawScope.roundMark(
    logo: Painter,
    cx: Float,
    cy: Float,
    radius: Float,
    ring: Color,
    u: Float,
    alpha: Float,
) {
    if (alpha <= 0f || radius <= 0f) return
    drawCircle(ring.fade(alpha), (radius + 1.2f) * u, Offset(cx * u, cy * u))
    val path = Path().apply { addOval(Rect(Offset(cx * u, cy * u), radius * u)) }
    clipPath(path) {
        translate((cx - radius) * u, (cy - radius) * u) {
            with(logo) { draw(Size(radius * 2f * u, radius * 2f * u), alpha = alpha) }
        }
    }
}

/** The import's round window: dark, filling with the amber wave, the flame white under it. */
private fun DrawScope.fillingFlame(
    c: DemoColors,
    flame: Painter,
    flameWhite: Painter,
    note: Painter,
    logo: Painter,
    brand: Color,
    cx: Float,
    cy: Float,
    r: Float,
    fill: Float,
    done: Float,
    t: Float,
    u: Float,
    alpha: Float,
) {
    val centre = Offset(cx * u, cy * u)
    val level = 0.06f + 0.94f * fill
    val surfaceY = (cy + r - level * 2f * r) * u
    val amp = r * 0.09f * (1f - 0.65f * done) * u
    val phase = t * 2f * PI.toFloat() * 6f
    fun wave(shift: Float): Path =
        Path().apply {
            moveTo((cx - r) * u, (cy + r) * u)
            var x = -r
            while (x <= r) {
                lineTo((cx + x) * u, surfaceY + sin(x / r * 3f + phase + shift) * amp)
                x += r / 20f
            }
            lineTo((cx + r) * u, (cy + r) * u)
            close()
        }
    val window = Path().apply { addOval(Rect(centre, r * u)) }
    val front = wave(0f)
    clipPath(window) {
        drawRect(c.panel.fade(alpha), Offset((cx - r) * u, (cy - r) * u), Size(2f * r * u, 2f * r * u))
        drawPath(wave(2f), Brush.verticalGradient(listOf(brand.fade(0.5f * alpha), brand.fade(0.3f * alpha)), startY = surfaceY, endY = (cy + r) * u))
        drawPath(front, Brush.verticalGradient(listOf(BlazeThemeColor.fade(0.92f * alpha), BlazeGradientEnd.fade(0.95f * alpha)), startY = surfaceY, endY = (cy + r) * u))
    }
    drawCircle(c.line.fade(alpha), r * u, centre, style = Stroke(1.2f * u))
    val z = r * 1.43f
    translate((cx - z / 2f) * u, (cy - z / 2f) * u) {
        with(flame) { draw(Size(z * u, z * u), alpha = alpha) }
    }
    clipPath(front) {
        translate((cx - z / 2f) * u, (cy - z / 2f) * u) {
            with(flameWhite) { draw(Size(z * u, z * u), alpha = alpha) }
        }
    }
    // Notes dripping in from the app's mark on the rim.
    val bx = cx - r * 0.74f
    val by = cy - r * 0.74f
    if (done < 1f) {
        repeat(3) { i ->
            val p = (t * 5f + i / 3f) % 1f
            val e = ease(p)
            val a = sin(PI.toFloat() * p) * (1f - done) * alpha
            icon(note, bx + (cx - bx) * e * 0.75f, by + (cy - by) * e * 0.9f, 8f, brand.fade(a), u)
        }
    }
    roundMark(logo, bx, by, 8f, c.raised, u, alpha)
}
