/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped.pages

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.blazify.music.R
import com.blazify.music.db.entities.Artist
import com.blazify.music.ui.screens.wrapped.components.Glow

@Composable
fun WrappedTopArtistScreen(
    topArtist: Artist?,
    isVisible: Boolean,
) {
    HeroPage(
        title = stringResource(R.string.wrapped_top_artist_title),
        imageUrl = topArtist?.artist?.thumbnailUrl,
        circle = true,
        name = topArtist?.artist?.name ?: stringResource(R.string.wrapped_no_data),
        detail = null,
        minutesLine = stringResource(R.string.wrapped_top_artist_listening_time, (topArtist?.timeListened ?: 0) / 60000),
        imageDescription = stringResource(R.string.wrapped_top_artist_image_content_description),
        isVisible = isVisible,
        glow = Glow(0.5f, 0.4f),
    )
}
