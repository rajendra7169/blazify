/**
 * Blazify Project (C) 2026
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped.pages

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.blazify.music.R
import com.blazify.music.db.entities.Album

@Composable
fun WrappedTotalAlbumsScreen(
    uniqueAlbumCount: Int,
    isVisible: Boolean,
) {
    CountPage(
        title = stringResource(R.string.wrapped_total_albums_title),
        count = uniqueAlbumCount.toLong(),
        subtitle = stringResource(R.string.wrapped_total_albums_subtitle),
        isVisible = isVisible,
    )
}

@Composable
fun WrappedTopAlbumScreen(
    topAlbum: Album?,
    isVisible: Boolean,
) {
    HeroPage(
        title = stringResource(R.string.wrapped_top_album_title),
        imageUrl = topAlbum?.thumbnailUrl,
        circle = false,
        name = topAlbum?.title ?: stringResource(R.string.wrapped_no_data),
        detail = topAlbum?.artists?.joinToString { it.name },
        minutesLine = stringResource(R.string.wrapped_album_listening_time, (topAlbum?.timeListened ?: 0L) / 60000),
        imageDescription = stringResource(R.string.album_art_for, topAlbum?.title ?: ""),
        isVisible = isVisible,
    )
}

@Composable
fun WrappedTop5AlbumsScreen(
    topAlbums: List<Album>,
    isVisible: Boolean,
) {
    val minutes = stringResource(R.string.wrapped_album_listening_time_minutes)
    TopFivePage(
        title = stringResource(R.string.wrapped_top_5_albums_title),
        items = topAlbums,
        isVisible = isVisible,
        circle = false,
    ) { album ->
        Triple(album.thumbnailUrl, album.title, minutes.format((album.timeListened ?: 0L) / 60000))
    }
}
