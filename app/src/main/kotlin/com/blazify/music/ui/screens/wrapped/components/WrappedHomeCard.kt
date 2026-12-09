/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped.components

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import com.blazify.music.R
import com.blazify.music.ui.component.animated
import com.blazify.music.ui.component.rememberSongColors
import com.blazify.music.ui.component.songFill
import com.blazify.music.ui.screens.wrapped.WrappedConstants
import com.blazify.music.utils.loadedBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/** Tile size, gap, column stagger and tilt of the wall, in dp and degrees. */
private const val TILE = 92f
private const val GAP = 8f
private const val STAGGER = 34f
private const val TILT = -9f

/** Where the text ends and the wall begins to show, in dp from the card's left edge. */
private const val TEXT_ZONE = 220f

/** How far the wall drifts each way along its columns, in dp, and how long one way takes. */
private const val DRIFT = 18f
private const val DRIFT_PERIOD_MS = 14_000

/** Extra wall drawn past every edge of the card, so the drift never reaches a bare edge. */
private const val WALL_MARGIN = 24f

/**
 * The Home card that offers Wrapped: a tilted wall of the person's own most-played covers fading
 * into the card, the year big in the scoreboard face the Wrapped pages use, their minutes and top
 * artist, and Open in the colours of the song that's playing, like the song recognition button.
 *
 * The wall is drawn once, off the main thread, into one picture with its corners already
 * rounded, and kept for the next time the card scrolls into view: a tilted, clipped cover per
 * tile drawn live on every frame is what made Search stutter on slower phones. The card grows
 * with the text size and the wall fills whatever width it is given, phone or tablet, upright or
 * on its side.
 */
