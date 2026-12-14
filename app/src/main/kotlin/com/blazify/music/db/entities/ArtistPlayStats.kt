/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.db.entities

import androidx.compose.runtime.Immutable

/** How often, and for how long, someone has played an artist: read from the play history, not stored. */
@Immutable
data class ArtistPlayStats(
    val plays: Int,
    val playTime: Long,
)

/** An artist's place among all artists played in a span of time (1 = most listened), and their own time in it. */
@Immutable
data class ArtistRank(
    val playTime: Long,
    val place: Int,
)
