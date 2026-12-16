/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback.queues

import androidx.media3.common.MediaItem
import com.blazify.music.extensions.metadata

/**
 * Rules for the songs Blazify picks itself (a song's radio, autoplay, carrying on when a list
 * ends). Never applied to a list the listener chose: Liked, Downloads, a playlist, an album.
 */
object RadioPicks {
    /** Shorter than this, a pick after a full-length seed is a clip, not a song. */
    const val CLIP_MAX_SEC = 90

    /** The seed has to be at least this long for short picks to count as clips. */
    const val FULL_SONG_MIN_SEC = 120

    /** Fewer songs than this left after dropping clips: keep the clips rather than run dry. */
    const val MIN_LEFT = 5

    private const val TRENDING_VERSION = "trending version"

    /**
     * Radios fill up with "Trending Version" uploads — one-minute cuts of the hook made for
     * reels — after a full-length song (5 of 9 after "Tere Sang Yaara", 1:03–1:44).
     */
    fun isClip(
        title: String?,
        durationSec: Int?,
        seedDurationSec: Int,
    ): Boolean {
        if (title?.contains(TRENDING_VERSION, ignoreCase = true) == true) return true
        val length = durationSec ?: return false
        return seedDurationSec > FULL_SONG_MIN_SEC && length in 1 until CLIP_MAX_SEC
    }

    /**
     * [items] without clips ([isClip]), unless that leaves fewer than [MIN_LEFT]. [keep] marks
     * items that stay whatever they are (the song that was tapped).
     */
    fun <T> dropClips(
        items: List<T>,
        seedDurationSec: Int,
        title: (T) -> String?,
        durationSec: (T) -> Int?,
        keep: (T) -> Boolean = { false },
    ): List<T> {
        val kept = items.filter { keep(it) || !isClip(title(it), durationSec(it), seedDurationSec) }
        return if (kept.size == items.size || kept.size >= MIN_LEFT) kept else items
    }

    /**
     * [items] without songs already in [queued] and without repeats among themselves: a radio's
     * pages bring the same song again (one song 5 times in 197 rows).
     */
    fun <T> newOnly(
        items: List<T>,
        queued: Set<String>,
        id: (T) -> String,
    ): List<T> = items.filter { id(it) !in queued }.distinctBy(id)
}

/**
 * Songs Blazify (or YouTube's radio) picked, as opposed to a list someone chose: Liked, a
 * playlist, an album — including a YouTube playlist played through [YouTubeQueue].
 */
fun Queue.isBlazifyPick(): Boolean = this is YouTubeQueue && isMix

fun List<MediaItem>.dropRadioClips(seedDurationSec: Int): List<MediaItem> =
    RadioPicks.dropClips(this, seedDurationSec, { it.metadata?.title }, { it.metadata?.duration })

fun List<MediaItem>.newOnly(queued: Set<String>): List<MediaItem> = RadioPicks.newOnly(this, queued) { it.mediaId }

/** [Queue.Status] without clips; the song at [Queue.Status.mediaItemIndex] always stays. */
fun Queue.Status.dropRadioClips(seedDurationSec: Int): Queue.Status {
    if (items.isEmpty()) return this
    val start = items[mediaItemIndex.coerceIn(0, items.lastIndex)]
    val kept =
        RadioPicks.dropClips(
            items,
            seedDurationSec,
            { it.metadata?.title },
            { it.metadata?.duration },
            keep = { it === start },
        )
    if (kept.size == items.size) return this
    return copy(items = kept, mediaItemIndex = kept.indexOfFirst { it === start }.coerceAtLeast(0))
}

/**
 * [Queue.Status] with every song once. The song at [Queue.Status.mediaItemIndex] stays where it
 * is; another copy of it, or of a song before it, goes.
 */
fun Queue.Status.withoutRepeats(): Queue.Status {
    if (items.size < 2) return this
    val startIndex = mediaItemIndex.coerceIn(0, items.lastIndex)
    val start = items[startIndex]
    val seen = HashSet<String>()
    seen.add(start.mediaId)
    val kept = ArrayList<MediaItem>(items.size)
    items.forEachIndexed { i, item ->
        if (i == startIndex || seen.add(item.mediaId)) kept.add(item)
    }
    if (kept.size == items.size) return this
    return copy(items = kept, mediaItemIndex = kept.indexOfFirst { it === start }.coerceAtLeast(0))
}
