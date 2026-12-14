/**
 * Blazify Project (C) 2026
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.db.entities

import androidx.compose.runtime.Immutable
import androidx.room.Embedded
import androidx.room.Junction
import androidx.room.Relation

@Immutable
data class SongWithStats(
    val id: String,
    val title: String,
    @Relation(
        entity = ArtistEntity::class,
        // Every column but cachedPageJson. That one holds a whole artist page, and a list of
        // songs reads a fresh copy of its artist row for each song: thousands of downloaded songs
        // by an artist whose page was opened once held thousands of copies of that page, enough to
        // run the app out of memory. Only the artist screen reads it, from the artist row itself.
        projection = ["id", "name", "thumbnailUrl", "channelId", "lastUpdateTime", "bookmarkedAt", "isLocal", "isPodcastChannel"],
        parentColumn = "id",               // Song's primary key column
        entityColumn = "id",               // Artist's primary key column
        associateBy = Junction(
            value = SortedSongArtistMap::class,  // Junction table for the many-to-many relationship
            parentColumn = "songId",            // Foreign key to the Song table
            entityColumn = "artistId"           // Foreign key to the Artist table
        )
    )
    val artists: List<ArtistEntity>,
    val thumbnailUrl: String,
    val artistName: String?,
    val songCountListened: Int,
    val timeListened: Long?,
    val isVideo: Boolean = false,
)
