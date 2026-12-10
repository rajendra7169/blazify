/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.whatsnew.demos

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.blazify.music.R
import kotlinx.coroutines.launch

/**
 * Two real Android Auto screens side by side: For you and Playlists. They rise in one after
 * the other each time the card comes into view, then hold still, so an idle card draws nothing.
 * The pictures carry their own rounded corners and are decoded off the main thread.
 */
@Composable
internal fun CarScreensDemo(
    playing: Boolean,
    modifier: Modifier = Modifier,
) {
    val still = rememberReduceMotion()
    val first = remember { Animatable(1f) }
    val second = remember { Animatable(1f) }
    LaunchedEffect(playing, still) {
        if (!playing || still) {
            first.snapTo(1f)
            second.snapTo(1f)
            return@LaunchedEffect
        }
        first.snapTo(0f)
        second.snapTo(0f)
        launch { first.animateTo(1f, tween(durationMillis = 650, easing = FastOutSlowInEasing)) }
        second.animateTo(1f, tween(durationMillis = 650, delayMillis = 220, easing = FastOutSlowInEasing))
    }
    val rise = with(LocalDensity.current) { 14.dp.toPx() }
    Box(modifier, contentAlignment = Alignment.Center) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp),
        ) {
            CarScreen(R.drawable.whats_new_car_home, { first.value }, rise, Modifier.weight(1f))
            CarScreen(R.drawable.whats_new_car_playlists, { second.value }, rise, Modifier.weight(1f))
        }
    }
}

@Composable
private fun CarScreen(
    @DrawableRes picture: Int,
    shown: () -> Float,
    rise: Float,
    modifier: Modifier,
) {
    AsyncImage(
        model = picture,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier =
            modifier
                .aspectRatio(CAR_SCREEN_RATIO)
                // Read in the draw phase only: the entrance moves the picture without recomposing.
                .graphicsLayer {
                    val k = shown()
                    alpha = k
                    translationY = (1f - k) * rise
                },
    )
}

private const val CAR_SCREEN_RATIO = 960f / 450f
