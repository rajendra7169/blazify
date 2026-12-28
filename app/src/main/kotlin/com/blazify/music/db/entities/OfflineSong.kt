/**
 * Blazify Project (C) 2026
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.db.entities

/**
 * The small amount of song data needed to continue playback from cached audio.
 * Keeping this separate from [Song] avoids loading Room's artist, album and format
 * relations for every cached song during offline queue recovery.
 */
data class OfflineSong(
    val id: String,
    val title: String,
    val duration: Int,
    val thumbnailUrl: String?,
    val albumId: String?,
    val albumName: String?,
    val contentLength: Long?,
    val explicit: Boolean,
    val isEpisode: Boolean,
    val uploadEntityId: String?,
    val artistIds: String?,
    val artistName: String?,
)
