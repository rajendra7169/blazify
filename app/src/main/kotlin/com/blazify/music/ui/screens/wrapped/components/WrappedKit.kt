/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.blazify.music.R
import kotlin.math.sin
import kotlin.random.Random

/** The Blaze colours Wrapped is drawn in: the brand amber running into ember orange. */
object WrappedColors {
    val Amber = Color(0xFFFFA726)
    val Ember = Color(0xFFFF7043)
    val Deep = Color(0xFFE64A19)
    val Text = Color.White
    val Soft = Color.White.copy(alpha = 0.72f)
    val Faint = Color.White.copy(alpha = 0.10f)
    val Fire = Brush.linearGradient(listOf(Amber, Ember))
}

/** Where a page's glow sits, as a fraction of its width and height. */
data class Glow(val x: Float, val y: Float)

/**
 * Every Wrapped page stands on this: black, one slow amber glow and embers drifting up. The
 * embers and the glow's breathing are read only while drawing, so they repaint without
 * recomposing the page.
 */
@Composable
fun WrappedPage(
    glow: Glow = Glow(0.5f, 0.35f),
    embers: Int = 22,
    content: @Composable BoxScope.() -> Unit,
) {
    val breathe = rememberInfiniteTransition(label = "glow")
    val glowAlpha by breathe.animateFloat(
        initialValue = 0.75f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "glowAlpha",
    )
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .drawBehind {
                    val center = Offset(size.width * glow.x, size.height * glow.y)
                    drawCircle(
                        brush =
                            Brush.radialGradient(
                                colors =
                                    listOf(
                                        WrappedColors.Amber.copy(alpha = 0.34f * glowAlpha),
                                        WrappedColors.Ember.copy(alpha = 0.14f * glowAlpha),
                                        Color.Transparent,
                                    ),
                                center = center,
                                radius = size.maxDimension * 0.62f,
                            ),
                        radius = size.maxDimension * 0.62f,
                        center = center,
                    )
                },
    ) {
        EmberField(count = embers)
        content()
    }
}

private class Ember(
    val x: Float,
    val y: Float,
    val radius: Float,
    val speed: Float,
    val sway: Float,
    val warmth: Float,
    val alpha: Float,
)

