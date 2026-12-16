/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback.queues

import com.blazify.music.db.entities.Song
import com.blazify.music.extensions.toMediaItem
import com.blazify.music.models.toMediaMetadata
import com.blazify.music.utils.LocalMusic

/**
 * What a tap on one song in a list of the listener's own past listening (History, the Yours
 * tab's rails) plays.
 *
 * Those lists are everything someone played — a Nepali sad song, a romantic song, a bhajan, an
 * instrumental — so playing on down the list after a tap on an old Hindi song gave exactly that.
 * A tap there means "this song", so it plays that song and its radio, as a tap in Search or on a
 * Home shelf does. With "Auto radio queue" off ([radio] false) it plays the list on from the
 * tapped song, as before. Songs on the phone and episodes have no radio and always play the list.
 *
 * Lists the listener put together (their playlists, Liked, Downloads, an album) are not for this:
 * they play in their own order.
 */
fun songTapQueue(
    title: String?,
    songs: List<Song>,
    index: Int,
    radio: Boolean,
): Queue {
    val tapped = songs.getOrNull(index)
    if (radio && tapped != null && !LocalMusic.isLocal(tapped.id) && !tapped.song.isEpisode) {
        return YouTubeQueue.radio(tapped.toMediaMetadata())
    }
    return ListQueue(title = title, items = songs.map { it.toMediaItem() }, startIndex = index.coerceAtLeast(0))
}
