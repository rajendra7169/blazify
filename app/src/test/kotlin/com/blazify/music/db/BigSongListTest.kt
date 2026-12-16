/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.blazify.music.db.entities.ArtistEntity
import com.blazify.music.db.entities.SongArtistMap
import com.blazify.music.db.entities.SongEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime

/**
 * Thousands of downloaded songs by one artist whose page was opened once. Every song in a list
 * used to come with its own copy of that saved page, which ran a phone out of memory (#70).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BigSongListTest {
    private lateinit var internal: InternalDatabase
    private lateinit var database: MusicDatabase

    private val page = "x".repeat(PAGE_SIZE)

    @Before
    fun setUp() {
        internal =
            Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), InternalDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        database = MusicDatabase(internal)
        internal.runInTransaction {
            database.insert(ArtistEntity(id = "artist", name = "Sun Ra", cachedPageJson = page))
            val now = LocalDateTime.now()
            repeat(SONGS) { i ->
                database.insert(
                    SongEntity(
                        id = "song$i",
                        title = "Song $i",
                        isDownloaded = true,
                        dateDownload = now.plusSeconds(i.toLong()),
                        liked = true,
                        likedDate = now,
                        thumbnailUrl = "https://example.com/$i.jpg",
                    ),
                )
                database.insert(SongArtistMap(songId = "song$i", artistId = "artist", position = 0))
            }
        }
    }

    @After
    fun tearDown() = internal.close()

    @Test
    fun `a list of downloaded songs holds no copies of the artist page`() = runBlocking {
        val songs = database.downloadedSongsByCreateDateAsc().first()
        assertEquals(SONGS, songs.size)
        assertEquals("Sun Ra", songs.first().artists.single().name)
        val heldChars = songs.sumOf { song -> song.artists.sumOf { it.cachedPageJson?.length ?: 0 } }
        println("Downloaded list of ${songs.size} songs holds $heldChars characters of artist pages")
        assertEquals(0, heldChars)
    }

    @Test
    fun `the artist screen still finds the saved page`() = runBlocking {
        assertEquals(page, database.artist("artist").first()?.artist?.cachedPageJson)
    }

    @Test
    fun `the library cards get their count and four covers`() = runBlocking {
        assertEquals(SONGS, database.likedSongsCount().first())
        assertEquals(4, database.downloadedSongThumbnails().first().size)
        assertEquals(
            listOf("https://example.com/${SONGS - 1}.jpg", "https://example.com/${SONGS - 2}.jpg"),
            database.newestDownloadCovers(List(SONGS) { "song$it" }, limit = 2),
        )
    }

    private companion object {
        const val SONGS = 2000
        const val PAGE_SIZE = 30_000
    }
}
