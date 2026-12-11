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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import com.blazify.music.R
import com.blazify.music.ui.screens.wrapped.WrappedConstants
import com.blazify.music.ui.screens.wrapped.components.LocalWrappedPalette
import com.blazify.music.ui.screens.wrapped.components.WrappedTheme
import com.blazify.music.ui.screens.wrapped.components.drawCompactDisc
import java.text.NumberFormat
import kotlin.math.PI
import kotlin.math.sin

/** The sample year's numbers: minutes listened and the minutes on the top song. */
private const val YEAR_MINUTES = 12480
private const val SONG_MINUTES = 342

/**
 * Wrapped as it is: the Home card (the year in amber over a tilted wall of covers, the minutes and
 * top artist, Open), a finger taps Open, and the most played song page comes up with the disc
 * sliding out from behind the cover and the minutes counting up, embers drifting. In Wrapped's own
 * colours, black or near-white with the theme.
 */
@Composable
internal fun WrappedDemo(
    playing: Boolean,
    modifier: Modifier = Modifier,
) {
    WrappedTheme {
        val p = LocalWrappedPalette.current
        val measurer = rememberTextMeasurer()
        val note = painterResource(R.drawable.music_note)
        val year = WrappedConstants.year()
        val eyebrow = "BLAZIFY · " + stringResource(R.string.wrapped_group_title).uppercase() + " $year"
        val number = NumberFormat.getIntegerInstance()
        val minutesLine =
            stringResource(R.string.wrapped_card_minutes, number.format(YEAR_MINUTES)) + " · " +
                stringResource(R.string.wrapped_card_top_artist, SAMPLE_SONGS[0].artist)
        val open = stringResource(R.string.open)
        val video = stringResource(R.string.wrapped_card_video)
        val topSong = stringResource(R.string.wrapped_top_song_title)
        val play = painterResource(R.drawable.play)
        val resources = LocalContext.current.resources
        DemoCanvas(loopMs = 6800, stillAt = 0.82f, playing = playing, modifier = modifier) { t, c ->
            inDesignBox { u ->
                // One screen at a time: the card goes, then the page comes; at the end the reverse.
                val reset = 1f - ease(seg(t, 0.93f, 0.965f))
                val page = ease(seg(t, 0.39f, 0.46f)) * reset
                val card = ((1f - ease(seg(t, 0.34f, 0.39f))) + ease(seg(t, 0.965f, 0.995f))).coerceAtMost(1f)

                // The Wrapped screen behind both: black, or near-white in a light theme.
                drawRoundRect(p.background, Offset(0f, 0f), Size(DESIGN_W * u, DESIGN_H * u), CornerRadius(12f * u))

                if (card > 0f) {
                    val x0 = 8f
                    val y0 = 8f
                    val w = DESIGN_W - 16f
                    val h = DESIGN_H - 16f
                    drawRoundRect(p.card.fade(card), Offset(x0 * u, y0 * u), Size(w * u, h * u), CornerRadius(10f * u))
                    // The wall of the year's covers, tilted, drifting up slowly.
                    clipRect(left = x0 * u, top = y0 * u, right = (x0 + w) * u, bottom = (y0 + h) * u) {
                        rotate(-14f, pivot = Offset(210f * u, 66f * u)) {
                            val drift = (t * 18f) % 40f
                            for (col in 0 until 4) {
                                for (row in -1 until 4) {
                                    val cx = 150f + col * 40f
                                    val cy = row * 40f - drift + (if (col % 2 == 0) 0f else 20f)
                                    cover(c, col * 3 + row + 6, note, cx, cy, 36f, 5f, u, 0.9f * card)
                                }
                            }
                        }
                        drawRect(
                            Brush.horizontalGradient(
                                0f to p.card,
                                0.48f to p.card,
                                0.62f to p.card.copy(alpha = 0.75f),
                                1f to p.card.copy(alpha = 0.1f),
                                startX = x0 * u,
                                endX = (x0 + w) * u,
                            ),
                            topLeft = Offset(x0 * u, y0 * u),
                            size = Size(w * u, h * u),
                            alpha = card,
                        )
                    }
                    text(measurer, eyebrow, 20f, 18f, 6.5f, p.soft.fade(card), u, bold = true, maxWidth = 140f)
                    val yearLayout =
                        measurer.measure(
                            "$year",
                            TextStyle(fontSize = (34f * u).toSp(), fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic),
                        )
                    drawText(yearLayout, color = p.accent.fade(card), topLeft = Offset(18f * u, 26f * u))
                    text(measurer, minutesLine, 20f, 72f, 7.5f, p.soft.fade(card), u, maxWidth = 150f)
                    val tap = press(seg(t, 0.22f, 0.30f))
                    pill(p.accent.fade(card), 20f - tap, 90f - tap * 0.5f, 52f + tap * 2f, 20f + tap, u)
                    centredText(measurer, open, 46f, 100f, 8.5f, p.onAccent.fade(card), u)
                    icon(play, 86f, 100f, 9f, p.text.fade(card), u)
                    text(measurer, video, 93f, 95.5f, 8.5f, p.text.fade(card), u, bold = true, maxWidth = 60f)
                }

                if (page > 0f) {
                    val rise = (1f - page) * 16f
                    // Embers: amber notes and sparks drifting up and fading.
                    for (i in 0 until 9) {
                        val seed = i * 37.3f
                        val ex = (seed * 7.1f) % DESIGN_W
                        val cycle = (t * 0.9f + i / 9f) % 1f
                        val ey = DESIGN_H - cycle * (DESIGN_H + 10f)
                        val glow = sin(cycle * PI.toFloat()) * page
                        if (i % 3 == 0) {
                            icon(note, ex, ey, 7f, p.accent.fade(0.45f * glow), u)
                        } else {
                            drawCircle(p.accent.fade(0.55f * glow), (1f + (i % 2)) * u, Offset(ex * u, ey * u))
                        }
                    }
                    centredText(measurer, topSong, DESIGN_W / 2f, 12f + rise, 10f, p.text.fade(page), u)

                    // The cover with the disc sliding out from behind it.
                    val side = 54f
                    val cx = DESIGN_W / 2f - 18f
                    val top = 24f + rise
                    val out = easeOut(seg(t, 0.50f, 0.64f)) * reset
                    val disc = side * 0.92f
                    val dx = cx - side / 2f + (side - disc) / 2f + side * 0.48f * out
                    val dy = top + (side - disc) / 2f
                    // The disc is drawn at full strength, so it fades with the page through a layer.
                    val layered = page < 1f
                    if (layered) drawIntoCanvas { it.saveLayer(Rect(Offset.Zero, size), Paint().apply { alpha = page }) }
                    inset(
                        left = dx * u,
                        top = dy * u,
                        right = size.width - (dx + disc) * u,
                        bottom = size.height - (dy + disc) * u,
                    ) {
                        rotate(180f + t * 360f * 2f) { drawCompactDisc(p) }
                    }
                    if (layered) drawIntoCanvas { it.restore() }
                    cover(c, 0, note, cx - side / 2f, top, side, side * 0.08f, u, page)
                    centredText(measurer, SAMPLE_SONGS[0].title, DESIGN_W / 2f, top + side + 9f, 10f, p.text.fade(page), u)
                    centredText(measurer, SAMPLE_SONGS[0].artist, DESIGN_W / 2f, top + side + 20f, 7.5f, p.soft.fade(page), u, bold = false)
                    val count = (SONG_MINUTES * easeOut(seg(t, 0.56f, 0.78f))).toInt()
                    val line = resources.getString(R.string.wrapped_top_song_listening_time, count)
                    // Shown once the count starts, so it never reads "0 minutes".
                    val shown = ease(seg(t, 0.56f, 0.59f))
                    centredText(measurer, line, DESIGN_W / 2f, top + side + 32f, 7.5f, p.accent.fade(page * shown), u)
                }

                val k = ease(seg(t, 0.06f, 0.18f))
                finger(
                    c,
                    cx = mix(200f, 46f, k),
                    cy = mix(120f, 100f, k),
                    visible = seg(t, 0.04f, 0.08f) * (1f - seg(t, 0.32f, 0.38f)),
                    tap = seg(t, 0.22f, 0.30f),
                    u = u,
                )
            }
        }
    }
}