@Composable
fun WrappedHomeCard(
    ready: Boolean,
    covers: List<String>,
    minutes: Long,
    topArtist: String?,
    onOpen: () -> Unit,
    onVideo: () -> Unit,
    onHide: () -> Unit,
) {
    WrappedTheme {
        val palette = LocalWrappedPalette.current
        val year = WrappedConstants.year()
        val container = MaterialTheme.colorScheme.surfaceContainer
        val onContainer = MaterialTheme.colorScheme.onSurface
        val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        val density = LocalDensity.current.density
        var size by remember { mutableStateOf(IntSize.Zero) }
        val placeholder = onContainer.copy(alpha = if (isDark) 0.07f else 0.06f)
        val wall = rememberWall(covers, size, density, placeholder)
        val wallAlpha by animateFloatAsState(if (wall != null) 1f else 0f, tween(400), label = "wall")

        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(container)
                    .heightIn(min = 186.dp)
                    // The whole card opens Wrapped; the ✕ and Video keep their own taps.
                    .clickable(role = Role.Button, onClick = onOpen)
                    .onSizeChanged { size = it },
        ) {
            wall?.let { bitmap ->
                // The wall drifts slowly along its columns. Only the finished picture moves, on
                // its own layer: nothing is drawn again and the card is not recomposed per frame.
                val drift = if (stillWall()) null else rememberDrift()
                val margin = WALL_MARGIN * density
                val dx = sin(Math.toRadians(-TILT.toDouble())).toFloat()
                val dy = cos(Math.toRadians(-TILT.toDouble())).toFloat()
                Box(
                    Modifier
                        .matchParentSize()
                        .graphicsLayer {
                            alpha = wallAlpha
                            val t = (drift?.value ?: 0f) * DRIFT * density
                            translationX = t * dx
                            translationY = t * dy
                        }.drawBehind { drawImage(bitmap, topLeft = Offset(-margin, -margin)) },
                )
            }
            // The wall fades out where the words are: solid behind them, gone at the right.
            Box(
                Modifier
                    .matchParentSize()
                    .drawBehind {
                        val zone = TEXT_ZONE.dp.toPx()
                        val w = size.width
                        fun stop(x: Float) = (x / w).coerceIn(0f, 1f)
                        drawRect(
                            Brush.horizontalGradient(
                                stop(0f) to container,
                                stop(zone * 0.75f) to container,
                                stop(zone * 1.05f) to container.copy(alpha = 0.8f),
                                stop(zone * 1.05f + 200.dp.toPx()) to container.copy(alpha = 0.1f),
                                1f to container.copy(alpha = 0.1f),
                            ),
                        )
                        drawRect(
                            Brush.verticalGradient(
                                0.6f to Color.Transparent,
                                1f to container.copy(alpha = 0.7f),
                            ),
                        )
                    },
            )
            // Hides the card for this year; Settings › Content brings it back.
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(container.copy(alpha = 0.75f))
                        .clickable(role = Role.Button, onClick = onHide),
            ) {
                Icon(
                    painterResource(R.drawable.close),
                    contentDescription = stringResource(R.string.wrapped_card_hide),
                    tint = onContainer.copy(alpha = 0.8f),
                    modifier = Modifier.size(16.dp),
                )
            }
            Column(
                verticalArrangement = Arrangement.Bottom,
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .widthIn(max = 300.dp)
                        .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.small_icon), contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = "BLAZIFY · " + stringResource(R.string.wrapped_group_title).uppercase() + " $year",
                        color = onContainer.copy(alpha = 0.7f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.8.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = year.toString(),
                    color = palette.accent,
                    fontFamily = SportFamily,
                    fontSize = 64.sp,
                    lineHeight = 64.sp,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Text(
                    text = statLine(ready, minutes, topArtist),
                    color = onContainer.copy(alpha = 0.72f),
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.size(11.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    val song = animated(rememberSongColors(isDark))
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier =
                            Modifier
                                .heightIn(min = 40.dp)
                                .songFill(song, RoundedCornerShape(50))
                                .then(if (ready) Modifier.clickable(role = Role.Button, onClick = onOpen) else Modifier)
                                .graphicsLayer { alpha = if (ready) 1f else 0.6f }
                                .padding(horizontal = 24.dp, vertical = 9.dp),
                    ) {
                        if (ready) {
                            Text(stringResource(R.string.open), color = song.ink, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
                        } else {
                            com.blazify.music.ui.component.BlazeLoader(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = song.ink)
                        }
                    }
                    if (ready) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier =
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable(role = Role.Button, onClick = onVideo)
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                        ) {
                            Icon(painterResource(R.drawable.play), contentDescription = null, tint = onContainer.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                stringResource(R.string.wrapped_card_video),
                                color = onContainer.copy(alpha = 0.85f),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun statLine(
    ready: Boolean,
    minutes: Long,
    topArtist: String?,
): String {
    if (!ready || minutes <= 0) return stringResource(R.string.wrapped_ready_subtitle)
    val m = stringResource(R.string.wrapped_card_minutes, NumberFormat.getIntegerInstance().format(minutes))
    return if (topArtist.isNullOrBlank()) m else m + " · " + stringResource(R.string.wrapped_card_top_artist, topArtist)
}

/** The last wall drawn, so the card coming back into view shows it at once instead of drawing it again. */
private var lastWall: Pair<String, ImageBitmap>? = null

/**
 * The wall as one picture the size of the card. Before the covers are known (or while they
 * load) it is the same wall of plain tiles, so the card never jumps from empty to full.
 */
@Composable
private fun rememberWall(
    covers: List<String>,
    size: IntSize,
    density: Float,
    placeholder: Color,
): ImageBitmap? {
    val context = LocalContext.current
    val key = "${covers.joinToString()}|${size.width}x${size.height}|${placeholder.toArgb()}"
    var wall by remember { mutableStateOf(lastWall?.takeIf { it.first == key }?.second) }
    LaunchedEffect(key) {
        if (size.width == 0 || size.height == 0) return@LaunchedEffect
        lastWall?.takeIf { it.first == key }?.let {
            wall = it.second
            return@LaunchedEffect
        }
        val tilePx = (TILE * density).toInt()
        val images =
            withContext(Dispatchers.IO) {
                coroutineScope {
                    covers.map { url ->
                        async {
                            val request = ImageRequest.Builder(context).data(url).size(tilePx, tilePx).allowHardware(false).build()
                            runCatching { context.imageLoader.execute(request) }.getOrNull().loadedBitmap()
                        }
                    }.awaitAll().filterNotNull()
                }
            }
        // Drawn bigger than the card by a margin on every side, so the drift never shows an edge.
        val margin = (WALL_MARGIN * density).toInt()
        val drawn =
            withContext(Dispatchers.Default) {
                drawWall(images, IntSize(size.width + 2 * margin, size.height + 2 * margin), density, placeholder.toArgb(), margin.toFloat())
            }
        if (images.isNotEmpty()) lastWall = key to drawn
        wall = drawn
    }
    return wall
}

/**
 * Tiles in staggered columns, tilted, starting a little left of where the words end so the fade
 * runs over them, and reaching past every edge so no corner of the card shows through.
 */
private fun drawWall(
    images: List<Bitmap>,
    size: IntSize,
    density: Float,
    placeholder: Int,
    margin: Float = 0f,
): ImageBitmap {
    val out = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    val tile = TILE * density
    val step = (TILE + GAP) * density
    val radius = 10f * density
    val left = (TEXT_ZONE - 110f) * density + margin
    // The tilt turns the grid about the card's centre; this much extra on each side keeps it covering.
    val spread = size.height * 0.6f + step
    val cols = ceil((size.width - left + spread) / step).toInt() + 1
    val rows = ceil((size.height + 2 * spread) / step).toInt() + 1
    c.rotate(TILT, size.width / 2f, size.height / 2f)
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = placeholder }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val matrix = Matrix()
    val rect = RectF()
    for (col in 0 until cols) {
        val x = left + col * step
        val shift = if (col % 2 == 1) -STAGGER * density else 0f
        for (row in 0 until rows) {
            val y = -spread + row * step + shift
            rect.set(x, y, x + tile, y + tile)
            if (images.isEmpty()) {
                c.drawRoundRect(rect, radius, radius, fill)
            } else {
                // Side by side and one above the other, two tiles never show the same cover
                // (unless there is only one): down a column covers go one by one, across a row
                // they skip by a step that never comes back round to the same one.
                val k = if (images.size <= 2) 1 else images.size / 2 + 1
                val img = images[(row + col * k) % images.size]
                val shader = BitmapShader(img, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                val s = maxOf(tile / img.width, tile / img.height)
                matrix.setScale(s, s)
                matrix.postTranslate(x + (tile - img.width * s) / 2f, y + (tile - img.height * s) / 2f)
                shader.setLocalMatrix(matrix)
                paint.shader = shader
                c.drawRoundRect(rect, radius, radius, paint)
            }
        }
    }
    return out.asImageBitmap()
}

/** −1…1 and back over [DRIFT_PERIOD_MS], eased at the ends so the turn is never seen. */
@Composable
private fun rememberDrift(): State<Float> =
    rememberInfiniteTransition(label = "wallDrift").animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(DRIFT_PERIOD_MS, easing = EaseInOutSine), RepeatMode.Reverse),
        label = "wallDrift",
    )

/**
 * The wall keeps still where motion costs more than it gives: phones Android calls low on memory,
 * under 3 GB or with four cores or fewer, battery saver, and animations turned off.
 */
@Composable
private fun stillWall(): Boolean {
    val context = LocalContext.current
    return remember {
        val am = context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        val mem = android.app.ActivityManager.MemoryInfo().also { am?.getMemoryInfo(it) }
        val power = context.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
        val animationsOff =
            android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        am?.isLowRamDevice == true ||
            (mem.totalMem in 1 until 3L * 1024 * 1024 * 1024) ||
            Runtime.getRuntime().availableProcessors() <= 4 ||
            power?.isPowerSaveMode == true ||
            animationsOff
    }
}
