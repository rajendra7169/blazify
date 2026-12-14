/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.db.entities

/** A song's cover and when it was downloaded, as stored (milliseconds), for picking the newest few. */
data class CoverWithDate(
    val thumbnailUrl: String,
    val dateDownload: Long,
)
