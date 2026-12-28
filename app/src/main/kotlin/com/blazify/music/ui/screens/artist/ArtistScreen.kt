/**
 * Blazify Project (C) 2026
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.artist

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.exoplayer.offline.Download
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.blazify.innertube.YouTube
import com.blazify.innertube.models.AlbumItem
import com.blazify.innertube.models.ArtistItem
import com.blazify.innertube.models.EpisodeItem
import com.blazify.innertube.models.PlaylistItem
import com.blazify.innertube.models.PodcastItem
import com.blazify.innertube.models.SongItem
import com.blazify.innertube.models.WatchEndpoint
import com.blazify.innertube.models.YTItem
import com.blazify.innertube.pages.ArtistSection
import com.blazify.music.LocalDatabase
import com.blazify.music.LocalDownloadUtil
import com.blazify.music.LocalListenTogetherManager
import com.blazify.music.LocalPlayerAwareWindowInsets
import com.blazify.music.LocalPlayerConnection
import com.blazify.music.R
import com.blazify.music.constants.HideExplicitKey
import com.blazify.music.constants.ShowArtistDescriptionKey
import com.blazify.music.constants.ShowArtistSubscriberCountKey
import com.blazify.music.constants.ShowMonthlyListenersKey
import com.blazify.music.db.entities.Album
import com.blazify.music.db.entities.Song
import com.blazify.music.db.entities.SpeedDialItem
import com.blazify.music.extensions.isInternetConnected
import com.blazify.music.extensions.toMediaItem
import com.blazify.music.models.toMediaMetadata
import com.blazify.music.playback.downloadAll
import com.blazify.music.playback.queues.ListQueue
import com.blazify.music.playback.queues.LocalAlbumRadio
import com.blazify.music.playback.queues.YouTubeQueue
import com.blazify.music.ui.component.AlbumGridItem
import com.blazify.music.ui.component.BlazeSnackbarHost
import com.blazify.music.ui.component.HideOnScrollFAB
import com.blazify.music.ui.component.LocalMenuState
import com.blazify.music.ui.component.Material3MenuGroup
import com.blazify.music.ui.component.Material3MenuItemData
import com.blazify.music.ui.component.NavigationTitle
import com.blazify.music.ui.component.SongListItem
import com.blazify.music.ui.component.YouTubeGridItem
import com.blazify.music.ui.component.YouTubeListItem
import com.blazify.music.ui.component.shimmer.ButtonPlaceholder
import com.blazify.music.ui.component.shimmer.ListItemPlaceHolder
import com.blazify.music.ui.component.shimmer.ShimmerHost
import com.blazify.music.ui.component.shimmer.TextPlaceholder
import com.blazify.music.ui.menu.AddToPlaylistDialog
import com.blazify.music.ui.menu.AlbumMenu
import com.blazify.music.ui.menu.SongMenu
import com.blazify.music.ui.menu.YouTubeAlbumMenu
import com.blazify.music.ui.menu.YouTubeArtistMenu
import com.blazify.music.ui.menu.YouTubePlaylistMenu
import com.blazify.music.ui.menu.YouTubeSongMenu
import com.blazify.music.ui.utils.backToMain
import com.blazify.music.ui.utils.fadingEdge
import com.blazify.music.ui.utils.resize
import com.blazify.music.utils.rememberPreference
import com.blazify.music.utils.reportException
import com.blazify.music.viewmodels.ArtistViewModel
import com.blazify.music.viewmodels.YouAndArtist
import com.valentinilk.shimmer.shimmer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.blazify.music.ui.component.Icon as ItemIcon

/** The widest the page's column grows on tablets and in landscape; beyond it, the page is centred. */
private val ArtistContentMaxWidth = 720.dp

/** What a section of the YouTube artist page holds, read from its items rather than its (translated) title. */
private enum class SectionKind { SONGS, ALBUMS, VIDEOS, PLAYLISTS, SIMILAR, OTHER }

private fun kindOf(section: ArtistSection): SectionKind {
    val items = section.items
    val first = items.firstOrNull()
    return when {
        first is SongItem && first.album != null -> SectionKind.SONGS
        items.isNotEmpty() && items.all { it is AlbumItem } -> SectionKind.ALBUMS
        items.isNotEmpty() && items.all { it is SongItem } -> SectionKind.VIDEOS
        items.isNotEmpty() && items.all { it is PlaylistItem } -> SectionKind.PLAYLISTS
        items.isNotEmpty() && items.all { it is ArtistItem } -> SectionKind.SIMILAR
        else -> SectionKind.OTHER
    }
}

/** One row of the page. Built once per change of data, so the list knows every position up front. */
private sealed interface PageRow {
    val key: String

