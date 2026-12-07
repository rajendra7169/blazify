/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Typeface
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.blazify.music.R
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

/**
 * Wrapped's colours. Dark is black with white type, the way people who use dark mode want it; light is
 * near-white with near-black type. Amber is only an accent: the year, a stripe, a button, a ring.
 */
@Immutable
data class WrappedPalette(
    val dark: Boolean,
    val background: Color,
    val text: Color,
    val soft: Color,
    val faint: Color,
    val card: Color,
    val accent: Color,
    val onAccent: Color,
)

private val DarkWrapped =
    WrappedPalette(
        dark = true,
        background = Color.Black,
        text = Color.White,
        soft = Color.White.copy(alpha = 0.62f),
        faint = Color.White.copy(alpha = 0.08f),
        card = Color(0xFF141414),
        accent = Color(0xFFFFA726),
        onAccent = Color(0xFF1A0E00),
    )

private val LightWrapped =
    WrappedPalette(
        dark = false,
        background = Color(0xFFFAFAFA),
        text = Color(0xFF121212),
        soft = Color(0xFF121212).copy(alpha = 0.62f),
        faint = Color.Black.copy(alpha = 0.06f),
        card = Color(0xFFEFEFEF),
        accent = Color(0xFFEF6C00),
        onAccent = Color.White,
    )

val LocalWrappedPalette = staticCompositionLocalOf { DarkWrapped }

/** Picks the dark or light Wrapped palette from the app's own theme. */
@Composable
fun WrappedTheme(content: @Composable () -> Unit) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    CompositionLocalProvider(LocalWrappedPalette provides if (dark) DarkWrapped else LightWrapped, content = content)
}

object WrappedColors {
    val Text: Color @Composable @ReadOnlyComposable get() = LocalWrappedPalette.current.text
    val Soft: Color @Composable @ReadOnlyComposable get() = LocalWrappedPalette.current.soft
    val Faint: Color @Composable @ReadOnlyComposable get() = LocalWrappedPalette.current.faint
    val Card: Color @Composable @ReadOnlyComposable get() = LocalWrappedPalette.current.card
    val Accent: Color @Composable @ReadOnlyComposable get() = LocalWrappedPalette.current.accent
    val OnAccent: Color @Composable @ReadOnlyComposable get() = LocalWrappedPalette.current.onAccent
    val Background: Color @Composable @ReadOnlyComposable get() = LocalWrappedPalette.current.background
}

/** Roboto Condensed bold italic: the scoreboard face for every big number. */
val SportFamily: FontFamily =
    FontFamily(Typeface(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD_ITALIC)))

/** Every Wrapped page stands on this: the plain background with Blaze flames and notes drifting up. */
@Composable
fun WrappedPage(
    particles: Int = 14,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(LocalWrappedPalette.current.background),
    ) {
        MusicParticles(count = particles)
        content()
    }
}

private class Particle(
    val x: Float,
    val y: Float,
    val size: Float,
    val speed: Float,
    val wobble: Float,
    val phase: Float,
    val flame: Boolean,
    val warm: Boolean,
    val alpha: Float,
)

/**
 * Small Blaze flames and music notes floating up, tilting as they go. Mostly in the text colour at a
 * whisper, a few in amber. One clock drives them all and they are read only while drawing.
 */
