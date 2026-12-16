/**
 * Blazify Project (C) 2026
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.viewmodels

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blazify.innertube.YouTube
import com.blazify.innertube.models.AlbumItem
import com.blazify.innertube.models.ArtistItem
import com.blazify.innertube.models.EpisodeItem
import com.blazify.innertube.models.PlaylistItem
import com.blazify.innertube.models.PodcastItem
import com.blazify.innertube.models.SongItem
import com.blazify.innertube.models.filterExplicit
import com.blazify.innertube.models.filterVideoSongs
import com.blazify.innertube.models.filterYoutubeShorts
import com.blazify.innertube.pages.ArtistPage
import com.blazify.music.constants.HideExplicitKey
import com.blazify.music.constants.HideVideoSongsKey
import com.blazify.music.constants.HideYoutubeShortsKey
import com.blazify.music.db.MusicDatabase
import com.blazify.music.db.entities.ArtistEntity
import com.blazify.music.db.entities.Song
import com.blazify.music.db.entities.deserializeArtistPage
import com.blazify.music.db.entities.serializeArtistPage
import com.blazify.music.db.entities.toArtistPage
import com.blazify.music.extensions.filterExplicit
import com.blazify.music.extensions.filterExplicitAlbums
import com.blazify.music.utils.SyncUtils
import com.blazify.music.utils.dataStore
import com.blazify.music.utils.get
import com.blazify.music.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import com.blazify.music.extensions.filterVideoSongs as filterVideoSongsLocal

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ArtistViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
    private val syncUtils: SyncUtils,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    val artistId = savedStateHandle.get<String>("artistId")!!
    private val isPodcastChannel = savedStateHandle.get<Boolean>("isPodcastChannel") ?: false
    var artistPage by mutableStateOf<ArtistPage?>(null)

    /** Set when the page could not be loaded and there is nothing to show instead. */
    var loadFailed by mutableStateOf(false)

    // Track API subscription state separately
    private val _apiSubscribed = MutableStateFlow<Boolean?>(null)

    val libraryArtist = database.artist(artistId)
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    // Combine API state with local database state - local takes precedence when not logged in
    val isChannelSubscribed = kotlinx.coroutines.flow.combine(
        _apiSubscribed,
        database.artist(artistId),
    ) { apiState, localArtist ->
        val locallyBookmarked = localArtist?.artist?.bookmarkedAt != null
        locallyBookmarked || (apiState == true)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val librarySongs = context.dataStore.data
        .map { (it[HideExplicitKey] ?: false) to (it[HideVideoSongsKey] ?: false) }
        .distinctUntilChanged()
        .flatMapLatest { (hideExplicit, hideVideoSongs) ->
            database.artistSongsPreview(artistId).map { it.filterExplicit(hideExplicit).filterVideoSongsLocal(hideVideoSongs) }
        }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    val libraryAlbums = context.dataStore.data
        .map { it[HideExplicitKey] ?: false }
        .distinctUntilChanged()
        .flatMapLatest { hideExplicit ->
            database.artistAlbumsPreview(artistId).map { it.filterExplicitAlbums(hideExplicit) }
        }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    /**
     * You and this artist, from this phone's own play history: plays, time listened, their
     * place among the artists played this year and the song played most. Null until there is
     * at least one play, so the card only shows for artists someone has actually listened to.
     */
    val youAndArtist: StateFlow<YouAndArtistState> =
        combine(
            database.artistPlayStats(artistId),
            database.artistRankSince(artistId, java.time.LocalDate.now().withDayOfYear(1).atStartOfDay()),
            database.artistMostPlayedSongs(artistId, 1),
        ) { stats, rank, top ->
            YouAndArtistState(
                loaded = true,
                you = if (stats.plays <= 0) null else YouAndArtist(stats.plays, stats.playTime, rank.place.takeIf { rank.playTime > 0 }, top.firstOrNull()),
            )
        }.distinctUntilChanged()
            .flowOn(Dispatchers.IO)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), YouAndArtistState(loaded = false, you = null))

    /** The songs by this artist played most on this phone, most plays first, for "Play your favourites". */
    suspend fun favouriteSongs(): List<Song> =
        withContext(Dispatchers.IO) {
            val hideExplicit = context.dataStore.get(HideExplicitKey, false)
            database.artistMostPlayedSongs(artistId, 100).first().filterExplicit(hideExplicit)
        }

    /** Which of the artists shown under "Fans also like" are followed, read in one query. */
    val followedSimilar: StateFlow<Set<String>> =
        snapshotFlow {
            artistPage?.sections.orEmpty().flatMap { it.items }.filterIsInstance<ArtistItem>().map { it.id }
        }.distinctUntilChanged()
            .flatMapLatest { ids -> if (ids.isEmpty()) flowOf(emptyList()) else database.followedArtistIds(ids) }
            .map { it.toSet() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** Follow or unfollow another artist, the same way the page's own Follow button does. */
    fun toggleFollow(item: ArtistItem) {
        val follow = item.id !in followedSimilar.value
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val existing = database.artist(item.id).firstOrNull()?.artist
                if (existing != null) {
                    database.update(
                        existing.copy(bookmarkedAt = if (follow) existing.bookmarkedAt ?: java.time.LocalDateTime.now() else null),
                    )
                } else if (follow) {
                    database.insert(
                        ArtistEntity(
                            id = item.id,
                            name = item.title,
                            channelId = item.channelId,
                            thumbnailUrl = item.thumbnail,
                            bookmarkedAt = java.time.LocalDateTime.now(),
                        ),
                    )
                }
                syncUtils.subscribeChannel(item.channelId ?: item.id, follow)
            } catch (e: Exception) {
                reportException(e)
            }
        }
    }

    /** All of the artist's songs, fetched only when someone searches the page. */
    var allSongs by mutableStateOf<List<SongItem>?>(null)
        private set
    private var allSongsRequested = false

    fun loadAllSongs() {
        if (allSongsRequested) return
        val endpoint = artistPage?.sections
            ?.firstOrNull { (it.items.firstOrNull() as? SongItem)?.album != null }
            ?.moreEndpoint ?: return
        allSongsRequested = true
        viewModelScope.launch {
            val hideExplicit = context.dataStore.get(HideExplicitKey, false)
            val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
            withContext(Dispatchers.IO) { YouTube.artistItems(endpoint) }
                .onSuccess { page ->
                    allSongs = page.items.filterIsInstance<SongItem>()
                        .filterExplicit(hideExplicit).filterVideoSongs(hideVideoSongs)
                }.onFailure {
                    allSongsRequested = false
                    reportException(it)
                }
        }
    }

    /** Every song by this artist in the library, for searching the page. */
    fun libraryArtistSongs() = database.artistSongsByNameAsc(artistId)

    init {
        viewModelScope.launch {
            // Load cached page first for instant display, then fetch fresh data
            loadCachedPage()

            context.dataStore.data
                .map {
                    Triple(
                        it[HideExplicitKey] ?: false,
                        it[HideVideoSongsKey] ?: false,
                        it[HideYoutubeShortsKey] ?: false
                    )
                }
                .distinctUntilChanged()
                .collect {
                    fetchArtistsFromYTM()
                }
        }
    }

    private suspend fun loadCachedPage() {
        try {
            val saved = database.artist(artistId).firstOrNull()?.artist
            val cachedJson = saved?.cachedPageJson
            if (cachedJson != null) {
                val cachedDto = withContext(Dispatchers.IO) { deserializeArtistPage(cachedJson) }
                // A page saved before its rows were read right can have a length ("4 min 53 sec")
                // or "Played" as a video's artist: read again, those give way to this artist.
                val page = cachedDto.toArtistPage().let { page ->
                    if (page.artist.title.isBlank()) {
                        page.copy(artist = page.artist.copy(id = artistId, title = saved?.name.orEmpty()))
                    } else {
                        page
                    }
                }.withPageArtistOnUncredited()
                val hideExplicit = context.dataStore.get(HideExplicitKey, false)
                val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
                val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, false)

                val filteredSections = page.sections
                    .map { section ->
                        section.copy(items = section.items.filterExplicit(hideExplicit).filterVideoSongs(hideVideoSongs).filterYoutubeShorts(hideYoutubeShorts))
                    }
                    .filter { section -> section.items.isNotEmpty() }

                artistPage = page.copy(sections = filteredSections)
                _apiSubscribed.value = page.isSubscribed
            }
        } catch (e: Exception) {
            reportException(e)
        }
    }

    fun fetchArtistsFromYTM() {
        viewModelScope.launch {
            val hideExplicit = context.dataStore.get(HideExplicitKey, false)
            val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
            val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, false)
            loadFailed = false
            YouTube.artist(artistId)
                .onSuccess { page ->
                    // Show the page as soon as YouTube answers. Naming the artists on each
                    // card and fetching song lengths take further requests, which used to
                    // keep the skeleton up the whole time; the page now fills them in after.
                    if (artistPage == null) {
                        artistPage = page.copy(
                            sections = page.sections
                                .map { section ->
                                    section.copy(items = section.items.filterExplicit(hideExplicit).filterVideoSongs(hideVideoSongs).filterYoutubeShorts(hideYoutubeShorts))
                                }.filter { it.items.isNotEmpty() },
                        )
                    }
                    // Collect all items from all sections and resolve artist IDs once
                    val allItems = page.sections.flatMap { it.items }
                    val resolvedIdMap = if (allItems.isNotEmpty()) {
                        YouTube.resolveArtistIdMap(allItems)
                    } else {
                        emptyMap()
                    }

                    fun com.blazify.innertube.models.Artist.resolve() =
                        if (id == null) resolvedIdMap[name]?.let { copy(id = it) } ?: this else this

                    // Resolve artist IDs and fetch durations from more endpoint
                    val resolvedSections = page.sections.map { section ->
                        section.copy(items = section.items.map { item ->
                            when (item) {
                                is SongItem -> item.copy(artists = item.artists.map { it.resolve() })
                                is AlbumItem -> item.copy(artists = item.artists?.map { it.resolve() })
                                is PlaylistItem -> item.copy(author = item.author?.resolve())
                                is EpisodeItem -> item.copy(author = item.author?.resolve())
                                is PodcastItem -> item.copy(author = item.author?.resolve())
                                else -> item
                            }
                        })
                    }

                    // Fetch song durations from the more endpoint if the first section has songs without duration
                    var sectionsWithDurations = resolvedSections
                    if (resolvedSections.isNotEmpty()) {
                        val needDurations = resolvedSections.first().items.any {
                            it is SongItem && it.duration == null
                        }
                        if (needDurations) {
                            val moreEndpoint = resolvedSections.first().moreEndpoint
                            if (moreEndpoint != null) {
                                try {
                                    val moreResult = withContext(Dispatchers.IO) {
                                        YouTube.artistItems(moreEndpoint)
                                    }
                                    moreResult
                                        .onSuccess { moreItems ->
                                            val durationById = moreItems.items.filterIsInstance<SongItem>()
                                                .associate { it.id to it.duration }
                                            if (durationById.isNotEmpty()) {
                                                sectionsWithDurations = listOf(resolvedSections.first().copy(
                                                    items = resolvedSections.first().items.map { item ->
                                                        if (item is SongItem && item.duration == null) {
                                                            item.copy(duration = durationById[item.id] ?: item.duration)
                                                        } else item
                                                    }
                                                )) + resolvedSections.drop(1)
                                            }
                                        }
                                        .onFailure { e -> reportException(e) }
                                } catch (e: Exception) {
                                    reportException(e)
                                }
                            }
                        }
                    }

                    val resolvedPage = page.copy(sections = sectionsWithDurations)
                    val filteredSections = resolvedPage.sections
                        .map { section ->
                            section.copy(items = section.items.filterExplicit(hideExplicit).filterVideoSongs(hideVideoSongs).filterYoutubeShorts(hideYoutubeShorts))
                        }
                        .filter { section -> section.items.isNotEmpty() }

                    artistPage = resolvedPage.copy(sections = filteredSections)
                    // Cache page data + persist artist metadata
                    viewModelScope.launch(Dispatchers.IO) {
                        try {
                            val cachedJson = serializeArtistPage(
                                sections = resolvedPage.sections,
                                description = resolvedPage.description,
                                subscriberCountText = resolvedPage.subscriberCountText,
                                monthlyListenerCount = resolvedPage.monthlyListenerCount,
                                isSubscribed = resolvedPage.isSubscribed,
                                artist = resolvedPage.artist,
                            )
                            val existingArtist = database.artist(artistId).firstOrNull()?.artist
                            if (existingArtist != null) {
                                database.update(
                                    existingArtist.copy(
                                        name = resolvedPage.artist.title,
                                        channelId = resolvedPage.artist.channelId ?: existingArtist.channelId,
                                        thumbnailUrl = resolvedPage.artist.thumbnail ?: existingArtist.thumbnailUrl,
                                        cachedPageJson = cachedJson,
                                        lastUpdateTime = java.time.LocalDateTime.now(),
                                    )
                                )
                            } else {
                                val apiArtist = resolvedPage.artist
                                database.insert(
                                    ArtistEntity(
                                        id = artistId,
                                        name = apiArtist.title,
                                        channelId = apiArtist.channelId,
                                        thumbnailUrl = apiArtist.thumbnail,
                                        cachedPageJson = cachedJson,
                                    )
                                )
                            }
                        } catch (e: Exception) {
                            reportException(e)
                        }
                    }
                    // Store API subscription state
                    _apiSubscribed.value = resolvedPage.isSubscribed
                }.onFailure {
                    reportException(it)
                    // With nothing kept from an earlier visit, say so instead of a skeleton
                    // that never ends.
                    if (artistPage == null) loadFailed = true
                }
        }
    }

    fun toggleChannelSubscription() {
        val channelId = artistPage?.artist?.channelId ?: artistId
        val isCurrentlySubscribed = isChannelSubscribed.value
        val shouldBeSubscribed = !isCurrentlySubscribed

        Timber.d("[CHANNEL_TOGGLE] toggleChannelSubscription called: artistId=$artistId, channelId=$channelId, isCurrentlySubscribed=$isCurrentlySubscribed, shouldBeSubscribed=$shouldBeSubscribed")

        // Optimistically update API state for immediate UI feedback
        _apiSubscribed.value = shouldBeSubscribed

        viewModelScope.launch(Dispatchers.IO) {
            Timber.d("[CHANNEL_TOGGLE] Inside coroutine, updating database...")
            // Update local database first (optimistic update)
            // Call DAO methods directly - they're synchronous on IO dispatcher
            val artist = libraryArtist.value?.artist
            Timber.d("[CHANNEL_TOGGLE] libraryArtist.value?.artist = $artist")
            if (artist != null) {
                val newBookmark = if (shouldBeSubscribed) {
                    artist.bookmarkedAt ?: java.time.LocalDateTime.now()
                } else {
                    null
                }
                // Also set isPodcastChannel if subscribing from podcast context
                val updatedArtist = artist.copy(
                    bookmarkedAt = newBookmark,
                    isPodcastChannel = if (shouldBeSubscribed && isPodcastChannel) true else artist.isPodcastChannel
                )
                Timber.d("[CHANNEL_TOGGLE] Updating existing artist: ${artist.id} -> bookmarkedAt=$newBookmark, isPodcastChannel=${updatedArtist.isPodcastChannel}")
                database.update(updatedArtist)
            } else if (shouldBeSubscribed) {
                Timber.d("[CHANNEL_TOGGLE] No existing artist, inserting new one")
                artistPage?.artist?.let {
                    database.insert(
                        ArtistEntity(
                            id = artistId,
                            name = it.title,
                            channelId = it.channelId,
                            thumbnailUrl = it.thumbnail,
                            bookmarkedAt = java.time.LocalDateTime.now(),
                            isPodcastChannel = isPodcastChannel,
                        )
                    )
                    Timber.d("[CHANNEL_TOGGLE] Inserted new artist: $artistId, isPodcastChannel=$isPodcastChannel")
                } ?: Timber.d("[CHANNEL_TOGGLE] artistPage?.artist is null, cannot insert")
            } else {
                Timber.d("[CHANNEL_TOGGLE] No artist and shouldBeSubscribed=false, nothing to do")
            }

            Timber.d("[CHANNEL_TOGGLE] Calling syncUtils.subscribeChannel($channelId, $shouldBeSubscribed)")
            // Sync with YouTube (handles login check internally)
            syncUtils.subscribeChannel(channelId, shouldBeSubscribed)
        }
    }
}

/** One artist as seen from this phone's play history. */
@androidx.compose.runtime.Immutable
data class YouAndArtist(
    val plays: Int,
    val playTimeMs: Long,
    val yearRank: Int?,
    val topSong: Song?,
)

/** The history card's data, and whether it has been read yet (so the page can wait for it). */
@androidx.compose.runtime.Immutable
data class YouAndArtistState(
    val loaded: Boolean,
    val you: YouAndArtist?,
)