    data object Header : PageRow { override val key = "header" }
    data object LoadFailed : PageRow { override val key = "load_failed" }
    data object Shimmer : PageRow { override val key = "shimmer" }
    data object You : PageRow { override val key = "you" }
    data class Latest(val album: AlbumItem) : PageRow { override val key = "latest_release" }
    data object Chips : PageRow { override val key = "chips" }
    data class SongsTitle(val section: ArtistSection, val index: Int) : PageRow { override val key = "songs_title_$index" }
    data class TopSong(val song: SongItem, val rank: Int, val section: Int) : PageRow { override val key = "song_${section}_${song.id}" }
    data class Discography(val sections: List<ArtistSection>) : PageRow { override val key = "discography" }
    data class Videos(val section: ArtistSection, val index: Int) : PageRow { override val key = "videos_$index" }
    data class Similar(val section: ArtistSection, val index: Int) : PageRow { override val key = "similar_$index" }
    data class Shelf(val section: ArtistSection, val index: Int) : PageRow { override val key = "shelf_$index" }
    data object About : PageRow { override val key = "about" }
    data object Links : PageRow { override val key = "links" }
    data object LocalSongsTitle : PageRow { override val key = "local_songs_title" }
    data class LocalSong(val song: Song, val index: Int) : PageRow { override val key = "local_song_${song.id}_$index" }
    data object LocalAlbumsTitle : PageRow { override val key = "local_albums_title" }
    data object LocalAlbums : PageRow { override val key = "local_albums_list" }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ArtistScreen(
    navController: NavController,
    viewModel: ArtistViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val downloadUtil = LocalDownloadUtil.current
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val playerConnection = LocalPlayerConnection.current ?: return
    val listenTogetherManager = LocalListenTogetherManager.current
    val isGuest = listenTogetherManager?.isInRoom == true && !listenTogetherManager.isHost
    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsStateWithLifecycle()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsStateWithLifecycle()
    val artistPage = viewModel.artistPage
    val libraryArtist by viewModel.libraryArtist.collectAsStateWithLifecycle()
    val librarySongs by viewModel.librarySongs.collectAsStateWithLifecycle()
    val libraryAlbums by viewModel.libraryAlbums.collectAsStateWithLifecycle()
    val youState by viewModel.youAndArtist.collectAsStateWithLifecycle()
    val youAndArtist = youState.you
    val followedSimilar by viewModel.followedSimilar.collectAsStateWithLifecycle()
    val isChannelSubscribed by viewModel.isChannelSubscribed.collectAsStateWithLifecycle()
    val isPinned by database.speedDialDao.isPinned(viewModel.artistId).collectAsStateWithLifecycle(initialValue = false)
    val hideExplicit by rememberPreference(key = HideExplicitKey, defaultValue = false)
    val showArtistDescription by rememberPreference(key = ShowArtistDescriptionKey, defaultValue = true)
    val showArtistSubscriberCount by rememberPreference(key = ShowArtistSubscriberCountKey, defaultValue = true)
    val showMonthlyListeners by rememberPreference(key = ShowMonthlyListenersKey, defaultValue = true)

    val lazyListState = rememberLazyListState()
    val chipRowState = rememberLazyListState()
    val pinnedChipRowState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showLocal by rememberSaveable { mutableStateOf(false) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var showAboutSheet by rememberSaveable { mutableStateOf(false) }
    var showAddToPlaylist by rememberSaveable { mutableStateOf(false) }
    var discographyTab by rememberSaveable { mutableIntStateOf(0) }
    var sharing by remember { mutableStateOf(false) }
    val density = LocalDensity.current

    LaunchedEffect(libraryArtist) {
        // always show local page for local artists. Show local page remote artist when offline
        showLocal = libraryArtist?.artist?.isLocal == true
    }

    val artistName = artistPage?.artist?.title ?: libraryArtist?.artist?.name.orEmpty()
    val thumbnail = artistPage?.artist?.thumbnail ?: libraryArtist?.artist?.thumbnailUrl
    val isLocalArtist = libraryArtist?.artist?.isLocal == true
    val artistLink = if (isLocalArtist) null else artistPage?.artist?.shareLink ?: "https://music.youtube.com/channel/${viewModel.artistId}"

    // Their newest single or album: YouTube lists newest first, so the first of the latest year.
    val latestRelease =
        remember(artistPage) {
            artistPage?.sections
                ?.flatMap { it.items }
                ?.filterIsInstance<AlbumItem>()
                ?.filter { it.year != null }
                ?.maxByOrNull { it.year!! }
        }
    val distinctSections =
        remember(artistPage?.sections) {
            artistPage?.sections?.map { section -> section.copy(items = section.items.distinctBy { it.id }) }.orEmpty()
        }
    val songSection = remember(distinctSections) { distinctSections.firstOrNull { kindOf(it) == SectionKind.SONGS } }
    val topSongs = remember(songSection) { songSection?.items?.filterIsInstance<SongItem>().orEmpty() }
    val filteredLibrarySongs = remember(librarySongs, hideExplicit) { if (hideExplicit) librarySongs.filter { !it.song.explicit } else librarySongs }
    val filteredLibraryAlbums = remember(libraryAlbums, hideExplicit) { if (hideExplicit) libraryAlbums.filter { !it.album.explicit } else libraryAlbums }

    // About: the description with its links, split from the "From Wikipedia" credit YouTube appends.
    val linkColor = MaterialTheme.colorScheme.primary
    val aboutText =
        remember(artistPage?.description, artistPage?.descriptionRuns, linkColor) {
            val runs = artistPage?.descriptionRuns
            if (!runs.isNullOrEmpty()) {
                buildAnnotatedString {
                    runs.forEach { run ->
                        val url = run.navigationEndpoint?.urlEndpoint?.url
                        if (url != null) {
                            withLink(LinkAnnotation.Url(url, TextLinkStyles(SpanStyle(color = linkColor)))) { append(run.text) }
                        } else {
                            append(run.text)
                        }
                    }
                }
            } else {
                AnnotatedString(artistPage?.description.orEmpty())
            }
        }
    val (aboutBody, aboutCredit) = remember(aboutText) { splitAttribution(aboutText) }
    val subscribers = artistPage?.subscriberCountText?.takeIf { showArtistSubscriberCount && it.isNotBlank() }
    val monthly = artistPage?.monthlyListenerCount?.takeIf { showMonthlyListeners && it.isNotBlank() }
    val showDescription = showArtistDescription && aboutBody.text.isNotBlank()
    val aboutVisible = !showLocal && artistPage != null && (showDescription || subscribers != null || monthly != null)

    // Every row of the page, in order.
    val rows: List<PageRow> =
        remember(
            artistPage, showLocal, viewModel.loadFailed, distinctSections, youState.loaded, youAndArtist != null, latestRelease,
            aboutVisible, filteredLibrarySongs, filteredLibraryAlbums,
        ) {
            buildList {
                if (artistPage == null && !showLocal) {
                    add(if (viewModel.loadFailed) PageRow.LoadFailed else PageRow.Shimmer)
                    return@buildList
                }
                add(PageRow.Header)
                // The rest waits the moment it takes to read your history, so the card does not
                // arrive afterwards and push everything under it down.
                if (!youState.loaded) return@buildList
                if (youAndArtist != null) add(PageRow.You)
                if (showLocal) {
                    if (filteredLibrarySongs.isNotEmpty()) {
                        add(PageRow.LocalSongsTitle)
                        filteredLibrarySongs.forEachIndexed { index, song -> add(PageRow.LocalSong(song, index)) }
                    }
                    if (filteredLibraryAlbums.isNotEmpty()) {
                        add(PageRow.LocalAlbumsTitle)
                        add(PageRow.LocalAlbums)
                    }
                    return@buildList
                }
                latestRelease?.let { add(PageRow.Latest(it)) }
                add(PageRow.Chips)
                val albumSections = distinctSections.filter { kindOf(it) == SectionKind.ALBUMS }.take(2)
                distinctSections.forEachIndexed { index, section ->
                    if (section.items.isEmpty()) return@forEachIndexed
                    when (kindOf(section)) {
                        SectionKind.SONGS -> {
                            add(PageRow.SongsTitle(section, index))
                            section.items.filterIsInstance<SongItem>().forEachIndexed { rank, song ->
                                add(PageRow.TopSong(song, rank + 1, index))
                            }
                        }
                        SectionKind.ALBUMS ->
                            if (section === albumSections.firstOrNull()) {
                                add(PageRow.Discography(albumSections))
                            } else if (section !in albumSections) {
                                add(PageRow.Shelf(section, index))
                            }
                        SectionKind.VIDEOS -> add(PageRow.Videos(section, index))
                        SectionKind.SIMILAR -> add(PageRow.Similar(section, index))
                        SectionKind.PLAYLISTS, SectionKind.OTHER -> add(PageRow.Shelf(section, index))
                    }
                }
                if (aboutVisible) add(PageRow.About)
                add(PageRow.Links)
            }
        }

    // The chips, one for each part the page actually has, and the row each one jumps to.
    val chipLabels =
        mapOf(
            "songs" to stringResource(R.string.songs),
            "discography" to stringResource(R.string.artist_discography),
            "videos" to stringResource(R.string.artist_videos),
            "playlists" to stringResource(R.string.playlists),
            "similar" to stringResource(R.string.artist_similar),
            "about" to stringResource(R.string.about_artist),
        )
    val anchors: List<Pair<ArtistChip, Int>> =
        remember(rows, chipLabels) {
            fun firstIndex(predicate: (PageRow) -> Boolean) = rows.indexOfFirst(predicate)
            listOf(
                "songs" to firstIndex { it is PageRow.SongsTitle },
                "discography" to firstIndex { it is PageRow.Discography },
                "videos" to firstIndex { it is PageRow.Videos },
                "playlists" to firstIndex { it is PageRow.Shelf && kindOf(it.section) == SectionKind.PLAYLISTS },
                "similar" to firstIndex { it is PageRow.Similar },
                "about" to firstIndex { it is PageRow.About },
            ).filter { it.second >= 0 }
                .sortedBy { it.second }
                .map { (id, index) -> ArtistChip(id, chipLabels.getValue(id)) to index }
        }
    val chips = remember(anchors) { anchors.map { it.first } }
    val showChips = chips.size >= 2

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val horizontalInsets = LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal)
        val insetPadding = horizontalInsets.asPaddingValues()
        val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
        val columnWidth =
            minOf(
                maxWidth - insetPadding.calculateStartPadding(layoutDirection) - insetPadding.calculateEndPadding(layoutDirection),
                ArtistContentMaxWidth,
            )
        // A square photo on a phone held upright, as before; in landscape and on wide windows
        // it is cut shorter so it never fills the whole screen.
        val heroHeight: Dp = minOf(columnWidth, maxHeight * 0.62f)
        val heroFade: Dp = minOf(200.dp, heroHeight * 0.56f)
        val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val hasHero = thumbnail != null
        val nameTop: Dp = if (hasHero) heroHeight - 96.dp else statusTop + ArtistBarHeight + 8.dp
        val bottomPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
        val pinnedHeight = statusTop + ArtistBarHeight + if (showChips) ArtistChipRowHeight else 0.dp
        val pinnedPx = with(density) { pinnedHeight.roundToPx() }
        val collapseAtPx = with(density) { (nameTop - statusTop - ArtistBarHeight + 40.dp).toPx() }.coerceAtLeast(1f)
        val hasHeader = rows.firstOrNull() == PageRow.Header

        // Read from the scroll position only through derived state, so a frame of scrolling
        // recomposes nothing unless the bar actually changes.
        val collapsedState = remember(collapseAtPx, hasHeader) {
            derivedStateOf {
                hasHeader && (lazyListState.firstVisibleItemIndex > 0 || lazyListState.firstVisibleItemScrollOffset > collapseAtPx)
            }
        }
        val collapsed by collapsedState
        val activeChipState = remember(anchors, pinnedPx) {
            derivedStateOf {
                if (anchors.isEmpty()) return@derivedStateOf null
                val visible = lazyListState.layoutInfo.visibleItemsInfo
                if (!lazyListState.canScrollForward && visible.isNotEmpty()) {
                    val last = visible.last().index
                    anchors.lastOrNull { it.second <= last }?.first?.id
                } else {
                    val line = visible.firstOrNull { it.offset + it.size > pinnedPx }?.index ?: lazyListState.firstVisibleItemIndex
                    (anchors.lastOrNull { it.second <= line } ?: anchors.first()).first.id
                }
            }
        }
        val activeChip by activeChipState
        val onChipClick: (ArtistChip) -> Unit = { chip ->
            anchors.firstOrNull { it.first.id == chip.id }?.second?.let { index ->
                coroutineScope.launch { runCatching { lazyListState.animateScrollToItem(index, -pinnedPx) } }
            }
        }

        // Playing.
        val playAll: () -> Unit = playAll@{
            if (isGuest) return@playAll
            if (showLocal) {
                if (librarySongs.isNotEmpty()) {
                    playerConnection.playQueue(ListQueue(title = artistName, items = librarySongs.map { it.toMediaItem() }))
                }
                return@playAll
            }
            val page = artistPage ?: return@playAll
            val moreEndpoint = songSection?.moreEndpoint
            if (moreEndpoint != null) {
                coroutineScope.launch(Dispatchers.IO) {
                    val result = YouTube.artistItems(moreEndpoint).getOrNull()
                    withContext(Dispatchers.Main) {
                        val songs =
                            result?.items?.filterIsInstance<SongItem>()?.takeIf { it.isNotEmpty() } ?: topSongs
                        if (songs.isNotEmpty()) {
                            playerConnection.playQueue(ListQueue(title = page.artist.title, items = songs.map { it.toMediaItem() }))
                        }
                    }
                }
            } else if (topSongs.isNotEmpty()) {
                playerConnection.playQueue(ListQueue(title = page.artist.title, items = topSongs.map { it.toMediaItem() }))
            } else {
                page.artist.shuffleEndpoint?.let { shuffleEndpoint ->
                    // The shuffle list without its shuffle, so it plays in order.
                    val endpoint =
                        if (shuffleEndpoint.playlistId != null) WatchEndpoint(playlistId = shuffleEndpoint.playlistId, params = null, videoId = null) else shuffleEndpoint
                    playerConnection.playQueue(YouTubeQueue(endpoint))
                }
            }
        }
        val canPlayAll =
            !isGuest && (
                (showLocal && librarySongs.isNotEmpty()) ||
                    (!showLocal && (topSongs.isNotEmpty() || artistPage?.artist?.shuffleEndpoint != null))
            )
        val onShuffle: (() -> Unit)? =
            if (!showLocal && !isGuest) artistPage?.artist?.shuffleEndpoint?.let { endpoint -> { playerConnection.playQueue(YouTubeQueue(endpoint)) } } else null
        val onRadio: (() -> Unit)? =
            if (!showLocal && !isGuest) artistPage?.artist?.radioEndpoint?.let { endpoint -> { playerConnection.playQueue(YouTubeQueue(endpoint)) } } else null
        val playFavourites: () -> Unit = {
            coroutineScope.launch {
                val songs = viewModel.favouriteSongs()
                if (songs.isNotEmpty()) {
                    playerConnection.playQueue(ListQueue(title = artistName, items = songs.map { it.toMediaItem() }))
                }
            }
        }
        val playAlbum: (AlbumItem) -> Unit = { album ->
            coroutineScope.launch(Dispatchers.IO) {
                try {
                    var albumWithSongs = database.albumWithSongs(album.id).first()
                    if (albumWithSongs?.songs.isNullOrEmpty()) {
                        YouTube.album(album.id).onSuccess { albumPage ->
                            database.transaction { insert(albumPage) }
                            albumWithSongs = database.albumWithSongs(album.id).first()
                        }.onFailure { reportException(it) }
                    }
                    albumWithSongs?.takeIf { it.songs.isNotEmpty() }?.let {
                        withContext(Dispatchers.Main) { playerConnection.playQueue(LocalAlbumRadio(it)) }
                    }
                } catch (e: Exception) {
                    reportException(e)
                }
            }
        }

        // Sharing and links.
        val shareCard: () -> Unit = {
            if (!sharing && artistName.isNotEmpty()) {
                sharing = true
                Toast.makeText(context, R.string.artist_share_making, Toast.LENGTH_SHORT).show()
                coroutineScope.launch {
                    try {
                        ArtistShareCard.share(context, artistName, thumbnail?.resize(1080, 1080), artistLink, youAndArtist)
                    } catch (e: Exception) {
                        reportException(e)
                        Toast.makeText(context, context.getString(R.string.failed_to_create_image, e.message.orEmpty()), Toast.LENGTH_SHORT).show()
                    } finally {
                        sharing = false
                    }
                }
            }
        }
        val copyLink: () -> Unit = {
            artistLink?.let { link ->
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Artist Link", link))
                Toast.makeText(context, R.string.link_copied, Toast.LENGTH_SHORT).show()
            }
        }
        val openUrl: (String) -> Unit = { url ->
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
            } catch (_: ActivityNotFoundException) {
                copyLink()
            }
        }

