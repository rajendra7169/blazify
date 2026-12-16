/**
 * Blazify Project (C) 2026
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback.queues

import androidx.media3.common.MediaItem
import com.blazify.innertube.YouTube
import com.blazify.innertube.models.SongItem
import com.blazify.innertube.models.WatchEndpoint
import com.blazify.music.extensions.toMediaItem
import com.blazify.music.models.MediaMetadata
import com.blazify.music.models.toMediaMetadata
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.withContext
import timber.log.Timber

class YouTubeQueue(
    private var endpoint: WatchEndpoint,
    override val preloadItem: MediaMetadata? = null,
) : Queue {
    /**
     * The song whose radio this is (`RDAMVM<id>`, or a bare song id that becomes one), or null
     * for a playlist, an artist's mix or any other list.
     */
    val radioOf: String? =
        endpoint.playlistId?.let { if (it.startsWith("RDAMVM")) it.removePrefix("RDAMVM") else null }
            ?: endpoint.videoId?.takeIf { endpoint.playlistId == null }

    /**
     * A radio or mix YouTube puts together (`RD…`: a song's radio, a Supermix, a tuned radio),
     * as opposed to a playlist or album someone made, which this queue also plays.
     */
    val isMix: Boolean = endpoint.playlistId?.startsWith("RD") ?: (endpoint.videoId != null)

    private var continuation: String? = null

    /** The songs a restored queue opens with, already known; null for a queue fetched afresh. */
    private var restoredStatus: Queue.Status? = null

    /** Where the radio is, saved with the queue so a restart can go on paging it. */
    val savedEndpoint: WatchEndpoint
        get() = endpoint
    val savedContinuation: String?
        get() = continuation
    private var retryCount = 0
    private val maxRetries = 3

    private class EmptyRadioQueueException : IllegalStateException()

    override suspend fun getInitialStatus(): Queue.Status {
        restoredStatus?.let {
            restoredStatus = null
            return it
        }
        return withContext(IO) {
            var lastException: Throwable? = null

            if (endpoint.videoId != null && endpoint.playlistId == null) {
                endpoint = WatchEndpoint(
                    videoId = endpoint.videoId,
                    playlistId = "RDAMVM${endpoint.videoId}"
                )
            }

            val isRadioRequest =
                endpoint.playlistId?.startsWith("RDAMVM") == true ||
                (endpoint.videoId != null && endpoint.playlistId == null)

            for (attempt in 0..maxRetries) {
                try {
                    val nextResult = YouTube.next(endpoint, continuation).getOrThrow()
                    
                    var items = nextResult.items
                    val relEndpoint = nextResult.relatedEndpoint
                    
                    if (isRadioRequest && continuation == null && items.size <= 1) {
                        if (endpoint.playlistId?.startsWith("RDAMVM") == true) {
                            throw EmptyRadioQueueException()
                        } else if (relEndpoint != null) {
                            val relatedPage = YouTube.related(relEndpoint).getOrNull()
                            if (relatedPage != null && relatedPage.songs.isNotEmpty()) {
                                val relatedSongs = relatedPage.songs.filter { it.id != endpoint.videoId }
                                items = items + relatedSongs
                            }
                        }
                    }

                    if (items.isEmpty()) {
                        // An empty answer is as useless as a failed one: the player is left with
                        // nothing and the song simply never starts, with nothing on screen to say
                        // why. Ask for the item itself instead.
                        fallbackStatus()?.let { return@withContext it }
                    }

                    endpoint = nextResult.endpoint
                    continuation = nextResult.continuation
                    retryCount = 0
                    return@withContext Queue.Status(
                        title = nextResult.title,
                        items = items.map { it.toMediaItem() },
                        mediaItemIndex = nextResult.currentIndex ?: 0,
                    )
                } catch (e: Exception) {
                    lastException = e
                    // Says why a song ended up playing alone, with nothing to skip to.
                    Timber.tag("YouTubeQueue").w("Queue request ${attempt + 1} for ${endpoint.videoId ?: endpoint.playlistId} failed: ${e.javaClass.simpleName} ${e.message?.take(120)}")
                    if (
                        e is EmptyRadioQueueException &&
                        endpoint.playlistId?.startsWith("RDAMVM") == true &&
                        endpoint.videoId != null
                    ) {
                        endpoint = WatchEndpoint(videoId = endpoint.videoId)
                        // It will loop again and try with just videoId
                    }
                }
            }
            // YouTube has no queue for some items, and a song nobody can queue is still a song
            // somebody asked to hear. Falling back to that one song turns "nothing happens, for
            // ever" into music playing, without a queue behind it.
            fallbackStatus()?.let { return@withContext it }

            throw lastException ?: Exception("Failed to get initial status")
        }
    }

    /**
     * What to play when YouTube has no queue for an item: the item itself.
     *
     * Some videos and mixes come back with no queue at all, or with an empty one. Without this
     * the player is handed nothing, and a song tapped from the home screen sits there loading
     * for ever with no error to act on.
     */
    private suspend fun fallbackStatus(): Queue.Status? {
        val current = endpoint
        val videoId = current.videoId
        val playlistId = current.playlistId
        val songs =
            when {
                videoId != null -> YouTube.queue(videoIds = listOf(videoId)).getOrNull()
                playlistId != null -> YouTube.queue(playlistId = playlistId).getOrNull()
                else -> null
            }
        if (songs.isNullOrEmpty()) return null
        return Queue.Status(
            title = null,
            items = songs.map { it.toMediaItem() },
            mediaItemIndex = 0,
        )
    }

    override fun hasNextPage(): Boolean = continuation != null

    override suspend fun nextPage(): List<MediaItem> {
        return withContext(IO) {
            var lastException: Throwable? = null

            for (attempt in 0..maxRetries) {
                try {
                    val nextResult = YouTube.next(endpoint, continuation).getOrThrow()
                    endpoint = nextResult.endpoint
                    continuation = nextResult.continuation
                    retryCount = 0
                    return@withContext nextResult.items.map { it.toMediaItem() }
                } catch (e: Exception) {
                    lastException = e
                    retryCount++
                    if (retryCount >= maxRetries) {
                        continuation = null // Stop trying to load more
                    }
                }
            }
            throw lastException ?: Exception("Failed to get next page")
        }
    }

    companion object {
        /**
         * The saved queue brought back after a restart, still able to page its radio: it opens
         * with [status] (no request) and goes on from [continuation]. It used to come back as a
         * plain list, and its end then started a radio of its last song.
         */
        fun restored(
            endpoint: WatchEndpoint,
            continuation: String?,
            status: Queue.Status,
        ): YouTubeQueue =
            YouTubeQueue(endpoint).also {
                it.continuation = continuation
                it.restoredStatus = status
            }

        /**
         * What a tap on one song from a shelf plays: that song's own radio, the same queue a tap
         * in Search gives, so what follows matches its language and mood.
         *
         * A shelf hands each song a link of its own, and on Home that link can point into a
         * personal mix of everything the listener plays (a Hindi song followed by English
         * ones), or come back with the song alone and nothing after it. Episodes keep their
         * link, which goes on through their show.
         */
        fun forSong(song: SongItem): YouTubeQueue =
            if (song.isEpisode) {
                YouTubeQueue(song.endpoint ?: WatchEndpoint(videoId = song.id), song.toMediaMetadata())
            } else {
                radio(song.toMediaMetadata())
            }

        /**
         * Creates a radio queue based on a song.
         * Explicitly requests the RDAMVM playlist to trigger automotive/radio mixing.
         */
        fun radio(song: MediaMetadata): YouTubeQueue {
            return YouTubeQueue(
                WatchEndpoint(
                    videoId = song.id,
                    playlistId = "RDAMVM${song.id}"
                ),
                song
            )
        }
    }
}
