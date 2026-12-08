/**
 * Blazify Project (C) 2026
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped.pages

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.blazify.music.R
import com.blazify.music.db.entities.Artist

@Composable
fun WrappedTop5ArtistsScreen(
    topArtists: List<Artist>,
    isVisible: Boolean,
) {
    val minutes = stringResource(R.string.wrapped_artist_listening_time)
    TopFivePage(
        title = stringResource(R.string.wrapped_top_5_artists_title),
        items = topArtists,
        isVisible = isVisible,
        circle = true,
    ) { artist ->
        Triple(artist.artist.thumbnailUrl, artist.artist.name, minutes.format((artist.timeListened ?: 0) / 60000))
    }
}