        val openYTItem: (YTItem) -> Unit = { item ->
            when (item) {
                is SongItem, is EpisodeItem ->
                    if (!isGuest) {
                        playerConnection.playQueue(
                            YouTubeQueue(
                                WatchEndpoint(videoId = item.id),
                                if (item is SongItem) item.toMediaMetadata() else (item as EpisodeItem).toMediaMetadata(),
                            ),
                        )
                    }
                is AlbumItem -> navController.navigate("album/${item.id}")
                is ArtistItem -> navController.navigate("artist/${item.id}")
                is PlaylistItem -> navController.navigate("online_playlist/${item.id}")
                is PodcastItem -> navController.navigate("online_podcast/${item.id}")
            }
        }
        val showYTItemMenu: (YTItem) -> Unit = { item ->
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            menuState.show {
                when (item) {
                    is SongItem -> YouTubeSongMenu(song = item, onDismiss = menuState::dismiss)
                    is AlbumItem -> YouTubeAlbumMenu(albumItem = item, onDismiss = menuState::dismiss)
                    is ArtistItem -> YouTubeArtistMenu(artist = item, onDismiss = menuState::dismiss)
                    is PlaylistItem -> YouTubePlaylistMenu(playlist = item, coroutineScope = coroutineScope, onDismiss = menuState::dismiss)
                    is PodcastItem -> YouTubePlaylistMenu(playlist = item.asPlaylistItem(), coroutineScope = coroutineScope, onDismiss = menuState::dismiss)
                    is EpisodeItem -> YouTubeSongMenu(song = item.asSongItem(), onDismiss = menuState::dismiss)
                }
            }
        }
        val seeAll: (ArtistSection) -> (() -> Unit)? = { section ->
            section.moreEndpoint?.let { endpoint ->
                { navController.navigate("artist/${viewModel.artistId}/items?browseId=${endpoint.browseId}?params=${endpoint.params}") }
            }
        }

