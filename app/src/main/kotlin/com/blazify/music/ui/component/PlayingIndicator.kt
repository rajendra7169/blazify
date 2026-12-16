/**
 * Blazify Project (C) 2026
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.blazify.music.R
import com.blazify.music.constants.ThumbnailCornerRadius
import kotlinx.coroutines.delay
import kotlin.math.exp
import kotlin.random.Random

@Composable
fun PlayingIndicator(
    color: Color,
    modifier: Modifier = Modifier,
    bars: Int = 3,
    barWidth: Dp = 4.dp,
    cornerRadius: Dp = ThumbnailCornerRadius,
) {
    // The bars still jump to a new random height every 300 ms and ease into it, as they did
    // with an animation per bar; now one clock drives all of them and each height is worked
    // out while drawing. Three animations stepping on every frame for as long as a song
    // played, in every row showing it, kept memory churning on Home and in the lists.
    val seed = remember { Random.nextInt() }
    var elapsedMs by remember { mutableLongStateOf(-1L) }

    LaunchedEffect(Unit) {
        delay(300)
        val start = withFrameMillis { it }
        while (true) {
            withFrameMillis { elapsedMs = it - start }
        }
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Bottom,
        // On a layer of their own only these bars are drawn again each frame, not the whole
        // song row or tile around them.
        modifier = modifier.graphicsLayer(),
    ) {
        repeat(bars) { bar ->
            Canvas(
                modifier =
                Modifier
                    .fillMaxHeight()
                    .width(barWidth),
            ) {
                val level = barLevel(seed, bar, elapsedMs)
                drawRoundRect(
                    color = color,
                    topLeft = Offset(x = 0f, y = size.height * (1 - level)),
                    size = size.copy(height = level * size.height),
                    cornerRadius = CornerRadius(cornerRadius.toPx()),
                )
            }
        }
    }
}

/** How long one bar takes to reach its next height, and how far apart the bars start. */
private const val BAR_STEP_MS = 300L
private const val BAR_OFFSET_MS = 97L
private const val BAR_REST = 0.1f

/**
 * The height (0.1–1) of [bar] at [elapsedMs]: a new random height every [BAR_STEP_MS],
 * eased into the way a stiff spring settles. Nothing is allocated, so it can run every frame.
 */
private fun barLevel(
    seed: Int,
    bar: Int,
    elapsedMs: Long,
): Float {
    if (elapsedMs < 0) return BAR_REST
    val t = elapsedMs + bar * BAR_OFFSET_MS
    val step = t / BAR_STEP_MS
    val fraction = (t % BAR_STEP_MS).toFloat() / BAR_STEP_MS
    val from = if (step == 0L) BAR_REST else barTarget(seed, bar, step - 1)
    val to = barTarget(seed, bar, step)
    val x = fraction * 6f
    val eased = 1f - (1f + x) * exp(-x)
    return from + (to - from) * eased
}

private fun barTarget(
    seed: Int,
    bar: Int,
    step: Long,
): Float {
    var h = seed xor (bar * 0x45D9F3B) xor (step * 0x27D4EB2D).toInt()
    h = (h xor (h ushr 16)) * 0x45D9F3B
    h = (h xor (h ushr 16)) * 0x45D9F3B
    h = h xor (h ushr 16)
    return BAR_REST + (1f - BAR_REST) * ((h ushr 8) / 16_777_216f)
}

@Composable
fun PlayingIndicatorBox(
    modifier: Modifier = Modifier,
    isActive: Boolean,
    playWhenReady: Boolean,
    color: Color = Color.White,
) {
    AnimatedVisibility(
        visible = isActive,
        enter = fadeIn(tween(500)),
        exit = fadeOut(tween(500)),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier,
        ) {
            if (playWhenReady) {
                PlayingIndicator(
                    color = color,
                    modifier = Modifier.height(24.dp),
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.play),
                    contentDescription = null,
                    tint = color,
                )
            }
        }
    }
}
