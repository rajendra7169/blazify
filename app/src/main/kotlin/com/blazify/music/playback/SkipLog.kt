/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/** One song the listener left before half a minute was up. */
@Serializable
data class SkipEntry(
    val songId: String,
    val artistIds: List<String> = emptyList(),
    /** When, in milliseconds since 1970. */
    val at: Long,
    /** How far into the song the listener was. */
    val playedMs: Long,
    /** Where the song sat in the queue. */
    val queueIndex: Int,
    /** The song the queue started from, when known. */
    val seedId: String? = null,
)

/**
 * The last [cap] skips, kept in a small file of their own (no database change) so a later
 * version can steer the queue away from what the listener keeps skipping. Nothing reads it yet.
 */
class SkipLog(
    private val file: File,
    private val cap: Int = DEFAULT_CAP,
) {
    private val json = Json { ignoreUnknownKeys = true }

    @Synchronized
    fun read(): List<SkipEntry> =
        runCatching {
            if (!file.exists()) emptyList() else json.decodeFromString<List<SkipEntry>>(file.readText())
        }.getOrDefault(emptyList())

    @Synchronized
    fun record(entry: SkipEntry) {
        val all = appendCapped(read(), entry, cap)
        // Through a temporary file, so a kill mid-write can't leave half a list behind.
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(json.encodeToString(all))
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }

    companion object {
        const val DEFAULT_CAP = 500
        const val FILE_NAME = "queue_skips.json"

        /** Played less than this before moving on to another song, a song counts as skipped. */
        const val SKIP_BEFORE_MS = 30_000L

        fun appendCapped(
            list: List<SkipEntry>,
            entry: SkipEntry,
            cap: Int,
        ): List<SkipEntry> = (list + entry).takeLast(cap.coerceAtLeast(1))
    }
}
