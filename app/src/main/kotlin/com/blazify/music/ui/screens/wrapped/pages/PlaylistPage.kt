/**
 * Blazify Project (C) 2026
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped.pages

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blazify.music.R
import com.blazify.music.ui.component.BlazeLoader
import com.blazify.music.ui.screens.wrapped.LocalWrappedManager
import com.blazify.music.ui.screens.wrapped.PlaylistCreationState
import com.blazify.music.ui.screens.wrapped.WrappedConstants
import com.blazify.music.ui.screens.wrapped.components.LocalWrappedPalette
import com.blazify.music.ui.screens.wrapped.components.Reveal
import com.blazify.music.ui.screens.wrapped.components.WrappedColors
import com.blazify.music.ui.screens.wrapped.components.WrappedColumn
import com.blazify.music.ui.screens.wrapped.components.WrappedCover
import com.blazify.music.ui.screens.wrapped.components.WrappedHeadline
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The year's songs as a playlist, under a cover drawn for it. */
@Composable
fun PlaylistPage(isVisible: Boolean) {
    val manager = LocalWrappedManager.current
    val state by manager.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val year = WrappedConstants.year()
    val cover by produceState<ImageBitmap?>(null, year) {
        value = withContext(Dispatchers.Default) { WrappedCover.render(context, year, 720).asImageBitmap() }
    }
    val shown = rememberShown(isVisible)

    WrappedColumn {
        Reveal(shown, 100) { WrappedHeadline(stringResource(R.string.wrapped_playlist_ready)) }
        Spacer(Modifier.height(20.dp))
        Reveal(shown, 300) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(292.dp)) {
                cover?.let {
                    Image(
                        bitmap = it,
                        contentDescription = stringResource(R.string.album_cover_desc),
                        modifier =
                            Modifier
                                .size(248.dp)
                                .shadow(if (LocalWrappedPalette.current.dark) 0.dp else 18.dp, RoundedCornerShape(24.dp))
                                .border(1.dp, WrappedColors.Faint, RoundedCornerShape(24.dp))
                                .clip(RoundedCornerShape(24.dp)),
                    )
                }
            }
        }
        Reveal(shown, 550) {
            Text(
                text = stringResource(R.string.wrapped_playlist_title, year.toString()),
                color = WrappedColors.Text,
                fontSize = 24.sp,
                fontWeight = FontWeight.Black,
            )
        }
        Spacer(Modifier.height(32.dp))
        Reveal(shown, 800) {
            val creation = state.playlistCreationState
            AccentPill(
                text =
                    stringResource(
                        if (creation is PlaylistCreationState.Success) R.string.wrapped_playlist_saved else R.string.wrapped_create_playlist,
                    ),
                onClick = { if (creation == PlaylistCreationState.Idle) manager.createPlaylist() },
                content =
                    if (creation is PlaylistCreationState.Creating) {
                        { BlazeLoader(modifier = Modifier.size(24.dp), color = WrappedColors.OnAccent, strokeWidth = 2.dp) }
                    } else {
                        null
                    },
            )
        }
    }
}