        val showPageMenu: () -> Unit = {
            menuState.show {
                ArtistPageMenu(
                    topSongs = if (showLocal) librarySongs.map { it.toMediaMetadata() } else topSongs.map { it.toMediaMetadata() },
                    canDownload = !showLocal,
                    isGuest = isGuest,
                    isPinned = isPinned,
                    canPin = !isLocalArtist && artistName.isNotEmpty(),
                    link = artistLink,
                    onDownload = { songs ->
                        coroutineScope.launch {
                            val downloads = downloadUtil.downloads.value
                            val missing = songs.count { downloads[it.id]?.state != Download.STATE_COMPLETED }
                            if (missing == 0) {
                                Toast.makeText(context, R.string.artist_top_already_saved, Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(
                                    context,
                                    context.resources.getQuantityString(R.plurals.artist_downloading_songs, missing, missing),
                                    Toast.LENGTH_SHORT,
                                ).show()
                                withContext(Dispatchers.IO) {
                                    try {
                                        downloadAll(context, database, songs, downloads)
                                    } catch (e: Exception) {
                                        reportException(e)
                                    }
                                }
                            }
                        }
                    },
                    onAddToPlaylist = { showAddToPlaylist = true },
                    onShareCard = shareCard,
                    onCopyLink = copyLink,
                    onOpen = { artistLink?.let(openUrl) },
                    onTogglePin = {
                        coroutineScope.launch(Dispatchers.IO) {
                            try {
                                if (isPinned) {
                                    database.speedDialDao.delete(viewModel.artistId)
                                } else {
                                    database.speedDialDao.insert(
                                        SpeedDialItem.fromYTItem(
                                            artistPage?.artist
                                                ?: ArtistItem(
                                                    id = viewModel.artistId,
                                                    title = artistName,
                                                    thumbnail = thumbnail,
                                                    shuffleEndpoint = null,
                                                    radioEndpoint = null,
                                                ),
                                        ),
                                    )
                                }
                            } catch (e: Exception) {
                                reportException(e)
                            }
                        }
                    },
                    onDismiss = menuState::dismiss,
                )
            }
        }

        Box(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(horizontalInsets),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(Modifier.widthIn(max = ArtistContentMaxWidth).fillMaxSize()) {
                LazyColumn(
                    state = lazyListState,
                    contentPadding = PaddingValues(bottom = bottomPadding),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(
                        items = rows,
                        key = { it.key },
                        contentType = { it::class },
                    ) { row ->
                        when (row) {
                            PageRow.LoadFailed ->
                                Column(
                                    modifier = Modifier.fillParentMaxSize().padding(32.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text(
                                        text = stringResource(if (context.isInternetConnected()) R.string.error_unknown else R.string.error_no_internet),
                                        style = MaterialTheme.typography.bodyLarge,
                                        textAlign = TextAlign.Center,
                                    )
                                    Spacer(Modifier.height(16.dp))
                                    TextButton(onClick = { viewModel.fetchArtistsFromYTM() }) {
                                        Text(stringResource(R.string.retry))
                                    }
                                }

                            PageRow.Shimmer -> ArtistShimmer(heroHeight = heroHeight, heroFade = heroFade, nameTop = nameTop)

                            PageRow.Header ->
                                ArtistHeader(
                                    name = artistName,
                                    thumbnail = thumbnail,
                                    heroHeight = heroHeight,
                                    heroFade = heroFade,
                                    nameTop = nameTop,
                                    following = isChannelSubscribed,
                                    onFollow = viewModel::toggleChannelSubscription,
                                    subscribers = if (showLocal) null else subscribers,
                                    monthly = if (showLocal) null else monthly,
                                    onPlay = if (canPlayAll) playAll else null,
                                    onShuffle = onShuffle,
                                    onRadio = onRadio,
                                )

                            PageRow.You ->
                                youAndArtist?.let { you ->
                                    YouAndArtistCard(
                                        artistName = artistName,
                                        you = you,
                                        onPlayFavourites = if (isGuest) null else playFavourites,
                                        modifier = Modifier.padding(horizontal = 16.dp).padding(top = 16.dp),
                                    )
                                }

                            is PageRow.Latest ->
                                LatestReleaseCard(
                                    release = row.album,
                                    onClick = { navController.navigate("album/${row.album.id}") },
                                    onPlay = if (isGuest) null else { { playAlbum(row.album) } },
                                    modifier = Modifier.padding(horizontal = 16.dp).padding(top = 16.dp),
                                )

                            PageRow.Chips ->
                                if (showChips) {
                                    ArtistSectionChips(
                                        chips = chips,
                                        selected = if (collapsed) activeChip else chips.firstOrNull()?.id,
                                        onClick = onChipClick,
                                        state = chipRowState,
                                        modifier = Modifier.padding(top = 10.dp),
                                    )
                                } else {
                                    Spacer(Modifier.height(8.dp))
                                }

                            is PageRow.SongsTitle ->
                                NavigationTitle(
                                    title = row.section.title,
                                    onClick = seeAll(row.section),
                                    onPlayAllClick = if (canPlayAll) playAll else null,
                                )

                            is PageRow.TopSong -> {
                                val song = row.song
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .combinedClickable(
                                                onClick = {
                                                    if (!isGuest) {
                                                        if (song.id == mediaMetadata?.id) {
                                                            playerConnection.togglePlayPause()
                                                        } else {
                                                            playerConnection.playQueue(YouTubeQueue(WatchEndpoint(videoId = song.id), song.toMediaMetadata()))
                                                        }
                                                    }
                                                },
                                                onLongClick = { showYTItemMenu(song) },
                                            ),
                                ) {
                                    Text(
                                        text = row.rank.toString(),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        modifier = Modifier.padding(start = 8.dp).width(24.dp),
                                    )
                                    YouTubeListItem(
                                        item = song,
                                        isActive = song.id == mediaMetadata?.id,
                                        isPlaying = isPlaying,
                                        badges = { TopSongBadges(song) },
                                        trailingContent = {
                                            androidx.compose.material3.IconButton(onClick = { showYTItemMenu(song) }) {
                                                Icon(painterResource(R.drawable.more_vert), contentDescription = stringResource(R.string.more_options))
                                            }
                                        },
                                    )
                                }
                            }

                            is PageRow.Discography -> {
                                val sections = row.sections
                                val selected = discographyTab.coerceIn(0, sections.lastIndex)
                                val section = sections[selected]
                                Column {
                                    NavigationTitle(
                                        title = stringResource(R.string.artist_discography),
                                        onClick = seeAll(section),
                                    )
                                    if (sections.size > 1) {
                                        DiscographySwitch(
                                            labels = sections.map { "${it.title} · ${it.items.size}" },
                                            selected = selected,
                                            onSelect = { discographyTab = it },
                                            modifier = Modifier.padding(bottom = 8.dp),
                                        )
                                    }
                                    ItemShelf(
                                        key = "disco_$selected",
                                        items = section.items,
                                        thumbnailRatio = 1f,
                                        mediaId = mediaMetadata?.id,
                                        albumId = mediaMetadata?.album?.id,
                                        isPlaying = isPlaying,
                                        onClick = openYTItem,
                                        onLongClick = showYTItemMenu,
                                    )
                                }
                            }

                            is PageRow.Videos ->
                                Column {
                                    NavigationTitle(title = row.section.title, onClick = seeAll(row.section))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        items(
                                            items = row.section.items.filterIsInstance<SongItem>(),
                                            key = { "${row.key}_${it.id}" },
                                        ) { video ->
                                            ArtistVideoCard(
                                                video = video,
                                                isActive = video.id == mediaMetadata?.id,
                                                onClick = { openYTItem(video) },
                                                onLongClick = { showYTItemMenu(video) },
                                            )
                                        }
                                    }
                                }

                            is PageRow.Shelf ->
                                Column {
                                    NavigationTitle(title = row.section.title, onClick = seeAll(row.section))
                                    ItemShelf(
                                        key = row.key,
                                        items = row.section.items,
                                        thumbnailRatio = 1f,
                                        mediaId = mediaMetadata?.id,
                                        albumId = mediaMetadata?.album?.id,
                                        isPlaying = isPlaying,
                                        onClick = openYTItem,
                                        onLongClick = showYTItemMenu,
                                    )
                                }

                            is PageRow.Similar ->
                                Column {
                                    NavigationTitle(title = row.section.title, onClick = seeAll(row.section))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        items(
                                            items = row.section.items.filterIsInstance<ArtistItem>(),
                                            key = { "similar_${it.id}" },
                                        ) { item ->
                                            SimilarArtistTile(
                                                artist = item,
                                                following = item.id in followedSimilar,
                                                onClick = { navController.navigate("artist/${item.id}") },
                                                onLongClick = { showYTItemMenu(item) },
                                                onFollow = { viewModel.toggleFollow(item) },
                                            )
                                        }
                                    }
                                }

                            PageRow.About ->
                                AboutCard(
                                    subscribers = subscribers,
                                    monthly = monthly,
                                    body = if (showDescription) aboutBody.text else null,
                                    hasWikipediaCredit = aboutCredit != null,
                                    onReadMore = { showAboutSheet = true },
                                    modifier = Modifier.padding(horizontal = 16.dp).padding(top = 20.dp),
                                )

                            PageRow.Links ->
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 14.dp, bottom = 16.dp),
                                ) {
                                    if (!isLocalArtist) {
                                        ArtistLinkChip(R.drawable.language, stringResource(R.string.artist_youtube_channel)) {
                                            openUrl("https://www.youtube.com/channel/${artistPage?.artist?.channelId ?: viewModel.artistId}")
                                        }
                                        ArtistLinkChip(R.drawable.link, stringResource(R.string.copy_link), copyLink)
                                    }
                                    ArtistLinkChip(R.drawable.share, stringResource(R.string.artist_share_artist), shareCard)
                                }

                            PageRow.LocalSongsTitle ->
                                NavigationTitle(
                                    title = stringResource(R.string.songs),
                                    onClick = { navController.navigate("artist/${viewModel.artistId}/songs") },
                                )

                            is PageRow.LocalSong -> {
                                val song = row.song
                                SongListItem(
                                    song = song,
                                    showInLibraryIcon = true,
                                    isActive = song.id == mediaMetadata?.id,
                                    isPlaying = isPlaying,
                                    trailingContent = {
                                        androidx.compose.material3.IconButton(
                                            onClick = { menuState.show { SongMenu(originalSong = song, onDismiss = menuState::dismiss) } },
                                        ) {
                                            Icon(painterResource(R.drawable.more_vert), contentDescription = stringResource(R.string.more_options))
                                        }
                                    },
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .combinedClickable(
                                                onClick = {
                                                    if (!isGuest) {
                                                        if (song.id == mediaMetadata?.id) {
                                                            playerConnection.togglePlayPause()
                                                        } else {
                                                            playerConnection.playQueue(
                                                                ListQueue(
                                                                    title = libraryArtist?.artist?.name ?: "Unknown Artist",
                                                                    items = librarySongs.map { it.toMediaItem() },
                                                                    startIndex = librarySongs.indexOfFirst { it.id == song.id }.coerceAtLeast(0),
                                                                ),
                                                            )
                                                        }
                                                    }
                                                },
                                                onLongClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    menuState.show { SongMenu(originalSong = song, onDismiss = menuState::dismiss) }
                                                },
                                            ),
                                )
                            }

                            PageRow.LocalAlbumsTitle ->
                                NavigationTitle(
                                    title = stringResource(R.string.albums),
                                    onClick = { navController.navigate("artist/${viewModel.artistId}/albums") },
                                )

                            PageRow.LocalAlbums ->
                                LazyRow(
                                    contentPadding = WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal).asPaddingValues(),
                                ) {
                                    items(
                                        items = filteredLibraryAlbums,
                                        key = { "local_album_${it.id}" },
                                    ) { album: Album ->
                                        AlbumGridItem(
                                            album = album,
                                            isActive = mediaMetadata?.album?.id == album.id,
                                            isPlaying = isPlaying,
                                            coroutineScope = coroutineScope,
                                            modifier =
                                                Modifier.combinedClickable(
                                                    onClick = { navController.navigate("album/${album.id}") },
                                                    onLongClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        menuState.show { AlbumMenu(originalAlbum = album, onDismiss = menuState::dismiss) }
                                                    },
                                                ),
                                        )
                                    }
                                }
                        }
                    }
                }

                ArtistTopBar(
                    collapsedState = collapsedState,
                    name = artistName,
                    chips = if (showChips) chips else emptyList(),
                    activeChipState = activeChipState,
                    chipRowState = pinnedChipRowState,
                    onChip = onChipClick,
                    onBack = navController::navigateUp,
                    onBackLong = navController::backToMain,
                    onSearch =
                        if (artistPage != null || librarySongs.isNotEmpty()) {
                            {
                                searchOpen = true
                                viewModel.loadAllSongs()
                            }
                        } else {
                            null
                        },
                    onShare = if (artistName.isNotEmpty()) shareCard else null,
                    onMore = if (artistName.isNotEmpty()) showPageMenu else null,
                    onPlay = if (canPlayAll) playAll else null,
                )
            }
        }

        // The round button that switches between the library and the online page.
        val aboutOnScreen by remember {
            derivedStateOf { lazyListState.layoutInfo.visibleItemsInfo.any { it.key == PageRow.About.key || it.key == PageRow.Links.key } }
        }
        // On the online page it waits until the photo has scrolled away: at the top it sat on the
        // Radio button in landscape and on the latest release's play button upright.
        val showLocalFab = librarySongs.isNotEmpty() && !isLocalArtist && !aboutOnScreen && !searchOpen &&
            (showLocal || collapsed)
        HideOnScrollFAB(
            visible = showLocalFab,
            lazyListState = lazyListState,
            icon = if (showLocal) R.drawable.language else R.drawable.library_music,
            onClick = {
                showLocal = showLocal.not()
                if (!showLocal && artistPage == null) viewModel.fetchArtistsFromYTM()
            },
        )

        if (searchOpen) {
            val librarySearch by remember(searchOpen) { viewModel.libraryArtistSongs() }
                .collectAsStateWithLifecycle(initialValue = emptyList())
            val allSongs = viewModel.allSongs
            val candidates =
                remember(topSongs, allSongs, librarySearch, distinctSections, hideExplicit) {
                    val online =
                        (topSongs + allSongs.orEmpty() + distinctSections.filter { kindOf(it) == SectionKind.VIDEOS }.flatMap { it.items.filterIsInstance<SongItem>() })
                            .map { ArtistSearchHit.Online(it) }
                    val library =
                        librarySearch.filter { !hideExplicit || !it.song.explicit }.map { ArtistSearchHit.Library(it) }
                    (online + library).distinctBy { it.id }
                }
            ArtistSearchOverlay(
                artistName = artistName,
                candidates = candidates,
                loading = !showLocal && artistPage != null && allSongs == null && songSection?.moreEndpoint != null,
                activeId = mediaMetadata?.id,
                isPlaying = isPlaying,
                contentPadding = PaddingValues(bottom = bottomPadding),
                onClose = { searchOpen = false },
                onPlay = { hit, shown ->
                    if (!isGuest) {
                        when (hit) {
                            is ArtistSearchHit.Online ->
                                playerConnection.playQueue(YouTubeQueue(WatchEndpoint(videoId = hit.song.id), hit.song.toMediaMetadata()))
                            is ArtistSearchHit.Library -> {
                                val library = shown.filterIsInstance<ArtistSearchHit.Library>()
                                playerConnection.playQueue(
                                    ListQueue(
                                        title = artistName,
                                        items = library.map { it.song.toMediaItem() },
                                        startIndex = library.indexOf(hit).coerceAtLeast(0),
                                    ),
                                )
                            }
                        }
                    }
                },
                onMenu = { hit ->
                    menuState.show {
                        when (hit) {
                            is ArtistSearchHit.Online -> YouTubeSongMenu(song = hit.song, onDismiss = menuState::dismiss)
                            is ArtistSearchHit.Library -> SongMenu(originalSong = hit.song, onDismiss = menuState::dismiss)
                        }
                    }
                },
            )
        }

        BlazeSnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current).align(Alignment.BottomCenter),
        )

        if (showAboutSheet && aboutVisible) {
            ArtistAboutSheet(
                name = artistName,
                thumbnail = thumbnail,
                subscribers = subscribers,
                monthly = monthly,
                body = if (showDescription) aboutBody else null,
                credit = aboutCredit,
                onDismiss = { showAboutSheet = false },
            )
        }

        if (showAddToPlaylist) AddToPlaylistDialog(
            isVisible = true,
            onGetSong = { playlist ->
                val songs = if (showLocal) librarySongs.map { it.toMediaMetadata() } else topSongs.map { it.toMediaMetadata() }
                database.withTransaction { songs.forEach { insert(it) } }
                coroutineScope.launch(Dispatchers.IO) {
                    playlist.playlist.browseId?.let { browseId ->
                        songs.forEach { song -> runCatching { YouTube.addToPlaylist(browseId, song.id) } }
                    }
                }
                songs.map { it.id }
            },
            onGetSongIds = { if (showLocal) librarySongs.map { it.id } else topSongs.map { it.id } },
            onDismiss = { showAddToPlaylist = false },
        )
    }
}

