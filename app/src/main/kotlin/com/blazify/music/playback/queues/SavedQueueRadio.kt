/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback.queues

import com.blazify.innertube.models.WatchEndpoint
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The radio behind the saved queue, kept in a small file next to it so a restart can go on
 * paging the same radio instead of a plain list whose end re-seeds from its last song.
 *
 * A file of its own rather than more fields in the saved queue: that one is Java-serialized,
 * and a changed class shape makes every saved queue unreadable after an update.
 * [firstId] and [count] tie it to the saved queue it was written with; a mismatch means it
 * belongs to another one and is ignored.
 */
@Serializable
data class SavedQueueRadio(
    val firstId: String,
    val count: Int,
    val videoId: String? = null,
    val playlistId: String? = null,
    val playlistSetVideoId: String? = null,
    val params: String? = null,
    val index: Int? = null,
    val continuation: String? = null,
    val session: SavedRadioSession? = null,
) {
    val endpoint: WatchEndpoint?
        get() =
            if (videoId == null && playlistId == null) {
                null
            } else {
                WatchEndpoint(
                    videoId = videoId,
                    playlistId = playlistId,
                    playlistSetVideoId = playlistSetVideoId,
                    params = params,
                    index = index,
                )
            }

    fun belongsTo(itemIds: List<String>): Boolean = itemIds.size == count && itemIds.firstOrNull() == firstId

    fun encode(): String = json.encodeToString(this)

    companion object {
        const val FILE_NAME = "persistent_radio.json"

        private val json = Json { ignoreUnknownKeys = true }

        fun decode(text: String): SavedQueueRadio? = runCatching { json.decodeFromString<SavedQueueRadio>(text) }.getOrNull()

        /** What to save for a queue of [itemIds]; null when there is nothing worth keeping. */
        fun of(
            itemIds: List<String>,
            queue: Queue,
            session: RadioSession?,
        ): SavedQueueRadio? {
            val first = itemIds.firstOrNull() ?: return null
            val youTube = queue as? YouTubeQueue
            if (youTube == null && session == null) return null
            val endpoint = youTube?.savedEndpoint
            return SavedQueueRadio(
                firstId = first,
                count = itemIds.size,
                videoId = endpoint?.videoId,
                playlistId = endpoint?.playlistId,
                playlistSetVideoId = endpoint?.playlistSetVideoId,
                params = endpoint?.params,
                index = endpoint?.index,
                continuation = youTube?.savedContinuation,
                session = session?.save(keep = itemIds.toHashSet()),
            )
        }
    }
}

@Serializable
data class SavedRadioSession(
    val seedId: String,
    val seedDurationSec: Int = -1,
    /** Song id → radios from the seed, for the songs still in the queue. */
    val generations: Map<String, Int> = emptyMap(),
    val anchors: List<SavedAnchor> = emptyList(),
    /** Songs whose radio already ran, oldest first. */
    val radiosStarted: List<String> = emptyList(),
)

@Serializable
data class SavedAnchor(
    val id: String,
    val liked: Boolean = false,
    val lastPlayed: Long = 0,
)
