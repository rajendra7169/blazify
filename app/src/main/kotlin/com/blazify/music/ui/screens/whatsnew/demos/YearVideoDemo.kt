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
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import com.blazify.music.R
import com.blazify.music.ui.screens.wrapped.WrappedConstants
import com.blazify.music.ui.screens.wrapped.share.Amber
import com.blazify.music.ui.screens.wrapped.share.Ink
import com.blazify.music.ui.screens.wrapped.share.Soft

private val NEON_TOP = Color(0xFF1B1030)
private val NEON_BOTTOM = Color(0xFF0C0716)
private val NEON_GOLD = Color(0xFFFFD27A)
private val VINYL_TOP = Color(0xFF1B2A44)
private val PAPER = Color(0xFFF2ECE1)
private val PAPER_RED = Color(0xFFE5541E)

/**
 * The year video picker as it is: Vinyl, Neon and Paper side by side, a finger picks Neon and taps
 * Make video, the wait screen counts up with its step, then the finished video with Share. Always
 * in the picker's own dark amber colours, as the real screen is.
 */
@Composable
internal fun YearVideoDemo(
    playing: Boolean,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val note = painterResource(R.drawable.music_note)
    val share = painterResource(R.drawable.share)
    val year = WrappedConstants.year()
    val eyebrow = "BLAZIFY · " + stringResource(R.string.wrapped_group_title).uppercase() + " $year"
    val title = stringResource(R.string.year_video_title)
    val themes =
        listOf(
            stringResource(R.string.year_video_theme_vinyl),
            stringResource(R.string.year_video_theme_neon),
            stringResource(R.string.year_video_theme_paper),
        )
    val make = stringResource(R.string.year_video_create)
    val verb = stringArrayResource(R.array.year_video_verbs).getOrElse(1) { "" } + "…"
    val step = stringResource(R.string.year_video_step_five)
    val done = stringResource(R.string.year_video_done)
    val shareLabel = stringResource(R.string.year_video_share)
    val ready = stringResource(R.string.year_video_ready)
    val resources = LocalContext.current.resources
    DemoCanvas(loopMs = 7000, stillAt = 0.88f, playing = playing, modifier = modifier) { t, c ->
        inDesignBox { u ->
            // At the end the result goes first, then the picker comes back.
            val reset = 1f - ease(seg(t, 0.93f, 0.96f))
            drawRoundRect(Ink, Offset(0f, 0f), Size(DESIGN_W * u, DESIGN_H * u), CornerRadius(12f * u))
            // One screen at a time: the picker goes, then the wait screen comes, then the result.
            val waiting = ease(seg(t, 0.40f, 0.45f)) * (1f - ease(seg(t, 0.72f, 0.75f)))
            val finished = ease(seg(t, 0.75f, 0.79f)) * reset
            val picker = (1f - ease(seg(t, 0.35f, 0.39f))) + ease(seg(t, 0.96f, 0.99f))
            val chosen = if (t > 0.16f && t < 0.97f) 1 else 0

            if (picker > 0f) {
                val a = picker.coerceIn(0f, 1f)
                text(measurer, eyebrow, 14f, 10f, 6f, Amber.fade(a), u, bold = true, maxWidth = 110f)
                text(measurer, title, 14f, 22f, 14f, Color.White.fade(a), u, bold = true, maxWidth = 104f, lines = 3)
                val mp = press(seg(t, 0.29f, 0.35f))
                pill(Amber.fade(a), 14f - mp, 100f - mp * 0.5f, 98f + mp * 2f, 20f + mp, u)
                centredText(measurer, make, 63f, 110f, 8.5f, Color(0xFF1A0E00).fade(a), u)
                themes.forEachIndexed { i, name ->
                    val x = 124f + i * 50f
                    themeStill(measurer, note, c, i, x, 12f, 44f, 76f, u, a)
                    if (i == chosen) {
                        drawRoundRect(
                            Amber.fade(a),
                            Offset((x - 2f) * u, 10f * u),
                            Size(48f * u, 80f * u),
                            CornerRadius(7f * u),
                            style = Stroke(1.8f * u),
                        )
                    }
                    centredText(measurer, name, x + 22f, 100f, 8f, (if (i == chosen) Amber else Color.White).fade(a), u)
                }
            }

            if (waiting > 0f) {
                val p = seg(t, 0.44f, 0.72f)
                themeStill(measurer, note, c, 1, 119f, 4f, 42f, 72f, u, waiting)
                val percent = (p * 100).toInt()
                val vw = textWidth(measurer, verb, 9f, u, bold = true)
                val pw = textWidth(measurer, "$percent%", 8f, u, bold = true)
                val left = DESIGN_W / 2f - (vw + pw + 16f) / 2f
                centredText(measurer, "✳", left + 4f, 90f, 9f, Amber.fade(waiting), u)
                text(measurer, verb, left + 12f, 84f, 9f, Color.White.fade(waiting), u, bold = true)
                text(measurer, "$percent%", left + 16f + vw, 85f, 8f, Amber.fade(waiting), u, bold = true)
                centredText(measurer, step, DESIGN_W / 2f, 101f, 7f, Soft.fade(waiting), u, bold = false)
                pill(Color.White.fade(0.15f * waiting), 80f, 110f, 120f, 3f, u)
                pill(Amber.fade(waiting), 80f, 110f, 120f * p, 3f, u)
                val left2 = ((1f - p) * 9f).toInt().coerceAtLeast(1)
                centredText(measurer, resources.getString(R.string.year_video_left, left2), DESIGN_W / 2f, 120f, 6.5f, Soft.fade(waiting), u, bold = false)
            }

            if (finished > 0f) {
                themeStill(measurer, note, c, 1, 40f, 8f, 66f, 116f, u, finished)
                pill(Amber.fade(finished), 82f, 12f, 22f, 10f, u)
                centredText(measurer, ready, 93f, 17f, 5f, Color(0xFF1A0E00).fade(finished), u)
                text(measurer, done, 126f, 36f, 13f, Color.White.fade(finished), u, bold = true, maxWidth = 140f, lines = 2)
                val sp = press(seg(t, 0.84f, 0.90f))
                val sw = textWidth(measurer, shareLabel, 9f, u, bold = true) + 34f
                pill(Amber.fade(finished), 126f - sp, 82f - sp * 0.5f, sw + sp * 2f, 22f + sp, u)
                icon(share, 140f, 93f, 11f, Color(0xFF1A0E00).fade(finished), u)
                text(measurer, shareLabel, 150f, 87.5f, 9f, Color(0xFF1A0E00).fade(finished), u, bold = true)
            }

            // The finger: Neon, Make video, then Share.
            val toNeon = ease(seg(t, 0.04f, 0.12f))
            val toMake = ease(seg(t, 0.20f, 0.27f))
            val toShare = ease(seg(t, 0.78f, 0.83f))
            val fx = if (t < 0.5f) mix(mix(250f, 196f, toNeon), 63f, toMake) else mix(200f, 150f, toShare)
            val fy = if (t < 0.5f) mix(mix(120f, 50f, toNeon), 110f, toMake) else mix(120f, 93f, toShare)
            finger(
                c,
                cx = fx,
                cy = fy,
                visible = seg(t, 0.02f, 0.05f) * (1f - seg(t, 0.36f, 0.40f)) + seg(t, 0.77f, 0.80f) * (1f - seg(t, 0.93f, 0.96f)),
                tap = if (t < 0.2f) seg(t, 0.13f, 0.19f) else if (t < 0.5f) seg(t, 0.29f, 0.35f) else seg(t, 0.84f, 0.90f),
                u = u,
            )
        }
    }
}