/** The badges on a top song: liked, explicit, and a "Saved" mark once it is downloaded. */
@Composable
private fun RowScope.TopSongBadges(song: SongItem) {
    val database = LocalDatabase.current
    val liked by produceState(initialValue = false, song.id) {
        value = database.song(song.id).first()?.song?.liked == true
    }
    if (liked) ItemIcon.Favorite()
    if (song.explicit) ItemIcon.Explicit()
    val download by LocalDownloadUtil.current.getDownload(song.id).collectAsStateWithLifecycle(null)
    if (download?.state == Download.STATE_COMPLETED) {
        Icon(
            painter = painterResource(R.drawable.offline),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp).padding(end = 2.dp),
        )
        Text(
            text = stringResource(R.string.artist_saved),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            modifier = Modifier.padding(end = 6.dp),
        )
    } else {
        ItemIcon.Download(download?.state)
    }
}

/** A sideways row of cards (albums, videos, playlists). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ItemShelf(
    key: String,
    items: List<YTItem>,
    thumbnailRatio: Float,
    mediaId: String?,
    albumId: String?,
    isPlaying: Boolean,
    onClick: (YTItem) -> Unit,
    onLongClick: (YTItem) -> Unit,
) {
    val coroutineScope = rememberCoroutineScope()
    androidx.compose.runtime.key(key) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 4.dp),
        ) {
            items(items = items, key = { "${key}_${it.id}" }) { item ->
                YouTubeGridItem(
                    item = item,
                    isActive =
                        when (item) {
                            is SongItem -> mediaId == item.id
                            is AlbumItem -> albumId == item.id
                            else -> false
                        },
                    isPlaying = isPlaying,
                    coroutineScope = coroutineScope,
                    thumbnailRatio = thumbnailRatio,
                    modifier = Modifier.combinedClickable(onClick = { onClick(item) }, onLongClick = { onLongClick(item) }),
                )
            }
        }
    }
}

/** The photo with its fade, the name with Follow, the counts, and the Play / Shuffle / Radio row. */
@Composable
private fun ArtistHeader(
    name: String,
    thumbnail: String?,
    heroHeight: Dp,
    heroFade: Dp,
    nameTop: Dp,
    following: Boolean,
    onFollow: () -> Unit,
    subscribers: String?,
    monthly: String?,
    onPlay: (() -> Unit)?,
    onShuffle: (() -> Unit)?,
    onRadio: (() -> Unit)?,
) {
    Box(Modifier.fillMaxWidth()) {
        if (thumbnail != null) {
            AsyncImage(
                model = thumbnail.resize(1200, 1200),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(heroHeight)
                        .fadingEdge(bottom = heroFade),
            )
        }
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = nameTop)
                    .padding(horizontal = 16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.fillMaxWidth(),
            ) {
                ArtistHeaderName(
                    name = name.ifEmpty { "Unknown" },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                ArtistFollowPill(
                    following = following,
                    onClick = onFollow,
                    modifier = Modifier.padding(bottom = 4.dp).widthIn(max = 160.dp),
                )
            }
            ArtistStatsLine(
                subscribers = subscribers,
                monthly = monthly,
                modifier = Modifier.padding(top = 6.dp),
            )
            ArtistActionRow(
                onPlay = onPlay,
                onShuffle = onShuffle,
                onRadio = onRadio,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

/** The placeholder while the page loads, shaped like the page so nothing jumps when it arrives. */
@Composable
private fun ArtistShimmer(
    heroHeight: Dp,
    heroFade: Dp,
    nameTop: Dp,
) {
    ShimmerHost {
        Box(Modifier.fillMaxWidth()) {
            Spacer(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(heroHeight)
                        .shimmer()
                        .background(com.blazify.music.ui.component.shimmer.skeletonBlockColor)
                        .fadingEdge(bottom = heroFade),
            )
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = nameTop)
                        .padding(horizontal = 16.dp),
            ) {
                TextPlaceholder(height = 40.dp, modifier = Modifier.fillMaxWidth(0.6f))
                TextPlaceholder(height = 14.dp, modifier = Modifier.fillMaxWidth(0.7f).padding(top = 10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                ) {
                    ButtonPlaceholder(Modifier.weight(1f).height(52.dp))
                    Box(Modifier.size(52.dp).shimmer().background(com.blazify.music.ui.component.shimmer.skeletonBlockColor, CircleShape))
                    Box(Modifier.size(52.dp).shimmer().background(com.blazify.music.ui.component.shimmer.skeletonBlockColor, CircleShape))
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        repeat(6) { ListItemPlaceHolder() }
    }
}

/**
 * The bar at the top. Over the photo: back, and search, share and more as round buttons with
 * their own scrim. Once the photo has scrolled away: a solid bar with the name, a small Play
 * button and the section chips, the one on screen highlighted.
 */
@Composable
private fun ArtistTopBar(
    collapsedState: androidx.compose.runtime.State<Boolean>,
    name: String,
    chips: List<ArtistChip>,
    activeChipState: androidx.compose.runtime.State<String?>,
    chipRowState: androidx.compose.foundation.lazy.LazyListState,
    onChip: (ArtistChip) -> Unit,
    onBack: () -> Unit,
    onBackLong: () -> Unit,
    onSearch: (() -> Unit)?,
    onShare: (() -> Unit)?,
    onMore: (() -> Unit)?,
    onPlay: (() -> Unit)?,
) {
    val scheme = MaterialTheme.colorScheme
    val collapsed by collapsedState
    // Keeps the highlighted chip in view in the pinned row as the page scrolls past each part.
    LaunchedEffect(chips, chipRowState) {
        androidx.compose.runtime.snapshotFlow { activeChipState.value to collapsedState.value }
            .collect { (active, isCollapsed) ->
                val index = chips.indexOfFirst { it.id == active }
                if (isCollapsed && index >= 0) runCatching { chipRowState.animateScrollToItem(index) }
            }
    }
    Box(Modifier.fillMaxWidth()) {
        AnimatedVisibility(
            visible = collapsed,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150)),
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(scheme.surface),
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
                    com.blazify.music.ui.component.IconButton(onClick = onBack, onLongClick = onBackLong) {
                        Icon(painterResource(R.drawable.arrow_back), contentDescription = stringResource(R.string.back))
                    }
                    // A name too long for the bar scrolls through once or twice, then rests
                    // at its start, instead of being cut off.
                    com.blazify.music.ui.utils.ScrollsFor(name) {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .padding(horizontal = 4.dp)
                                    .artistNameMarquee(),
                        )
                    }
                    if (onPlay != null) {
                        val gradient =
                            remember(scheme.primary, scheme.tertiary) {
                                androidx.compose.ui.graphics.Brush.horizontalGradient(
                                    listOf(scheme.primary, androidx.compose.ui.graphics.lerp(scheme.primary, scheme.tertiary, 0.55f)),
                                )
                            }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier =
                                Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(gradient)
                                    .clickable(onClick = onPlay),
                        ) {
                            Icon(
                                painterResource(R.drawable.play),
                                contentDescription = stringResource(R.string.play),
                                tint = scheme.onPrimary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    onMore?.let {
                        androidx.compose.material3.IconButton(onClick = it) {
                            Icon(painterResource(R.drawable.more_vert), contentDescription = stringResource(R.string.more_options))
                        }
                    }
                }
                if (chips.isNotEmpty()) {
                    ArtistSectionChips(
                        chips = chips,
                        selected = activeChipState.value,
                        onClick = onChip,
                        state = chipRowState,
                    )
                }
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.4f))
            }
        }
        AnimatedVisibility(
            visible = !collapsed,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150)),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .height(ArtistBarHeight)
                        .padding(horizontal = 10.dp),
            ) {
                ArtistOverlayButton(R.drawable.arrow_back, stringResource(R.string.back), onBack, onLongClick = onBackLong)
                Spacer(Modifier.weight(1f))
                onSearch?.let { ArtistOverlayButton(R.drawable.search, stringResource(R.string.search), it) }
                onShare?.let { ArtistOverlayButton(R.drawable.share, stringResource(R.string.share), it) }
                onMore?.let { ArtistOverlayButton(R.drawable.more_vert, stringResource(R.string.more_options), it) }
            }
        }
    }
}