@Composable
fun MusicParticles(count: Int = 14) {
    val palette = LocalWrappedPalette.current
    val flame = painterResource(R.drawable.small_icon)
    val note = painterResource(R.drawable.music_note)
    val particles =
        remember(count) {
            val random = Random(count * 17 + 3)
            List(count) {
                Particle(
                    x = 0.06f + random.nextFloat() * 0.88f,
                    y = random.nextFloat(),
                    size = 12f + random.nextFloat() * 14f,
                    speed = 0.012f + random.nextFloat() * 0.022f,
                    wobble = 0.3f + random.nextFloat() * 0.5f,
                    phase = random.nextFloat() * 6.28f,
                    flame = random.nextFloat() < 0.4f,
                    warm = random.nextFloat() < 0.3f,
                    alpha = 0.10f + random.nextFloat() * 0.10f,
                )
            }
        }
    val plain = remember(palette) { ColorFilter.tint(palette.text) }
    val warm = remember(palette) { ColorFilter.tint(palette.accent) }
    val strength = if (palette.dark) 1f else 0.75f
    val clock = rememberInfiniteTransition(label = "particles")
    val seconds by clock.animateFloat(
        initialValue = 0f,
        targetValue = 600f,
        animationSpec = infiniteRepeatable(tween(600_000, easing = LinearEasing), RepeatMode.Restart),
        label = "seconds",
    )
    Canvas(Modifier.fillMaxSize()) {
        val t = seconds
        particles.forEach { p ->
            val y = ((p.y - t * p.speed) % 1f + 1f) % 1f
            val x = p.x + sin(t * p.wobble + p.phase) * 0.02f
            // Fade in at the bottom edge and out at the top, so nothing pops.
            val edge = minOf(y / 0.12f, (1f - y) / 0.12f, 1f).coerceIn(0f, 1f)
            val s = p.size.dp.toPx()
            translate(x * size.width - s / 2f, y * size.height - s / 2f) {
                rotate(degrees = sin(t * p.wobble * 0.8f + p.phase) * 16f, pivot = Offset(s / 2f, s / 2f)) {
                    with(if (p.flame) flame else note) {
                        draw(
                            size = Size(s, s),
                            alpha = (p.alpha * (if (p.warm) 1.7f else 1f) * edge * strength).coerceAtMost(1f),
                            colorFilter = if (p.warm) warm else plain,
                        )
                    }
                }
            }
        }
    }
}

/** Fades and lifts [content] in after [delay] ms, once [visible]. */
@Composable
fun Reveal(
    visible: Boolean,
    delay: Int,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter =
            fadeIn(tween(560, delayMillis = delay)) +
                slideInVertically(tween(640, delayMillis = delay, easing = CubicBezierEasing(0.2f, 0.9f, 0.2f, 1f))) { it / 4 },
    ) {
        content()
    }
}

/** The line above a number or a reveal. */
@Composable
fun WrappedHeadline(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        color = WrappedColors.Text,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
        modifier = modifier.padding(horizontal = 28.dp),
    )
}

@Composable
fun WrappedSubline(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        color = WrappedColors.Soft,
        fontSize = 17.sp,
        lineHeight = 23.sp,
        textAlign = TextAlign.Center,
        modifier = modifier.padding(horizontal = 28.dp),
    )
}

private class ScoreCell(
    val x: Float,
    val width: Float,
    val digit: Int,
    // For a digit: the ten glyphs of its own script, 0 to 9. Otherwise the one fixed glyph.
    val glyphs: List<TextLayoutResult>,
)

private class ScoreLayout(
    val cells: List<ScoreCell>,
    val width: Float,
    val height: Float,
    val slant: Float,
)

private fun layoutScore(
    measurer: TextMeasurer,
    text: String,
    style: TextStyle,
): ScoreLayout {
    val byZero = HashMap<Char, List<TextLayoutResult>>()
    var x = 0f
    var height = 0f
    val cells =
        text.map { c ->
            if (Character.isDigit(c)) {
                val value = Character.getNumericValue(c)
                val zero = c - value
                val glyphs = byZero.getOrPut(zero) { (0..9).map { measurer.measure((zero + it).toString(), style) } }
                val w = glyphs.maxOf { it.size.width }.toFloat()
                height = maxOf(height, glyphs.maxOf { it.size.height }.toFloat())
                ScoreCell(x, w, value, glyphs).also { x += w }
            } else {
                val glyph = measurer.measure(c.toString(), style)
                height = maxOf(height, glyph.size.height.toFloat())
                ScoreCell(x, glyph.size.width.toFloat(), -1, listOf(glyph)).also { x += glyph.size.width }
            }
        }
    return ScoreLayout(cells, x, height, style.fontSize.value)
}

private val SettleEasing = CubicBezierEasing(0.12f, 0f, 0f, 1f)

