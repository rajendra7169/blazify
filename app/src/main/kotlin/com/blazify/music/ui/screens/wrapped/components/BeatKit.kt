/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped.components

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.math.sin

/**
 * What the music is doing right now, for the pages to move with: [pulse] jumps to 1 on each kick
 * and falls away, [level] follows the loudness, and [seconds] is one clock for every page. All of
 * it is read only while drawing, so following the beat redraws a few layers and never rebuilds a page.
 */
@Stable
class BeatSignal {
    val pulse = mutableFloatStateOf(0f)
    val level = mutableFloatStateOf(0f)
    val seconds = mutableFloatStateOf(0f)
}

val LocalBeat = staticCompositionLocalOf { BeatSignal() }

/** Grows [amount] (0.04 = 4 %) on each kick. */
@Composable
fun Modifier.beatScale(amount: Float): Modifier {
    val beat = LocalBeat.current
    return graphicsLayer {
        val s = 1f + amount * beat.pulse.floatValue
        scaleX = s
        scaleY = s
    }
}

/** A small equalizer: four bars dancing to the loudness, jumping together on each kick. */
@Composable
fun BeatBars(modifier: Modifier = Modifier) {
    val beat = LocalBeat.current
    val palette = LocalWrappedPalette.current
    Canvas(modifier.size(width = 16.dp, height = 14.dp)) {
        val t = beat.seconds.floatValue
        val l = beat.level.floatValue
        val p = beat.pulse.floatValue
        val bar = size.width / 7f
        for (i in 0 until 4) {
            val wave = 0.5f + 0.5f * sin(t * (7f + i * 2.3f) + i * 1.9f)
            val v = (0.18f + 0.55f * l * (0.55f + 0.45f * wave) + 0.35f * p).coerceIn(0.15f, 1f)
            val bh = size.height * v
            drawRoundRect(
                color = palette.accent,
                topLeft = Offset(i * bar * 2f, size.height - bh),
                size = Size(bar, bh),
                cornerRadius = CornerRadius(bar / 2f),
            )
        }
    }
}

/**
 * True where motion costs more than it gives: phones Android calls low on memory, under 3 GB or
 * with four cores or fewer, battery saver, and animations turned off. Things then hold still.
 */
@Composable
fun rememberCalmMotion(): Boolean {
    val context = LocalContext.current
    return remember { calmMotion(context) }
}

fun calmMotion(context: Context): Boolean {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
    val mem = android.app.ActivityManager.MemoryInfo().also { am?.getMemoryInfo(it) }
    val power = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
    val animationsOff =
        android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    return am?.isLowRamDevice == true ||
        (mem.totalMem in 1 until 3L * 1024 * 1024 * 1024) ||
        Runtime.getRuntime().availableProcessors() <= 4 ||
        power?.isPowerSaveMode == true ||
        animationsOff
}