/** About, at the end of the page: the two counts as tiles, three lines of the text, and Read more. */
@Composable
private fun AboutCard(
    subscribers: String?,
    monthly: String?,
    body: String?,
    hasWikipediaCredit: Boolean,
    onReadMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(scheme.surfaceContainer)
                .padding(14.dp),
    ) {
        Text(
            text = stringResource(R.string.about_artist),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        if (subscribers != null || monthly != null) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            ) {
                subscribers?.let { AboutStatTile(it, Modifier.weight(1f)) }
                monthly?.let { AboutStatTile(it, Modifier.weight(1f)) }
            }
        }
        if (body != null) {
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = stringResource(R.string.show_more),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = scheme.primary,
                modifier =
                    Modifier
                        .padding(top = 2.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onReadMore)
                        .padding(vertical = 8.dp),
            )
            if (hasWikipediaCredit) {
                Text(
                    text = stringResource(R.string.artist_source_wikipedia),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Read more: the picture, the counts, the whole text with its links, and where it comes from. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArtistAboutSheet(
    name: String,
    thumbnail: String?,
    subscribers: String?,
    monthly: String?,
    body: AnnotatedString?,
    credit: AnnotatedString?,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars),
        sheetState = sheetState,
        contentWindowInsets = { WindowInsets.navigationBars },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (thumbnail != null) {
                    AsyncImage(
                        model = thumbnail.resize(160, 160),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(52.dp).clip(CircleShape),
                    )
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.artist_about_title, name),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    ArtistStatsLine(subscribers = subscribers, monthly = monthly)
                }
            }
            if (body != null) {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 14.dp),
                )
            }
            if (credit != null) {
                Text(
                    text = credit,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        }
    }
}

