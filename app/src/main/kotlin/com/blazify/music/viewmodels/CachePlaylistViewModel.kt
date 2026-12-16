/**
 * Blazify Project (C) 2026
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.viewmodels

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.datasource.cache.Cache
import com.blazify.music.constants.HideExplicitKey
import com.blazify.music.constants.HideVideoSongsKey
import com.blazify.music.db.MusicDatabase
import com.blazify.music.db.entities.Song
import com.blazify.music.di.DownloadCache
import com.blazify.music.di.PlayerCache
import com.blazify.music.extensions.filterExplicit
import com.blazify.music.extensions.filterVideoSongs
import com.blazify.music.utils.dataStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CachePlaylistViewModel
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val database: MusicDatabase,
        @PlayerCache private val playerCache: Cache,
        @DownloadCache private val downloadCache: Cache,
    ) : ViewModel() {
        /** When songs whose cached copy is gone were last unmarked; 0 = not yet since the list opened. */
        @Volatile
        private var lastHeal = 0L

        /**
         * A look at the caches every few seconds, so a song removed from the cache leaves the list
         * soon after. Only the caches' own in-memory index is read on each tick, never the database.
         */
        private val ticks =
            flow {
                while (true) {
                    emit(Unit)
                    delay(CACHE_CHECK_MS)
                }
            }

        // The list is the marked songs (dateDownload set by MusicService's
        // markCachedIfFullyDownloaded() once a track finishes playing, or by a download) that are
        // still in one of the caches, newest first. It used to be rebuilt every second by loading
        // every song in both caches with all its details: with thousands of downloads that was
        // tens of megabytes a second, it kept the database busy for the downloads, and it ran the
        // app out of memory. Now the database is read only when songs change, the work runs only
        // while the list is on screen, and off the main thread.
        val cachedSongs: StateFlow<List<Song>> =
            combine(
                database.songsWithDateDownload(),
                context.dataStore.data
                    .map { (it[HideExplicitKey] ?: false) to (it[HideVideoSongsKey] ?: false) }
                    .distinctUntilChanged(),
                ticks,
            ) { flagged, (hideExplicit, hideVideoSongs), _ ->
                val candidateIds = playerCache.keys.toSet() + downloadCache.keys.toSet()
                val stillValid = mutableListOf<Song>()
                val gone = mutableListOf<String>()

                for (song in flagged) {
                    if (song.song.id !in candidateIds) continue
                    val contentLength = song.format?.contentLength
                    val stillCached =
                        song.song.isDownloaded ||
                            (
                                contentLength != null &&
                                    (
                                        downloadCache.isCached(song.song.id, 0, contentLength) ||
                                            playerCache.isCached(song.song.id, 0, contentLength)
                                    )
                            )
                    if (stillCached) stillValid += song else gone += song.song.id
                }

                // Songs whose cached data is gone (evicted, or removed from the cache) are
                // unmarked so the list and the database stay honest: when the list opens and then
                // at most once a minute, all of them in one go.
                val now = System.currentTimeMillis()
                if (gone.isNotEmpty() && now - lastHeal >= HEAL_EVERY_MS) {
                    lastHeal = now
                    viewModelScope.launch(Dispatchers.IO) { database.clearCachedDate(gone) }
                }

                stillValid
                    .sortedByDescending { it.song.dateDownload }
                    .filterExplicit(hideExplicit)
                    .filterVideoSongs(hideVideoSongs)
            }.distinctUntilChanged()
                .flowOn(Dispatchers.Default)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

        fun removeSongFromCache(songId: String) {
            playerCache.removeResource(songId)
        }

        private companion object {
            const val CACHE_CHECK_MS = 2_000L
            const val HEAL_EVERY_MS = 60_000L
        }
    }