/** Small sparks rising and swaying, like embers off a fire. One clock drives them all. */
@Composable
fun EmberField(count: Int = 22) {
    val embers =
        remember(count) {
            val random = Random(count * 31 + 7)
            List(count) {
                Ember(
                    x = random.nextFloat(),
                    y = random.nextFloat(),
                    radius = 1.2f + random.nextFloat() * 2.8f,
                    speed = 0.025f + random.nextFloat() * 0.06f,
                    sway = random.nextFloat() * 6.28f,
                    warmth = random.nextFloat(),
                    alpha = 0.35f + random.nextFloat() * 0.5f,
                )
            }
        }
    val clock = rememberInfiniteTransition(label = "embers")
    val seconds by clock.animateFloat(
        initialValue = 0f,
        targetValue = 600f,
        animationSpec = infiniteRepeatable(tween(600_000, easing = LinearEasing), RepeatMode.Restart),
        label = "seconds",
    )
    Canvas(Modifier.fillMaxSize()) {
        val t = seconds
        embers.forEach { e ->
            val y = ((e.y - t * e.speed) % 1f + 1f) % 1f
            val x = e.x + sin(t * 0.7f + e.sway) * 0.018f
            // Brightest low down, fading out as they rise.
            val fade = (y * 1.3f).coerceIn(0f, 1f)
            drawCircle(
                color = lerp(WrappedColors.Amber, WrappedColors.Deep, e.warmth).copy(alpha = e.alpha * fade),
                radius = e.radius.dp.toPx(),
                center = Offset(x * size.width, y * size.height),
            )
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
            fadeIn(tween(700, delayMillis = delay)) +
                slideInVertically(tween(700, delayMillis = delay, easing = FastOutSlowInEasing)) { it / 3 },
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

/**
 * A big count in the Blaze gradient. It is sized once for its final value so the counting
 * up never makes it jump in size.
 */
@Composable
fun FireNumber(
    shown: () -> String,
    finalText: String,
    maxSize: Int = 120,
) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
        val base =
            TextStyle(
                brush = WrappedColors.Fire,
                fontWeight = FontWeight.Black,
                letterSpacing = (-2).sp,
                textAlign = TextAlign.Center,
            )
        val style =
            remember(finalText, constraints.maxWidth) {
                var s = base.copy(fontSize = maxSize.sp)
                while (measurer.measure(finalText, s).size.width > constraints.maxWidth && s.fontSize.value > 24f) {
                    s = s.copy(fontSize = s.fontSize * 0.92f)
                }
                s.copy(lineHeight = s.fontSize * 1.05f)
            }
        Text(text = shown(), style = style, maxLines = 1)
    }
}

/**
 * Artwork with a Blaze ring. Under the picture sits a gradient tile with an icon, so a
 * missing or failed picture still looks deliberate instead of empty.
 */
@Composable
fun WrappedArt(
    url: String?,
    size: Dp,
    circle: Boolean,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    ring: Dp = 2.dp,
) {
    val shape: Shape = if (circle) CircleShape else RoundedCornerShape(size * 0.1f)
    val inner: Shape = if (circle) CircleShape else RoundedCornerShape(size * 0.1f - 3.dp)
    Box(
        modifier =
            modifier
                .size(size)
                .border(ring, WrappedColors.Fire, shape)
                .padding(ring + 3.dp)
                .clip(inner)
                .background(
                    Brush.linearGradient(listOf(WrappedColors.Amber.copy(alpha = 0.35f), WrappedColors.Deep.copy(alpha = 0.25f))),
                ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(if (circle) R.drawable.person else R.drawable.music_note),
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.55f),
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

/** A hero picture with a warm glow behind it. */
@Composable
fun GlowingArt(
    url: String?,
    size: Dp,
    circle: Boolean,
    contentDescription: String?,
) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(size + 40.dp)) {
        Box(
            Modifier
                .size(size + 40.dp)
                .drawBehind {
                    drawCircle(
                        Brush.radialGradient(
                            listOf(WrappedColors.Ember.copy(alpha = 0.45f), Color.Transparent),
                            radius = this.size.minDimension / 2f,
                        ),
                    )
                },
        )
        WrappedArt(url = url, size = size, circle = circle, contentDescription = contentDescription, ring = 3.dp)
    }
}

/** One row of a top-five list; the first gets a warm card under it. */
@Composable
fun RankRow(
    rank: Int,
    imageUrl: String?,
    title: String,
    subtitle: String,
    circle: Boolean,
) {
    val first = rank == 1
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(if (first) WrappedColors.Amber.copy(alpha = 0.14f) else Color.Transparent)
                .padding(horizontal = 12.dp, vertical = if (first) 12.dp else 8.dp),
    ) {
        Text(
            text = rank.toString(),
            style = TextStyle(brush = WrappedColors.Fire, fontWeight = FontWeight.Black, fontSize = if (first) 34.sp else 28.sp),
            textAlign = TextAlign.Center,
            modifier = Modifier.width(40.dp),
        )
        Spacer(Modifier.width(12.dp))
        WrappedArt(url = imageUrl, size = if (first) 64.dp else 54.dp, circle = circle, contentDescription = null, ring = 1.5.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = WrappedColors.Text,
                fontWeight = FontWeight.Bold,
                fontSize = if (first) 18.sp else 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(text = subtitle, color = WrappedColors.Soft, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A page laid out as a centred column over [WrappedPage]. */
@Composable
fun WrappedColumn(
    glow: Glow = Glow(0.5f, 0.35f),
    content: @Composable ColumnScope.() -> Unit,
) {
    WrappedPage(glow = glow) {
        Column(
            modifier = Modifier.fillMaxSize().padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            content = content,
        )
    }
}

/** A gently swaying logo, for the first and last pages. */
@Composable
fun FloatingLogo(size: Dp) {
    val float = rememberInfiniteTransition(label = "logo")
    val lift by float.animateFloat(
        initialValue = -6f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "lift",
    )
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(size * 1.7f)) {
        Box(
            Modifier
                .size(size * 1.7f)
                .drawBehind {
                    drawCircle(
                        Brush.radialGradient(
                            listOf(WrappedColors.Amber.copy(alpha = 0.5f), Color.Transparent),
                            radius = this.size.minDimension / 2f,
                        ),
                    )
                },
        )
        androidx.compose.foundation.Image(
            painter = painterResource(R.drawable.blaze_logo),
            contentDescription = null,
            modifier = Modifier.size(size).graphicsLayer { translationY = lift.dp.toPx() },
        )
    }
}

/**
 * The cover of the year's playlist, drawn here rather than shipped as a picture: the Blaze
 * gradient, rings like the Together orbit, the glyph, BLAZIFY / WRAPPED and the year.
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

        val bg = Paint(Paint.ANTI_ALIAS_FLAG)
        bg.shader = LinearGradient(0f, 0f, s, s, intArrayOf(0xFFFFB74D.toInt(), 0xFFFF7043.toInt(), 0xFFD84315.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, s, s, bg)

        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = android.graphics.Color.WHITE
        }
        val cx = s * 0.78f
        val cy = s * 0.26f
        listOf(0.16f to 0.55f, 0.27f to 0.35f, 0.40f to 0.22f, 0.55f to 0.12f).forEach { (r, a) ->
            ring.alpha = (a * 255).toInt()
            ring.strokeWidth = s * 0.006f
            canvas.drawCircle(cx, cy, s * r, ring)
        }
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
        canvas.drawCircle(cx - s * 0.27f * 0.71f, cy + s * 0.27f * 0.71f, s * 0.022f, dot)
        dot.alpha = 170
        canvas.drawCircle(cx + s * 0.40f, cy + s * 0.04f, s * 0.016f, dot)

        BitmapFactory.decodeResource(context.resources, R.drawable.small_icon)?.let { glyph ->
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = PorterDuffColorFilter(android.graphics.Color.WHITE, PorterDuff.Mode.SRC_IN)
            }
            val g = s * 0.11f
            canvas.drawBitmap(glyph, null, RectF(s * 0.07f, s * 0.07f, s * 0.07f + g, s * 0.07f + g), p)
        }

        val brand = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            textSize = s * 0.05f
            letterSpacing = 0.32f
        }
        canvas.drawText("BLAZIFY", s * 0.07f + s * 0.135f, s * 0.07f + s * 0.075f, brand)

        val word = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            textSize = s * 0.15f
            letterSpacing = -0.01f
        }
        canvas.drawText("WRAPPED", s * 0.065f, s * 0.70f, word)

        val yearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF2A0E00.toInt()
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            textSize = s * 0.27f
            letterSpacing = -0.03f
        }
        canvas.drawText(year.toString(), s * 0.055f, s * 0.93f, yearPaint)
        return bitmap
    }
}

/** The Home card that offers Wrapped: the Blaze gradient, rings, the year and an Open pill. */
@Composable
fun WrappedHomeCard(
    ready: Boolean,
    onOpen: () -> Unit,
) {
    val year = com.blazify.music.ui.screens.wrapped.WrappedConstants.year()
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Brush.linearGradient(listOf(Color(0xFFFFA726), Color(0xFFFF7043), Color(0xFFD84315))))
                .drawBehind {
                    val c = Offset(size.width * 0.86f, size.height * 0.22f)
                    listOf(0.30f to 0.35f, 0.52f to 0.22f, 0.76f to 0.12f).forEach { (r, a) ->
                        drawCircle(
                            Color.White.copy(alpha = a),
                            radius = size.height * r,
                            center = c,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()),
                        )
                    }
                },
    ) {
        Text(
            text = year.toString(),
            color = Color(0xFF2A0E00).copy(alpha = 0.22f),
            fontSize = 84.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-3).sp,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp),
        )
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.small_icon), contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "BLAZIFY · " + androidx.compose.ui.res.stringResource(R.string.wrapped_group_title).uppercase() + " $year",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp,
                )
            }
            Spacer(Modifier.size(12.dp))
            Text(
                text = androidx.compose.ui.res.stringResource(R.string.wrapped_ready_title),
                color = Color.White,
                fontSize = 24.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.Black,
            )
            Spacer(Modifier.size(4.dp))
            Text(
                text = androidx.compose.ui.res.stringResource(R.string.wrapped_ready_subtitle),
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 14.sp,
            )
            Spacer(Modifier.size(16.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (ready) Color(0xFF1A0A00) else Color(0xFF1A0A00).copy(alpha = 0.5f))
                        .then(if (ready) Modifier.clickableNoRipple(onOpen) else Modifier)
                        .padding(horizontal = 26.dp, vertical = 11.dp),
            ) {
                if (ready) {
                    Text(androidx.compose.ui.res.stringResource(R.string.open), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                } else {
                    com.blazify.music.ui.component.BlazeLoader(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                }
            }
        }
    }
}

private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = this.then(Modifier.clickable(onClick = onClick))
