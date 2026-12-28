package com.blazify.music.utils

import com.blazify.innertube.models.Artist
import com.blazify.innertube.models.SongItem
import com.blazify.music.db.entities.ArtistEntity
import com.blazify.music.db.entities.Song
import com.blazify.music.db.entities.SongEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap

class CsvPlaylistImportTest {
    @Test
    fun `retries failed searches and separates missing tracks from failures`() = runBlocking {
        val songs = listOf(song("Found"), song("Missing"), song("Retry"), song("Still failing"))
        val attempts = ConcurrentHashMap<String, Int>()

        val summary = resolveCsvPlaylistSongs(songs, maxConcurrentSearches = 2) { source ->
            val title = source.song.title
            val attempt = attempts.merge(title, 1, Int::plus)!!
            when (title) {
                "Missing" -> Result.success(null)
                "Retry" -> if (attempt == 1) Result.failure(IllegalStateException("temporary")) else Result.success(item(title))
                "Still failing" -> Result.failure(IllegalStateException("unavailable"))
                else -> Result.success(item(title))
            }
        }

        assertEquals(4, summary.total)
        assertEquals(listOf("Found", "Retry"), summary.matches.map { it.source.song.title })
        assertEquals(listOf("Missing"), summary.notFound.map { it.song.title })
        assertEquals(listOf("Still failing"), summary.failed.map { it.song.title })
        assertEquals(2, attempts["Retry"])
        assertEquals(2, attempts["Still failing"])
        assertEquals(1, attempts["Missing"])
        assertTrue(summary.matches.all { it.matched.id.isNotBlank() })
    }

    private fun song(title: String) =
        Song(
            song = SongEntity(id = "source-$title", title = title),
            artists = listOf(ArtistEntity(id = "artist-$title", name = "Artist")),
        )

    private fun item(title: String) =
        SongItem(
            id = "matched-$title",
            title = title,
            artists = listOf(Artist("Artist", null)),
            thumbnail = "",
        )
}