/** The ⋮ menu: what to do with the top songs, sharing, links, and Speed dial. */
@Composable
private fun ArtistPageMenu(
    topSongs: List<com.blazify.music.models.MediaMetadata>,
    canDownload: Boolean,
    isGuest: Boolean,
    isPinned: Boolean,
    canPin: Boolean,
    link: String?,
    onDownload: (List<com.blazify.music.models.MediaMetadata>) -> Unit,
    onAddToPlaylist: () -> Unit,
    onShareCard: () -> Unit,
    onCopyLink: () -> Unit,
    onOpen: () -> Unit,
    onTogglePin: () -> Unit,
    onDismiss: () -> Unit,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val hasSongs = topSongs.isNotEmpty()
    LazyColumn(
        contentPadding = PaddingValues(start = 0.dp, top = 8.dp, end = 0.dp, bottom = 8.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
    ) {
        if (hasSongs) {
            item {
                Material3MenuGroup(
                    items =
                        buildList {
                            if (!isGuest) {
                                add(
                                    Material3MenuItemData(
                                        title = { Text(stringResource(R.string.artist_play_top_next)) },
                                        icon = { Icon(painterResource(R.drawable.playlist_play), contentDescription = null) },
                                        onClick = {
                                            playerConnection.playNext(topSongs.map { it.toMediaItem() })
                                            onDismiss()
                                        },
                                    ),
                                )
                                add(
                                    Material3MenuItemData(
                                        title = { Text(stringResource(R.string.artist_add_top_to_queue)) },
                                        icon = { Icon(painterResource(R.drawable.queue_music), contentDescription = null) },
                                        onClick = {
                                            playerConnection.addToQueue(topSongs.map { it.toMediaItem() })
                                            onDismiss()
                                        },
                                    ),
                                )
                            }
                            if (canDownload) {
                                add(
                                    Material3MenuItemData(
                                        title = { Text(stringResource(R.string.artist_download_top)) },
                                        icon = { Icon(painterResource(R.drawable.download), contentDescription = null) },
                                        onClick = {
                                            onDownload(topSongs)
                                            onDismiss()
                                        },
                                    ),
                                )
                            }
                            add(
                                Material3MenuItemData(
                                    title = { Text(stringResource(R.string.artist_add_top_to_playlist)) },
                                    icon = { Icon(painterResource(R.drawable.playlist_add), contentDescription = null) },
                                    onClick = {
                                        onAddToPlaylist()
                                        onDismiss()
                                    },
                                ),
                            )
                        },
                )
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
        item {
            Material3MenuGroup(
                items =
                    buildList {
                        add(
                            Material3MenuItemData(
                                title = { Text(stringResource(R.string.artist_share_card)) },
                                icon = { Icon(painterResource(R.drawable.share), contentDescription = null) },
                                onClick = {
                                    onDismiss()
                                    onShareCard()
                                },
                            ),
                        )
                        if (link != null) {
                            add(
                                Material3MenuItemData(
                                    title = { Text(stringResource(R.string.copy_link)) },
                                    icon = { Icon(painterResource(R.drawable.link), contentDescription = null) },
                                    onClick = {
                                        onCopyLink()
                                        onDismiss()
                                    },
                                ),
                            )
                            add(
                                Material3MenuItemData(
                                    title = { Text(stringResource(R.string.artist_open_in_ytm)) },
                                    icon = { Icon(painterResource(R.drawable.language), contentDescription = null) },
                                    onClick = {
                                        onDismiss()
                                        onOpen()
                                    },
                                ),
                            )
                        }
                        if (canPin) {
                            add(
                                Material3MenuItemData(
                                    title = { Text(stringResource(if (isPinned) R.string.unpin_from_speed_dial else R.string.pin_to_speed_dial)) },
                                    description = { Text(stringResource(if (isPinned) R.string.speed_dial_unpin_hint else R.string.speed_dial_pin_hint)) },
                                    icon = { Icon(painterResource(R.drawable.ic_push_pin), contentDescription = null) },
                                    onClick = {
                                        onTogglePin()
                                        onDismiss()
                                    },
                                ),
                            )
                        }
                    },
            )
        }
    }
}

/**
 * The artist's name under the photo. Short names are big; longer ones step down and may take
 * two lines. A name that still doesn't fit in two lines (beside Follow, or with large system
 * text) goes on one line and scrolls through, twice, then rests at its start — instead of
 * being cut off with "…". Which way is chosen is measured before the first frame, so the
 * page never jumps.
 */
@Composable
private fun ArtistHeaderName(
    name: String,
    modifier: Modifier = Modifier,
) {
    val long = name.length > 16
    val style =
        MaterialTheme.typography.headlineLarge.copy(
            fontWeight = FontWeight.Bold,
            fontSize = if (long) 30.sp else 40.sp,
            lineHeight = if (long) 34.sp else 44.sp,
        )
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    androidx.compose.foundation.layout.BoxWithConstraints(modifier = modifier) {
        val widthPx = constraints.maxWidth
        val fitsInTwo =
            remember(name, style, widthPx) {
                !measurer
                    .measure(
                        text = name,
                        style = style,
                        maxLines = 2,
                        constraints = androidx.compose.ui.unit.Constraints(maxWidth = widthPx),
                    ).hasVisualOverflow
            }
        if (fitsInTwo) {
            Text(text = name, style = style, maxLines = 2)
        } else {
            com.blazify.music.ui.utils.ScrollsFor(name) {
                Text(
                    text = name,
                    style = style,
                    maxLines = 1,
                    modifier = Modifier.artistNameMarquee(),
                )
            }
        }
    }
}

/**
 * A long artist name goes by once, a moment after the page opens, fast enough to read in about
 * twenty seconds, then rests at its start. The right edge fades so the resting name doesn't end
 * on half a letter. Two slow passes of a 40-letter name kept the page drawing for over a minute.
 */
private fun Modifier.artistNameMarquee(): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val fade = 24.dp.toPx()
            drawRect(
                brush =
                    Brush.horizontalGradient(
                        colors = listOf(Color.Black, Color.Transparent),
                        startX = size.width - fade,
                        endX = size.width,
                    ),
                blendMode = BlendMode.DstIn,
            )
        }
        .basicMarquee(
            iterations = 1,
            initialDelayMillis = 1500,
            velocity = 40.dp,
        )