/**
 * A big number that rolls in like a stadium scoreboard: every digit spins on its own drum, the right
 * ones faster, and they settle left to right. On landing it punches once and an amber speed stripe
 * slides in under it. Works in any script's digits. All the motion is read while drawing, so it never
 * recomposes.
 */
@Composable
fun ScoreNumber(
    text: String,
    play: Boolean,
    modifier: Modifier = Modifier,
    maxSize: Int = 128,
    color: Color = WrappedColors.Text,
    stripe: Boolean = true,
    durationMillis: Int = 2100,
) {
    val palette = LocalWrappedPalette.current
    val measurer = rememberTextMeasurer()
    val roll = remember(text) { Animatable(0f) }
    val land = remember(text) { Animatable(0f) }
    LaunchedEffect(play, text) {
        if (play && roll.value < 1f) {
            roll.animateTo(1f, tween(durationMillis, easing = LinearEasing))
            land.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 420f))
        }
    }
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
        val maxWidth = constraints.maxWidth.toFloat()
        val layout =
            remember(text, maxWidth) {
                var fontSize = maxSize.toFloat()
                fun build() = layoutScore(measurer, text, TextStyle(fontFamily = SportFamily, fontSize = fontSize.sp, letterSpacing = 0.sp))
                var l = build()
                while (l.width > maxWidth * 0.94f && fontSize > 28f) {
                    fontSize *= 0.92f
                    l = build()
                }
                l
            }
        val density = LocalDensity.current
        val stripeHeight = with(density) { 7.dp.toPx() }
        val stripeGap = with(density) { 2.dp.toPx() }
        val overhang = layout.height * 0.12f
        val digits = layout.cells.count { it.digit >= 0 }
        Canvas(
            modifier =
                Modifier
                    .size(
                        width = with(density) { (layout.width + overhang * 2).toDp() },
                        height = with(density) { (layout.height + stripeGap + stripeHeight).toDp() },
                    ).graphicsLayer {
                        val punch = sin(PI.toFloat() * land.value.coerceIn(0f, 1f)) * 0.07f
                        scaleX = 1f + punch
                        scaleY = 1f + punch
                    },
        ) {
            val p = roll.value
            var k = 0
            layout.cells.forEach { cell ->
                val left = overhang + cell.x
                if (cell.digit < 0) {
                    val g = cell.glyphs[0]
                    drawText(g, color, topLeft = Offset(left, 0f), alpha = p.coerceIn(0f, 1f))
                    return@forEach
                }
                // Digits settle left to right: the first lands at 72% of the roll, the last at 100%.
                val end = if (digits > 1) 0.72f + 0.28f * k / (digits - 1) else 1f
                val local = SettleEasing.transform((p / end).coerceIn(0f, 1f))
                val travel = 10f * (2 + k) + cell.digit
                val pos = local * travel
                val whole = floor(pos).toInt()
                val frac = pos - whole
                val a = cell.glyphs[whole % 10]
                val b = cell.glyphs[(whole + 1) % 10]
                clipRect(left = left - overhang, top = 0f, right = left + cell.width + overhang, bottom = layout.height) {
                    // The leaving digit fades as the arriving one firms up, so a spinning drum reads as a
                    // soft blur instead of sliced glyphs.
                    drawText(a, color, topLeft = Offset(left + (cell.width - a.size.width) / 2f, -frac * layout.height * 0.6f), alpha = 1f - frac)
                    if (frac > 0.001f) {
                        drawText(b, color, topLeft = Offset(left + (cell.width - b.size.width) / 2f, (1f - frac) * layout.height * 0.6f), alpha = frac)
                    }
                }
                k++
            }
            if (stripe) {
                val grow = land.value.coerceIn(0f, 1f)
                if (grow > 0f) {
                    val top = layout.height + stripeGap
                    val slant = stripeHeight * 1.1f
                    fun bar(
                        from: Float,
                        width: Float,
                        alpha: Float,
                    ) {
                        val path =
                            Path().apply {
                                moveTo(from + slant, top)
                                lineTo(from + slant + width, top)
                                lineTo(from + width, top + stripeHeight)
                                lineTo(from, top + stripeHeight)
                                close()
                            }
                        drawPath(path, palette.accent.copy(alpha = alpha))
                    }
                    val full = layout.width
                    val main = full * 0.42f * grow
                    val start = overhang + (full - full * 0.62f) / 2f
                    bar(start, main, 1f)
                    bar(start + full * 0.42f + stripeHeight * 1.4f, full * 0.12f * grow, 0.55f)
                    bar(start + full * 0.54f + stripeHeight * 2.8f, full * 0.05f * grow, 0.3f)
                }
            }
        }
    }
}

