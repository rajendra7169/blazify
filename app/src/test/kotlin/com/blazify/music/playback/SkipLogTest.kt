/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SkipLogTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun skip(n: Int) = SkipEntry(songId = "s$n", artistIds = listOf("a$n"), at = n.toLong(), playedMs = 1_000L * n, queueIndex = n)

    @Test
    fun `skips are kept in order and read back`() {
        val log = SkipLog(folder.root.resolve(SkipLog.FILE_NAME))
        log.record(skip(1))
        log.record(skip(2))
        assertEquals(listOf(skip(1), skip(2)), log.read())
    }

    @Test
    fun `only the newest skips are kept`() {
        val log = SkipLog(folder.root.resolve(SkipLog.FILE_NAME), cap = 3)
        (1..5).forEach { log.record(skip(it)) }
        assertEquals(listOf("s3", "s4", "s5"), log.read().map { it.songId })
    }

    @Test
    fun `a damaged file starts a fresh list`() {
        val file = folder.root.resolve(SkipLog.FILE_NAME)
        file.writeText("{not json")
        val log = SkipLog(file)
        assertEquals(emptyList<SkipEntry>(), log.read())
        log.record(skip(7))
        assertEquals(listOf("s7"), log.read().map { it.songId })
    }
}
