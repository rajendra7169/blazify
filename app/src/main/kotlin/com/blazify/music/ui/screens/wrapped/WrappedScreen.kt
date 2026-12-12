/**
 * Blazify Project (C) 2026
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped

import com.blazify.music.ui.screens.wrapped.components.beatScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.background
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.blazify.music.LocalNavController
import com.blazify.music.R
import com.blazify.music.ui.screens.wrapped.pages.ConclusionPage
import com.blazify.music.ui.screens.wrapped.pages.PlaylistPage
import com.blazify.music.ui.screens.wrapped.pages.WrappedIntro
import com.blazify.music.ui.screens.wrapped.pages.WrappedMinutesScreen
import com.blazify.music.ui.screens.wrapped.pages.WrappedMinutesTease
import com.blazify.music.ui.screens.wrapped.pages.WrappedTop5AlbumsScreen
import com.blazify.music.ui.screens.wrapped.pages.WrappedTop5ArtistsScreen
import com.blazify.music.ui.screens.wrapped.pages.WrappedTop5SongsScreen
import com.blazify.music.ui.screens.wrapped.pages.WrappedTopAlbumScreen
import com.blazify.music.ui.screens.wrapped.pages.WrappedTopArtistScreen
import com.blazify.music.ui.screens.wrapped.pages.WrappedTopSongScreen
import com.blazify.music.ui.screens.wrapped.pages.WrappedTotalAlbumsScreen
import com.blazify.music.ui.screens.wrapped.pages.WrappedTotalArtistsScreen
import com.blazify.music.ui.screens.wrapped.pages.WrappedTotalSongsScreen
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

sealed class WrappedScreenType {
    object Welcome : WrappedScreenType()

    object MinutesTease : WrappedScreenType()

    object MinutesReveal : WrappedScreenType()

    object TotalSongs : WrappedScreenType()

    object TopSongReveal : WrappedScreenType()

    object Top5Songs : WrappedScreenType()

    object TotalAlbums : WrappedScreenType()

    object TopAlbumReveal : WrappedScreenType()

    object Top5Albums : WrappedScreenType()

    object TotalArtists : WrappedScreenType()

    object TopArtistReveal : WrappedScreenType()

    object Top5Artists : WrappedScreenType()

    object Playlist : WrappedScreenType()

    object Conclusion : WrappedScreenType()
}

@Composable
fun WrappedScreen(startWithVideo: Boolean = false) {
    val navController = LocalNavController.current
    val context = LocalContext.current
    val manager = remember { provideWrappedManager(context) }

    CompositionLocalProvider(LocalWrappedManager provides manager) {
        WrappedScreenContent(startWithVideo)
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun WrappedScreenContent(startWithVideo: Boolean = false) {
    val navController = LocalNavController.current
    // Closing Wrapped leaves its card on Home for the rest of the season, so it can be opened
    // again (people wrote in when it vanished after one look). The card's own ✕ hides it.
    val onClose: () -> Unit = {
        navController.popBackStack()
    }
    BackHandler(onBack = onClose)

    val messagePairSaver =
        Saver<MessagePair, List<Any>>(
            save = { listOf(it.range.first, it.range.last, it.tease, it.reveal) },
            restore = {
                MessagePair(
                    range = (it[0] as Long)..(it[1] as Long),
                    tease = it[2] as Int,
                    reveal = it[3] as Int,
                )
            },
        )
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val manager = LocalWrappedManager.current
    val audioService = remember { WrappedAudioService(view.context) }
    // Read by the lifecycle observer below, which is set up before the video maker's state.
    val videoUp = remember { androidx.compose.runtime.mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(Unit) {
        val window = (view.context as android.app.Activity).window
        val insetsController = WindowCompat.getInsetsController(window, view)
        insetsController.hide(WindowInsetsCompat.Type.systemBars())

        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_PAUSE -> {
                        audioService.pause()
                    }

                    Lifecycle.Event.ON_RESUME -> {
                        // Not under the video maker, which plays the songs itself.
                        if (!videoUp.value) audioService.resume()
                    }

                    else -> {}
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            insetsController.show(WindowInsetsCompat.Type.systemBars())
            lifecycleOwner.lifecycle.removeObserver(observer)
            audioService.release()
        }
    }

    val state by manager.state.collectAsStateWithLifecycle()
    // A year of songs without albums (uploads, singles YouTube lists with none) skips the three
    // album pages instead of showing 0 albums and "No data available" twice.
    val noAlbums = state.isDataReady && state.totalAlbums == 0
    val screens =
        remember(noAlbums) {
            listOfNotNull(
                WrappedScreenType.Welcome,
                WrappedScreenType.MinutesTease,
                WrappedScreenType.MinutesReveal,
                WrappedScreenType.TotalSongs,
                WrappedScreenType.TopSongReveal,
                WrappedScreenType.Top5Songs,
                WrappedScreenType.TotalAlbums.takeUnless { noAlbums },
                WrappedScreenType.TopAlbumReveal.takeUnless { noAlbums },
                WrappedScreenType.Top5Albums.takeUnless { noAlbums },
                WrappedScreenType.TotalArtists,
                WrappedScreenType.TopArtistReveal,
                WrappedScreenType.Top5Artists,
                WrappedScreenType.Playlist,
                WrappedScreenType.Conclusion,
            )
        }
    val pagerState = rememberPagerState(pageCount = { screens.size })
    var showVideo by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.SideEffect { videoUp.value = showVideo }
    val context = LocalContext.current
    val isMuted by audioService.isMuted.collectAsStateWithLifecycle()
    val messagePair =
        rememberSaveable(state.totalMinutes, saver = messagePairSaver) {
            WrappedRepository.getMessage(state.totalMinutes)
        }

    LaunchedEffect(Unit) {
        manager.prepare()
    }

    // Opened from the Home card's Video: straight to the last page with the video maker up,
    // once the year has been counted. Only the first time, not again after turning the phone.
    var videoOpened by rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    LaunchedEffect(startWithVideo, state.isDataReady) {
        if (startWithVideo && !videoOpened && state.isDataReady) {
            videoOpened = true
            showVideo = true
            audioService.pause()
            pagerState.scrollToPage(screens.lastIndex)
        }
    }

    LaunchedEffect(pagerState, state.trackMap) {
        if (state.trackMap.isEmpty()) return@LaunchedEffect
        // Every song is looked up now, in the order the pages need them, then the rest of the
        // year's top ten, which carry on when a page is lingered on.
        audioService.prime(
            screens.mapNotNull { state.trackMap[it] } + state.topSongs.take(10).map { it.id },
        )

        snapshotFlow { pagerState.currentPage }.distinctUntilChanged().collect { page ->
            val screen = screens.getOrNull(page)
            // The video maker plays the songs itself; nothing should start under it.
            if (!showVideo) {
                audioService.playTrack(state.trackMap[screen])
                // The next page's song waits buffered at its chorus, so the swipe fades straight in.
                screens.getOrNull(page + 1)?.let { audioService.preload(state.trackMap[it]) }
            }
        }
    }

    com.blazify.music.ui.screens.wrapped.components.WrappedTheme {
    val palette = com.blazify.music.ui.screens.wrapped.components.LocalWrappedPalette.current
    // The music's beat and colours for every page: one frame loop reads the players' meters, and
    // the pages read the result only while drawing.
    val beat = remember { com.blazify.music.ui.screens.wrapped.components.BeatSignal() }
    LaunchedEffect(Unit) {
        var level = 0f
        var start = -1L
        while (true) {
            androidx.compose.runtime.withFrameNanos { now ->
                if (start < 0) start = now
                beat.seconds.floatValue = (now - start) / 1_000_000_000f
                beat.pulse.floatValue = audioService.pulse()
                // Quick to rise, slow to fall, like a level meter.
                val target = audioService.level()
                level += (target - level) * (if (target > level) 0.35f else 0.07f)
                beat.level.floatValue = level
            }
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(com.blazify.music.ui.screens.wrapped.components.LocalBeat provides beat) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    // The Blaze stamp on every page: glyph, BLAZIFY WRAPPED and the year.
                    androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Icon(
                            painterResource(R.drawable.small_icon),
                            null,
                            tint = palette.accent,
                            modifier = androidx.compose.ui.Modifier.size(22.dp).then(androidx.compose.ui.Modifier.beatScale(0.18f)),
                        )
                        androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.width(8.dp))
                        // Two lines, so the year can be big: a small BLAZIFY over "Wrapped 2026".
                        androidx.compose.foundation.layout.Column {
                            Text(
                                text = "BLAZIFY",
                                color = palette.text.copy(alpha = 0.7f),
                                fontSize = 10.sp,
                                lineHeight = 11.sp,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                letterSpacing = 3.sp,
                            )
                            Text(
                                text = stringResource(R.string.wrapped_group_title) + " " + WrappedConstants.year(),
                                color = palette.text,
                                fontSize = 20.sp,
                                lineHeight = 22.sp,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
                                maxLines = 1,
                            )
                        }
                        androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.width(10.dp))
                        com.blazify.music.ui.screens.wrapped.components.BeatBars()
                    }
                },
                navigationIcon = {
                    // Round backs so the buttons read on any page behind them.
                    val round = androidx.compose.ui.Modifier.padding(horizontal = 6.dp).size(36.dp)
                    RoundButton(onClick = onClose, modifier = round.background(palette.text.copy(alpha = 0.10f), androidx.compose.foundation.shape.CircleShape)) {
                        Icon(painterResource(R.drawable.arrow_back), stringResource(R.string.back_button_desc), tint = palette.text, modifier = androidx.compose.ui.Modifier.size(20.dp))
                    }
                },
                actions = {
                    val round =
                        androidx.compose.ui.Modifier
                            .padding(horizontal = 3.dp)
                            .size(36.dp)
                            .background(palette.text.copy(alpha = 0.10f), androidx.compose.foundation.shape.CircleShape)
                    // Share makes and shares the year video.
                    RoundButton(
                        onClick = {
                            audioService.pause()
                            showVideo = true
                        },
                        modifier = round,
                    ) {
                        Icon(painterResource(R.drawable.share), stringResource(R.string.year_video_title), tint = palette.text, modifier = androidx.compose.ui.Modifier.size(20.dp))
                    }
                    RoundButton(onClick = { audioService.toggleMute() }, modifier = round) {
                        val icon = if (isMuted) R.drawable.volume_off else R.drawable.volume_up
                        Icon(painterResource(icon), stringResource(if (isMuted) R.string.unmute else R.string.mute), tint = palette.text, modifier = androidx.compose.ui.Modifier.size(20.dp))
                    }
                    // As much room at the right edge as the back button has at the left.
                    androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.width(8.dp))
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
        containerColor = palette.background,
    ) { paddingValues ->
        // The pages run under the top bar, so the song's light fills the screen; their content is
        // kept clear of the bar through LocalWrappedInsets.
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
        androidx.compose.runtime.CompositionLocalProvider(
            com.blazify.music.ui.screens.wrapped.components.LocalWrappedInsets provides paddingValues,
        ) {
        VerticalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            flingBehavior =
                androidx.compose.foundation.pager.PagerDefaults.flingBehavior(
                    state = pagerState,
                    snapAnimationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.9f, stiffness = 240f),
                ),
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            // A page leaving upward sinks back: it shrinks, dims, rounds its corners and moves at half
            // speed, while the next one slides over it. Read only in the layer, so it never recomposes.
            androidx.compose.foundation.layout.Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val offset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                        if (offset > 0f) {
                            val o = offset.coerceAtMost(1f)
                            translationY = size.height * o * 0.55f
                            val scale = 1f - 0.10f * o
                            scaleX = scale
                            scaleY = scale
                            shape = androidx.compose.foundation.shape.RoundedCornerShape((28f * o).dp)
                            clip = true
                        } else if (offset < 0f) {
                            val o = (-offset).coerceAtMost(1f)
                            // The page coming in rises forward a little as it slides over.
                            val scale = 1f - 0.04f * o
                            scaleX = scale
                            scaleY = scale
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = (28f * o).dp, topEnd = (28f * o).dp)
                            clip = true
                        }
                    }.drawWithContent {
                        drawContent()
                        val offset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                        if (offset > 0f) drawRect(Color.Black.copy(alpha = (if (palette.dark) 0.7f else 0.35f) * offset.coerceAtMost(1f)))
                    },
            ) {
            androidx.compose.foundation.layout.Box(
                Modifier
                    .fillMaxSize()
                    .background(palette.background),
            ) {
            when (screens[page]) {
                is WrappedScreenType.Welcome -> {
                    WrappedIntro { scope.launch { pagerState.animateScrollToPage(page = 1) } }
                }

                is WrappedScreenType.MinutesTease -> {
                    WrappedMinutesTease(
                        messagePair = messagePair,
                        onNavigateForward = { scope.launch { pagerState.animateScrollToPage(page = 2) } },
                        isDataReady = state.isDataReady,
                        isVisible = pagerState.currentPage == page,
                    )
                }

                is WrappedScreenType.MinutesReveal -> {
                    WrappedMinutesScreen(
                        messagePair = messagePair,
                        totalMinutes = state.totalMinutes,
                        isVisible = pagerState.currentPage == screens.indexOf(WrappedScreenType.MinutesReveal),
                    )
                }

                is WrappedScreenType.TotalSongs -> {
                    WrappedTotalSongsScreen(
                        uniqueSongCount = state.uniqueSongCount,
                        isVisible = pagerState.currentPage == screens.indexOf(WrappedScreenType.TotalSongs),
                    )
                }

                is WrappedScreenType.TopSongReveal -> {
                    WrappedTopSongScreen(
                        topSong = state.topSongs.firstOrNull(),
                        isVisible = pagerState.currentPage == screens.indexOf(WrappedScreenType.TopSongReveal),
                    )
                }

                is WrappedScreenType.Top5Songs -> {
                    WrappedTop5SongsScreen(
                        topSongs = state.topSongs.take(5),
                        isVisible = pagerState.currentPage == screens.indexOf(WrappedScreenType.Top5Songs),
                    )
                }

                is WrappedScreenType.TotalAlbums -> {
                    WrappedTotalAlbumsScreen(
                        uniqueAlbumCount = state.totalAlbums,
                        isVisible = pagerState.currentPage == screens.indexOf(WrappedScreenType.TotalAlbums),
                    )
                }

                is WrappedScreenType.TopAlbumReveal -> {
                    WrappedTopAlbumScreen(
                        topAlbum = state.topAlbum,
                        isVisible = pagerState.currentPage == screens.indexOf(WrappedScreenType.TopAlbumReveal),
                    )
                }

                is WrappedScreenType.Top5Albums -> {
                    WrappedTop5AlbumsScreen(
                        topAlbums = state.top5Albums,
                        isVisible = pagerState.currentPage == screens.indexOf(WrappedScreenType.Top5Albums),
                    )
                }

                is WrappedScreenType.TotalArtists -> {
                    WrappedTotalArtistsScreen(
                        uniqueArtistCount = state.uniqueArtistCount,
                        isVisible = pagerState.currentPage == screens.indexOf(WrappedScreenType.TotalArtists),
                    )
                }

                is WrappedScreenType.TopArtistReveal -> {
                    WrappedTopArtistScreen(
                        topArtist = state.topArtists.firstOrNull(),
                        isVisible = pagerState.currentPage == screens.indexOf(WrappedScreenType.TopArtistReveal),
                    )
                }

                is WrappedScreenType.Top5Artists -> {
                    WrappedTop5ArtistsScreen(
                        topArtists = state.topArtists,
                        isVisible = pagerState.currentPage == screens.indexOf(WrappedScreenType.Top5Artists),
                    )
                }

                is WrappedScreenType.Playlist -> {
                    PlaylistPage(isVisible = pagerState.currentPage == page)
                }

                is WrappedScreenType.Conclusion -> {
                    ConclusionPage(
                        isVisible = pagerState.currentPage == page,
                        onClose = onClose,
                        onMakeVideo = {
                            audioService.pause()
                            showVideo = true
                        },
                    )
                }
            }
            }
            }
        }
        }
        WrappedProgress(
            count = screens.size,
            current = { pagerState.currentPage + pagerState.currentPageOffsetFraction },
            modifier = Modifier.align(androidx.compose.ui.Alignment.CenterEnd),
        )
        val showHint = pagerState.currentPage in 2 until screens.size - 1
        androidx.compose.animation.AnimatedVisibility(
            visible = showHint,
            enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(600, delayMillis = 1800)),
            exit = androidx.compose.animation.fadeOut(),
            modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(bottom = 18.dp),
        ) {
            com.blazify.music.ui.screens.wrapped.components.SwipeHint()
        }
        if (showVideo) {
            com.blazify.music.ui.screens.wrapped.share.YearVideoDialog(
                state = state,
                onDismiss = {
                    showVideo = false
                    audioService.resume()
                },
            )
        }
        }
    }
    }
    }
}

/**
 * Reels-style page counter: a thin vertical line of segments on the right edge. Pages already seen and
 * the current one are amber, the one swiping in fills as you drag, the rest are faint.
 */