/**
 * Artwork with a quiet tile underneath, so a missing or failed picture still looks deliberate. No
 * ring on small pictures; [ring] draws a thin amber one on the big ones.
 */
@Composable
fun WrappedArt(
    url: String?,
    size: Dp,
    circle: Boolean,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    ring: Dp = 0.dp,
) {
    val palette = LocalWrappedPalette.current
    val shape: Shape = if (circle) CircleShape else RoundedCornerShape(size * 0.08f)
    Box(
        modifier =
            modifier
                .size(size)
                .then(if (ring > 0.dp) Modifier.border(ring, palette.accent, shape).padding(ring + 4.dp) else Modifier)
                .clip(shape)
                .background(palette.card),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(if (circle) R.drawable.person else R.drawable.music_note),
            contentDescription = null,
            tint = palette.soft,
            modifier = Modifier.size(size * 0.34f),
        )
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Thin amber rings breathing out from behind a circle, like sound leaving a speaker. */
private fun Modifier.soundRings(
    t: () -> Float,
    accent: Color,
    baseRadius: () -> Float,
    strength: () -> Float = { 1f },
): Modifier =
    drawBehind {
        val r0 = baseRadius()
        val s = strength()
        for (k in 0 until 3) {
            val p = (t() + k / 3f) % 1f
            drawCircle(
                color = accent.copy(alpha = 0.30f * (1f - p) * s),
                radius = r0 * (1f + p * 0.85f),
                style = Stroke(width = (0.6f + 1.4f * (1f - p)).dp.toPx()),
            )
        }
    }

/**
 * The hero picture of a "your top …" page. A song or an album slides a CD out from behind its cover,
 * spinning; an artist's photo gets sound rings.
 */
@Composable
fun HeroArt(
    url: String?,
    size: Dp,
    circle: Boolean,
    contentDescription: String?,
    play: Boolean,
) {
    val palette = LocalWrappedPalette.current
    val clock = rememberInfiniteTransition(label = "hero")
    val turn by clock.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(if (circle) 2400 else 3600, easing = LinearEasing), RepeatMode.Restart),
        label = "turn",
    )
    val out = remember { Animatable(0f) }
    LaunchedEffect(play) { if (play) out.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 120f)) }

    if (circle) {
        val density = LocalDensity.current
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .size(size * 1.5f)
                    .soundRings(
                        t = { turn },
                        accent = palette.accent,
                        baseRadius = { with(density) { (size / 2).toPx() } },
                        strength = { out.value.coerceIn(0f, 1f) },
                    ),
        ) {
            WrappedArt(url = url, size = size, circle = true, contentDescription = contentDescription, ring = 2.dp)
        }
        return
    }

    val flame = painterResource(R.drawable.small_icon)
    val glyphTint = remember { ColorFilter.tint(Color(0xFF5E6672)) }
    val disc = size * 0.92f
    val slide = size * 0.48f
    Box(modifier = Modifier.size(width = size + slide, height = size)) {
        Box(
            modifier =
                Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = (size - disc) / 2)
                    .size(disc)
                    .graphicsLayer { translationX = slide.toPx() * out.value },
        ) {
            // The silver face and its rainbow and light reflections stay still, as on a real disc
            // under a lamp; only the printing on the hub turns.
            // Turned half round so the sweep's seam sits under the cover.
            Canvas(Modifier.fillMaxSize()) { rotate(180f) { drawCompactDisc(palette) } }
            Canvas(Modifier.fillMaxSize().graphicsLayer { rotationZ = turn * 360f }) {
                val r = this.size.minDimension / 2f
                val g = r * 0.13f
                translate(center.x - g / 2f, center.y - r * 0.255f - g / 2f) {
                    with(flame) { draw(Size(g, g), colorFilter = glyphTint) }
                }
                // Moulded marks round the hub, like a disc's matrix ring.
                for (i in 0 until 14) {
                    val a = (i / 14f) * 2f * PI.toFloat() + 0.6f
                    if (i % 7 == 0) continue
                    val d = r * 0.27f
                    drawCircle(
                        Color(0xFF5E6672).copy(alpha = 0.55f),
                        radius = if (i % 3 == 0) r * 0.014f else r * 0.009f,
                        center = Offset(center.x + d * kotlin.math.cos(a), center.y + d * sin(a)),
                    )
                }
            }
        }
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .size(size)
                .shadow(if (palette.dark) 0.dp else 14.dp, RoundedCornerShape(size * 0.08f)),
        ) {
            WrappedArt(url = url, size = size, circle = false, contentDescription = contentDescription)
        }
    }
}