/** A still of one look, as on its card: Vinyl, Neon or Paper. */
private fun DrawScope.themeStill(
    measurer: androidx.compose.ui.text.TextMeasurer,
    note: Painter,
    c: DemoColors,
    theme: Int,
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    u: Float,
    alpha: Float,
) {
    val s = w / 44f
    when (theme) {
        0 -> {
            drawRoundRect(
                Brush.verticalGradient(listOf(VINYL_TOP, Color(0xFF101318)), startY = y * u, endY = (y + h) * u),
                Offset(x * u, y * u),
                Size(w * u, h * u),
                CornerRadius(6f * u),
                alpha = alpha,
            )
            drawCircle(Color(0xFF0B0B0D).fade(alpha), 17f * s * u, Offset((x + 16f * s) * u, (y + 34f * s) * u))
            drawCircle(Color(0xFF2A2A2E).fade(alpha), 13f * s * u, Offset((x + 16f * s) * u, (y + 34f * s) * u), style = Stroke(0.6f * u))
            cover(c, 0, null, x + 10f * s, y + 28f * s, 12f * s, 6f * s, u, alpha)
            cover(c, 1, null, x + 28f * s, y + 40f * s, 12f * s, 1f, u, alpha)
            italic(measurer, "01", x + 28f * s, y + 6f * s, 10f * s, Amber, u, alpha)
            pill(Color.White.fade(0.8f * alpha), x + 4f * s, y + 58f * s, 22f * s, 2.5f * s, u)
            pill(Color.White.fade(0.4f * alpha), x + 4f * s, y + 63f * s, 30f * s, 2f * s, u)
        }
        1 -> {
            drawRoundRect(
                Brush.verticalGradient(listOf(NEON_TOP, NEON_BOTTOM), startY = y * u, endY = (y + h) * u),
                Offset(x * u, y * u),
                Size(w * u, h * u),
                CornerRadius(6f * u),
                alpha = alpha,
            )
            text(measurer, "#01", x + 3f * s, y + 3f * s, 5f * s, NEON_GOLD.fade(alpha), u, bold = true)
            drawRoundRect(NEON_GOLD.fade(0.8f * alpha), Offset((x + 5f * s) * u, (y + 13f * s) * u), Size(34f * s * u, 32f * s * u), CornerRadius(1.5f * u), style = Stroke(0.8f * u))
            cover(c, 0, note, x + 6f * s, y + 14f * s, 32f * s, 1f, u, alpha)
            pill(NEON_GOLD.fade(alpha), x + 9f * s, y + 50f * s, 26f * s, 3.5f * s, u, radius = 0.6f)
            pill(Color.White.fade(0.6f * alpha), x + 15f * s, y + 56f * s, 14f * s, 1.6f * s, u)
            pill(Color.White.fade(0.85f * alpha), x + 6f * s, y + 61f * s, 32f * s, 2f * s, u)
        }
        else -> {
            drawRoundRect(PAPER.fade(alpha), Offset(x * u, y * u), Size(w * u, h * u), CornerRadius(6f * u))
            text(measurer, "01", x + 2f * s, y + 6f * s, 18f * s, PAPER_RED.fade(alpha), u)
            cover(c, 0, null, x + 18f * s, y + 9f * s, 22f * s, 0.5f, u, alpha)
            pill(Color(0xFF3A3328).fade(0.8f * alpha), x + 4f * s, y + 40f * s, 24f * s, 2.5f * s, u)
            pill(Color(0xFF3A3328).fade(0.5f * alpha), x + 4f * s, y + 46f * s, 18f * s, 2f * s, u)
            cover(c, 1, null, x + 28f * s, y + 50f * s, 11f * s, 0.5f, u, alpha)
        }
    }
}

private fun DrawScope.italic(
    measurer: androidx.compose.ui.text.TextMeasurer,
    text: String,
    x: Float,
    y: Float,
    size: Float,
    color: Color,
    u: Float,
    alpha: Float,
) {
    val layout = measurer.measure(text, TextStyle(fontSize = (size * u).toSp(), fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic))
    drawText(layout, color = color.fade(alpha), topLeft = Offset(x * u, y * u))
}