@Composable
private fun WrappedProgress(
    count: Int,
    current: () -> Float,
    modifier: Modifier = Modifier,
) {
    val palette = com.blazify.music.ui.screens.wrapped.components.LocalWrappedPalette.current
    androidx.compose.foundation.Canvas(
        modifier
            .padding(end = 7.dp)
            .width(3.dp)
            .height((count * 22).dp),
    ) {
        val gap = 5.dp.toPx()
        val h = (size.height - gap * (count - 1)) / count
        val c = current()
        val radius = androidx.compose.ui.geometry.CornerRadius(size.width / 2f)
        for (i in 0 until count) {
            val y = i * (h + gap)
            drawRoundRect(palette.faint, topLeft = androidx.compose.ui.geometry.Offset(0f, y), size = androidx.compose.ui.geometry.Size(size.width, h), cornerRadius = radius)
            val fill = (c + 1f - i).coerceIn(0f, 1f)
            if (fill > 0f) {
                drawRoundRect(
                    if (i <= c.toInt()) palette.accent else palette.soft,
                    topLeft = androidx.compose.ui.geometry.Offset(0f, y),
                    size = androidx.compose.ui.geometry.Size(size.width, h * fill),
                    cornerRadius = radius,
                )
            }
        }
    }
}

/**
 * A round top-bar button exactly as big as its modifier says. Material's IconButton grows itself
 * to 48 dp, which made the round backs look heavy next to the heading.
 */
@Composable
private fun RoundButton(
    onClick: () -> Unit,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    androidx.compose.foundation.layout.Box(
        contentAlignment = androidx.compose.ui.Alignment.Center,
        modifier = modifier
            .clip(androidx.compose.foundation.shape.CircleShape)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick),
    ) { content() }
}