/**
 * A compact disc, data side up: a silver face with a soft rainbow sheen, fine track rings, the mirror
 * band and clear plastic hub, a see-through centre hole and two fixed glints of light.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCompactDisc(palette: WrappedPalette) {
    val r = size.minDimension / 2f
    val c = center
    val silver = Color(0xFFD5D9DF)
    // The rainbow a disc throws back, twice round and pale, over silver.
    drawCircle(
        brush =
            androidx.compose.ui.graphics.Brush.sweepGradient(
                listOf(
                    silver, Color(0xFFBFE4EE), Color(0xFFD8CCF2), Color(0xFFF1CFE0), Color(0xFFF3EBC8), silver,
                    Color(0xFFBFE4EE), Color(0xFFD8CCF2), Color(0xFFF1CFE0), Color(0xFFF3EBC8), silver,
                ),
                center = c,
            ),
        radius = r,
    )
    // Depth: a touch darker towards the rim.
    drawCircle(
        brush = androidx.compose.ui.graphics.Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.16f)), center = c, radius = r),
        radius = r,
    )
    // Fine track rings across the data area.
    var t = r * 0.40f
    var k = 0
    while (t < r * 0.96f) {
        drawCircle(
            (if (k % 2 == 0) Color.White else Color.Black).copy(alpha = 0.05f),
            radius = t,
            center = c,
            style = Stroke(0.6f),
        )
        t += r * 0.022f
        k++
    }
    // Two glints of light opposite each other, the cross every disc shows.
    drawCircle(
        brush =
            androidx.compose.ui.graphics.Brush.sweepGradient(
                // Drawn turned half round: these land upper right and lower left on screen.
                0.00f to Color.White.copy(alpha = 0f),
                0.36f to Color.White.copy(alpha = 0f),
                0.42f to Color.White.copy(alpha = 0.6f),
                0.47f to Color.White.copy(alpha = 0f),
                0.86f to Color.White.copy(alpha = 0f),
                0.92f to Color.White.copy(alpha = 0.45f),
                0.97f to Color.White.copy(alpha = 0f),
                1.00f to Color.White.copy(alpha = 0f),
                center = c,
            ),
        radius = r,
    )
    // Outer edge.
    drawCircle(Color(0xFF9AA1AB), radius = r - 0.6f, center = c, style = Stroke(1.2f))
    // Mirror band inside the data area, then the clear plastic hub.
    drawCircle(Color(0xFFE9ECF0), radius = r * 0.36f, center = c)
    drawCircle(Color(0xFFB9C0C9), radius = r * 0.36f, center = c, style = Stroke(1f))
    drawCircle(palette.background.copy(alpha = 0.55f), radius = r * 0.22f, center = c)
    drawCircle(Color.White.copy(alpha = 0.35f), radius = r * 0.22f, center = c, style = Stroke(1.2f))
    drawCircle(Color.White.copy(alpha = 0.18f), radius = r * 0.16f, center = c, style = Stroke(1f))
    // The hole shows what is behind the disc.
    drawCircle(palette.background, radius = r * 0.075f, center = c)
    drawCircle(Color.Black.copy(alpha = 0.18f), radius = r * 0.075f, center = c, style = Stroke(1f))
    // In dark mode the bright disc is dimmed a little so it sits in the black page.
    if (palette.dark) drawCircle(Color.Black.copy(alpha = 0.14f), radius = r, center = c)
}

/** One row of a top-five list; the first sits on a card. */
@Composable
fun RankRow(
    rank: Int,
    imageUrl: String?,
    title: String,
    subtitle: String,
    circle: Boolean,
) {
    val palette = LocalWrappedPalette.current
    val first = rank == 1
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(if (first) palette.card else Color.Transparent)
                .padding(horizontal = 12.dp, vertical = if (first) 12.dp else 8.dp),
    ) {
        Text(
            text = rank.toString(),
            color = if (first) palette.accent else palette.soft,
            fontFamily = SportFamily,
            fontSize = if (first) 36.sp else 30.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(40.dp),
        )
        Spacer(Modifier.width(12.dp))
        WrappedArt(url = imageUrl, size = if (first) 62.dp else 52.dp, circle = circle, contentDescription = null)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.text,
                fontWeight = FontWeight.Bold,
                fontSize = if (first) 18.sp else 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(text = subtitle, color = palette.soft, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A page laid out as a centred column over [WrappedPage]. */
@Composable
fun WrappedColumn(content: @Composable ColumnScope.() -> Unit) {
    WrappedPage {
        Column(
            modifier = Modifier.fillMaxSize().padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            content = content,
        )
    }
}

/**
 * The flame logo, alive: it springs in with a twist, then beats like a kick drum while thin amber
 * sound rings leave it. No glow behind it.
 */
@Composable
fun PulseLogo(size: Dp) {
    val palette = LocalWrappedPalette.current
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 200f)) }
    val clock = rememberInfiniteTransition(label = "beat")
    val t by clock.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
        label = "t",
    )
    val density = LocalDensity.current
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .size(size * 1.9f)
                .soundRings(
                    t = { t },
                    accent = palette.accent,
                    baseRadius = { with(density) { (size * 0.48f).toPx() } },
                    strength = { enter.value.coerceIn(0f, 1f) },
                ),
    ) {
        Image(
            painter = painterResource(R.drawable.blaze_logo),
            contentDescription = null,
            modifier =
                Modifier.size(size).graphicsLayer {
                    val e = enter.value
                    val beat = if (t < 0.1f) t / 0.1f else exp(-(t - 0.1f) * 10f)
                    val scale = (0.4f + 0.6f * e) * (1f + 0.06f * beat * e.coerceIn(0f, 1f))
                    scaleX = scale
                    scaleY = scale
                    rotationZ = (1f - e) * -28f
                    alpha = e.coerceIn(0f, 1f)
                },
        )
    }
}

