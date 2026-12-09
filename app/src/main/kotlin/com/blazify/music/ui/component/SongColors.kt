/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.palette.graphics.Palette
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import com.blazify.music.LocalPlayerConnection
import com.blazify.music.ui.theme.PlayerColorExtractor
import com.blazify.music.utils.loadedBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The colours of the song that is playing, as Home wears them: the greeting card, the song
 * recognition button and the Wrapped card's Open button. [start] is the artwork's colour,
 * [end] the same a little darker, [ink] the text or icon colour that reads on both.
 * With nothing playing it is the theme's primary.
 */
@Immutable
data class SongColors(
    val start: Color,
    val end: Color,
    val ink: Color,
)

/**
 * Reads the playing song's colours from its artwork, the way the mini player and the full
 * player do. Only the artwork's colour is borrowed, not the player's whole gradient: that one
 * runs down to black to melt into a full screen, and on a card its dark end melted into the
 * page instead.
 */
@Composable
fun rememberSongColors(isDark: Boolean): SongColors {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current
    val mediaMetadata = playerConnection?.mediaMetadata?.collectAsState()?.value
    var artColors by remember { mutableStateOf<List<Color>>(emptyList()) }
    LaunchedEffect(mediaMetadata?.id) {
        val url = mediaMetadata?.thumbnailUrl
        if (url == null) {
            artColors = emptyList()
            return@LaunchedEffect
        }
        artColors =
            withContext(Dispatchers.IO) {
                val request =
                    ImageRequest.Builder(context)
                        .data(url)
                        .size(100, 100)
                        .allowHardware(false)
                        .build()
                val bitmap = runCatching { context.imageLoader.execute(request) }.getOrNull().loadedBitmap()
                    ?: return@withContext emptyList()
                val palette =
                    withContext(Dispatchers.Default) {
                        Palette.from(bitmap).maximumColorCount(8).resizeBitmapArea(100 * 100).generate()
                    }
                PlayerColorExtractor.extractGradientColors(palette = palette, fallbackColor = 0xFF000000.toInt())
            }
    }
    val start = artColors.firstOrNull() ?: MaterialTheme.colorScheme.primary
    val end = lerp(start, Color.Black, if (isDark) 0.30f else 0.20f)
    val ink = if (start.luminance() > 0.6f) Color.Black else Color.White
    return SongColors(start, end, ink)
}

/** The same colours, easing from one song's to the next's over half a second. */
@Composable
fun animated(colors: SongColors): SongColors {
    val start by animateColorAsState(colors.start, tween(500), label = "songStart")
    val end by animateColorAsState(colors.end, tween(500), label = "songEnd")
    val ink by animateColorAsState(colors.ink, tween(500), label = "songInk")
    return SongColors(start, end, ink)
}

/** A button filled with the song's colours and glowing in them, like the song recognition button. */
fun Modifier.songFill(
    colors: SongColors,
    shape: Shape,
): Modifier =
    this
        .shadow(6.dp, shape, ambientColor = colors.start, spotColor = colors.start)
        .clip(shape)
        .background(Brush.linearGradient(listOf(colors.start, colors.end)))
