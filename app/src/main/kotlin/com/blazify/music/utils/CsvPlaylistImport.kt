package com.blazify.music.utils

import com.blazify.music.db.entities.Song
import com.blazify.innertube.models.SongItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

data class CsvPlaylistMatch(
    val source: Song,
    val matched: SongItem,
)

data class CsvPlaylistImportSummary(
    val total: Int,
    val matches: List<CsvPlaylistMatch>,
    val notFound: List<Song>,
    val failed: List<Song>,
)

/** Resolves CSV tracks without treating a failed network request as a completed match. */
internal suspend fun resolveCsvPlaylistSongs(
    songs: List<Song>,
    maxConcurrentSearches: Int = 4,
    onProgress: (Int, Song) -> Unit = { _, _ -> },
    search: suspend (Song) -> Result<SongItem?>,
): CsvPlaylistImportSummary = withContext(Dispatchers.IO) {
    if (songs.isEmpty()) return@withContext CsvPlaylistImportSummary(0, emptyList(), emptyList(), emptyList())

    val resolved = ConcurrentHashMap<Int, Result<SongItem?>>()
    val completed = AtomicInteger(0)

    suspend fun searchBatch(indices: List<Int>, concurrency: Int, reportProgress: Boolean) = coroutineScope {
        val semaphore = Semaphore(concurrency.coerceAtLeast(1))
        indices.map { index ->
            async {
                semaphore.withPermit {
                    resolved[index] = try {
                        search(songs[index])
                    } catch (error: Exception) {
                        if (error is CancellationException) throw error
                        Result.failure(error)
                    }
                    if (reportProgress) onProgress((completed.incrementAndGet() * 100) / songs.size, songs[index])
                }
            }
        }.awaitAll()
    }

    searchBatch(songs.indices.toList(), maxConcurrentSearches, reportProgress = true)

    // Retry only transport/search failures, at a lower rate to avoid repeating a burst that was
    // rejected by the service. A successful search with no acceptable match is not retried.
    val failedIndices = songs.indices.filter { resolved[it]?.isFailure == true }
    if (failedIndices.isNotEmpty()) {
        delay(500)
        searchBatch(failedIndices, (maxConcurrentSearches / 2).coerceAtLeast(1), reportProgress = false)
    }

    val matches = mutableListOf<CsvPlaylistMatch>()
    val notFound = mutableListOf<Song>()
    val failed = mutableListOf<Song>()
    songs.forEachIndexed { index, song ->
        when (val result = resolved[index]) {
            null -> failed.add(song)
            else -> result.fold(
                onSuccess = { item -> if (item == null) notFound.add(song) else matches.add(CsvPlaylistMatch(song, item)) },
                onFailure = { failed.add(song) },
            )
        }
    }
    CsvPlaylistImportSummary(songs.size, matches, notFound, failed)
}