/** A small up-arrow that nudges upward, telling people the next page is a swipe away. */
@Composable
fun SwipeHint(modifier: Modifier = Modifier) {
    val palette = LocalWrappedPalette.current
    val clock = rememberInfiniteTransition(label = "hint")
    val t by clock.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "t",
    )
    Icon(
        painter = painterResource(R.drawable.expand_less),
        contentDescription = null,
        tint = palette.soft,
        modifier =
            modifier.size(30.dp).graphicsLayer {
                val up = if (t < 0.5f) t * 2f else 2f - t * 2f
                translationY = -8.dp.toPx() * up
                alpha = 0.35f + 0.5f * up
            },
    )
}

/**
 * The cover of the year's playlist, drawn here rather than shipped as a picture: black, faint rings,
 * the amber glyph, BLAZIFY / WRAPPED and the year in amber.
 */
object WrappedCover {
    fun render(
        context: Context,
        year: Int,
        size: Int = 1024,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val s = size.toFloat()
        val amber = 0xFFFFA726.toInt()

        canvas.drawColor(0xFF0B0B0B.toInt())

        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = android.graphics.Color.WHITE
            strokeWidth = s * 0.004f
        }
        val cx = s * 0.80f
        val cy = s * 0.24f
        listOf(0.14f to 0.16f, 0.25f to 0.11f, 0.38f to 0.07f, 0.53f to 0.04f).forEach { (r, a) ->
            ring.alpha = (a * 255).toInt()
            canvas.drawCircle(cx, cy, s * r, ring)
        }
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = amber }
        canvas.drawCircle(cx - s * 0.25f * 0.71f, cy + s * 0.25f * 0.71f, s * 0.018f, dot)

        BitmapFactory.decodeResource(context.resources, R.drawable.small_icon)?.let { glyph ->
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = PorterDuffColorFilter(amber, PorterDuff.Mode.SRC_IN)
            }
            val g = s * 0.11f
            canvas.drawBitmap(glyph, null, RectF(s * 0.07f, s * 0.07f, s * 0.07f + g, s * 0.07f + g), p)
        }

        val brand = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            alpha = 190
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
            textSize = s * 0.05f
            letterSpacing = 0.32f
        }
        canvas.drawText("BLAZIFY", s * 0.07f + s * 0.135f, s * 0.07f + s * 0.075f, brand)

        val word = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            typeface = android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.BOLD)
            textSize = s * 0.15f
            letterSpacing = -0.01f
        }
        canvas.drawText("WRAPPED", s * 0.065f, s * 0.70f, word)

        val yearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = amber
            typeface = android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD_ITALIC)
            textSize = s * 0.30f
        }
        canvas.drawText(year.toString(), s * 0.055f, s * 0.94f, yearPaint)
        return bitmap
    }
}

