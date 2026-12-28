/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.blazify.music.db.entities.PlaylistEntity
import com.blazify.music.db.entities.PlaylistSongMap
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlaylistPositionTest {
    private lateinit var internal: InternalDatabase
    private lateinit var database: MusicDatabase

    @Before
    fun setUp() {
        internal =
            Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), InternalDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        database = MusicDatabase(internal)
    }

    @After
    fun tearDown() = internal.close()

    @Test
    fun `removing one duplicated position keeps the remaining playlist cover`() = runBlocking {
        val playlist = PlaylistEntity(id = "imported", name = "Imported CSV", isLocal = true)
        database.insert(playlist)
        repeat(5) { index ->
            database.insert(
                SongEntity(
                    id = "song$index",
                    title = "Song $index",
                    thumbnailUrl = "https://example.com/$index.jpg",
                ),
            )
            // Old CSV imports could assign every row position 0.
            database.insert(PlaylistSongMap(playlistId = playlist.id, songId = "song$index", position = 0))
        }

        val duplicatePositionRows = database.orderedPlaylistSongMaps(playlist.id)
        database.removePlaylistSongs(listOf(duplicatePositionRows.first()))

        val remaining = database.playlist(playlist.id).first()!!
        assertEquals(4, remaining.songCount)
        assertEquals(
            setOf(
                "https://example.com/1.jpg",
                "https://example.com/2.jpg",
                "https://example.com/3.jpg",
                "https://example.com/4.jpg",
            ),
            remaining.thumbnails.toSet(),
        )
        assertEquals(listOf(0, 1, 2, 3), database.orderedPlaylistSongMaps(playlist.id).map { it.position })
    }
}
