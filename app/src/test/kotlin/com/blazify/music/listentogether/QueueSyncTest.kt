package com.blazify.music.listentogether

import org.junit.Assert.assertEquals
import org.junit.Test

class QueueSyncTest {
    @Test
    fun upcomingQueueNeverReplacesCurrentTrack() {
        val current = TrackInfo(id = "current", title = "Current", artist = "Artist", duration = 1L)
        val suggested = TrackInfo(id = "suggested", title = "Suggested", artist = "Artist", duration = 1L)
        val later = TrackInfo(id = "later", title = "Later", artist = "Artist", duration = 1L)

        val queue = canonicalPlaybackQueue(current, listOf(suggested, later))

        assertEquals(listOf("current", "suggested", "later"), queue.map { it.id })
    }

    @Test
    fun canonicalQueueRemovesCurrentAndDuplicateUpcomingEntries() {
        val current = TrackInfo(id = "current", title = "Current", artist = "Artist", duration = 1L)
        val next = TrackInfo(id = "next", title = "Next", artist = "Artist", duration = 1L)

        val queue = canonicalPlaybackQueue(current, listOf(current, next, next))

        assertEquals(listOf("current", "next"), queue.map { it.id })
    }

    @Test
    fun outgoingQueueExcludesPlaybackHistoryAndCurrentItem() {
        val queue = listOf("played", "current", "suggested", "later")

        assertEquals(listOf("suggested", "later"), upcomingQueueItems(queue, currentIndex = 1))
        assertEquals(emptyList<String>(), upcomingQueueItems(queue, currentIndex = -1))
    }

    @Test
    fun mergePendingSyncPreservesPlayCommandForSameTrack() {
        val nextTrack = TrackInfo(id = "next", title = "Next", artist = "Artist", duration = 180000L)
        val playArrivedEarly =
            SyncStatePayload(
                currentTrack = nextTrack,
                isPlaying = true,
                position = 250L,
                lastUpdate = 12345L,
                revision = 5L,
            )

        val merged =
            mergePendingSyncOnTrackLoad(
                existingPending = playArrivedEarly,
                currentTrack = nextTrack,
                defaultIsPlaying = false,
                defaultPosition = 0L,
                defaultLastUpdate = 0L,
            )

        assertEquals(true, merged.isPlaying)
        assertEquals(250L, merged.position)
        assertEquals(5L, merged.revision)
    }

    @Test
    fun mergePendingSyncUsesDefaultsWhenExistingIsForDifferentTrack() {
        val oldTrack = TrackInfo(id = "old", title = "Old", artist = "Artist", duration = 180000L)
        val nextTrack = TrackInfo(id = "next", title = "Next", artist = "Artist", duration = 180000L)
        val stalePending =
            SyncStatePayload(
                currentTrack = oldTrack,
                isPlaying = true,
                position = 5000L,
                lastUpdate = 10000L,
            )

        val merged =
            mergePendingSyncOnTrackLoad(
                existingPending = stalePending,
                currentTrack = nextTrack,
                defaultIsPlaying = false,
                defaultPosition = 0L,
                defaultLastUpdate = 0L,
            )

        assertEquals("next", merged.currentTrack?.id)
        assertEquals(false, merged.isPlaying)
        assertEquals(0L, merged.position)
    }

    @Test
    fun adminTrackActionMarkersAreRecognizedDistinctlyFromNormalSuggestions() {
        assertEquals(true, AdminTrackActions.isAdminAction(AdminTrackActions.PLAY))
        assertEquals(true, AdminTrackActions.isAdminAction(AdminTrackActions.PLAY_NEXT))
        assertEquals(true, AdminTrackActions.isAdminAction(AdminTrackActions.ADD_TO_QUEUE))
        assertEquals(true, AdminTrackActions.isAdminAction(AdminTrackActions.TOGGLE_PLAY_PAUSE))
        assertEquals(true, AdminTrackActions.isAdminAction(AdminTrackActions.SKIP_NEXT))
        assertEquals(true, AdminTrackActions.isAdminAction(AdminTrackActions.SKIP_PREV))
        assertEquals(false, AdminTrackActions.isAdminAction("Alice"))
        assertEquals(false, AdminTrackActions.isAdminAction(null))
    }
}