/**
 * The Home card that offers Wrapped. It sits on the app's own card colour, so it is dark in dark mode
 * and light in light mode, with amber only on the year, the glyph and the Open button.
 */
@Composable
fun WrappedHomeCard(
    ready: Boolean,
    onOpen: () -> Unit,
) {
    WrappedTheme {
        val palette = LocalWrappedPalette.current
        val year = com.blazify.music.ui.screens.wrapped.WrappedConstants.year()
        val container = MaterialTheme.colorScheme.surfaceContainer
        val onContainer = MaterialTheme.colorScheme.onSurface
        val ringColor = onContainer.copy(alpha = 0.07f)
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(container)
                    .drawBehind {
                        val c = Offset(size.width * 0.88f, size.height * 0.2f)
                        listOf(0.28f, 0.50f, 0.74f).forEach { r ->
                            drawCircle(ringColor, radius = size.height * r, center = c, style = Stroke(1.dp.toPx()))
                        }
                    },
        ) {
            Text(
                text = year.toString(),
                color = palette.accent.copy(alpha = 0.16f),
                fontFamily = SportFamily,
                fontSize = 92.sp,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 14.dp),
            )
            Column(modifier = Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.small_icon), contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "BLAZIFY · " + stringResource(R.string.wrapped_group_title).uppercase() + " $year",
                        color = onContainer.copy(alpha = 0.7f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp,
                    )
                }
                Spacer(Modifier.size(12.dp))
                Text(
                    text = stringResource(R.string.wrapped_ready_title),
                    color = onContainer,
                    fontSize = 24.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.Black,
                )
                Spacer(Modifier.size(4.dp))
                Text(
                    text = stringResource(R.string.wrapped_ready_subtitle),
                    color = onContainer.copy(alpha = 0.65f),
                    fontSize = 14.sp,
                )
                Spacer(Modifier.size(16.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (ready) palette.accent else palette.accent.copy(alpha = 0.4f))
                            .then(if (ready) Modifier.clickable(onClick = onOpen) else Modifier)
                            .padding(horizontal = 26.dp, vertical = 11.dp),
                ) {
                    if (ready) {
                        Text(stringResource(R.string.open), color = palette.onAccent, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    } else {
                        com.blazify.music.ui.component.BlazeLoader(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = palette.onAccent)
                    }
                }
            }
        }
    }
}
