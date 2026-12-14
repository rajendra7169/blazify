/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.artist

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.blazify.innertube.models.SongItem
import com.blazify.music.R
import com.blazify.music.db.entities.Song
import com.blazify.music.ui.component.SongListItem
import com.blazify.music.ui.component.YouTubeListItem
import java.text.Normalizer

/** A song found by the artist page's search: one YouTube gave, or one in the library. */
sealed interface ArtistSearchHit {
    val id: String
    val title: String

    data class Online(val song: SongItem) : ArtistSearchHit {
        override val id get() = song.id
        override val title get() = song.title
    }

    data class Library(val song: Song) : ArtistSearchHit {
        override val id get() = song.id
        override val title get() = song.song.title
    }
}

private fun fold(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()

/**
 * Search inside the artist: a field over the page that filters the songs already on it, the
 * library's songs by them and, once it arrives, the artist's full song list.
 */
@Composable
fun ArtistSearchOverlay(
    artistName: String,
    candidates: List<ArtistSearchHit>,
    loading: Boolean,
    activeId: String?,
    isPlaying: Boolean,
    contentPadding: PaddingValues,
    onClose: () -> Unit,
    onPlay: (ArtistSearchHit, List<ArtistSearchHit>) -> Unit,
    onMenu: (ArtistSearchHit) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    BackHandler(onBack = onClose)
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    val folded = remember(candidates) { candidates.map { fold(it.title) } }
    val results by remember(candidates, folded) {
        derivedStateOf {
            val q = fold(query.trim())
            if (q.isEmpty()) candidates else candidates.filterIndexed { index, _ -> q in folded[index] }
        }
    }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .clickable(enabled = false) {},
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .height(ArtistBarHeight)
                    .padding(horizontal = 4.dp),
        ) {
            IconButton(onClick = onClose) {
                Icon(painterResource(R.drawable.arrow_back), contentDescription = stringResource(R.string.back))
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.artist_search_hint, artistName),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                )
            }
            if (loading) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
            }
            if (query.isNotEmpty()) {
                IconButton(onClick = { query = "" }) {
                    Icon(painterResource(R.drawable.close), contentDescription = stringResource(R.string.close))
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        if (results.isEmpty() && !loading) {
            Text(
                text = stringResource(R.string.no_results_found),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(24.dp),
            )
        }
        LazyColumn(
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxWidth().weight(1f),
        ) {
            items(results, key = { "hit_${it.id}" }, contentType = { it::class }) { hit ->
                val more: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
                    IconButton(onClick = { onMenu(hit) }) {
                        Icon(painterResource(R.drawable.more_vert), contentDescription = stringResource(R.string.more_options))
                    }
                }
                val click = Modifier.clickable {
                    focusManager.clearFocus()
                    onPlay(hit, results)
                }
                when (hit) {
                    is ArtistSearchHit.Online ->
                        YouTubeListItem(
                            item = hit.song,
                            isActive = hit.id == activeId,
                            isPlaying = isPlaying,
                            isSwipeable = false,
                            trailingContent = more,
                            modifier = click,
                        )
                    is ArtistSearchHit.Library ->
                        SongListItem(
                            song = hit.song,
                            showInLibraryIcon = true,
                            isActive = hit.id == activeId,
                            isPlaying = isPlaying,
                            isSwipeable = false,
                            trailingContent = more,
                            modifier = click,
                        )
                }
            }
        }
    }
}
