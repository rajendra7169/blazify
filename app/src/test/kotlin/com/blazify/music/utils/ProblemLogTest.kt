/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The log that goes out with a problem report must never carry links, tokens or addresses. */
class ProblemLogTest {
    @Test
    fun streamLinksAreCutOut() {
        val line = ProblemLog.scrub("Opening https://rr3---sn-abc.googlevideo.com/videoplayback?ip=27.34.1.2&sig=XYZ for song abc")
        assertEquals("Opening <link> for song abc", line)
    }

    @Test
    fun tokensAndEmailsAreCutOut() {
        val line = ProblemLog.scrub("visitor CgtBQkNERUZHSElKSyiA0YGqBjIKCgJOUBIEGgAgYw%3D%3D user someone@example.com")
        assertFalse(line, "example.com" in line)
        assertFalse(line, "CgtBQkNERUZHSElKSyiA0YGqBjIKCgJOUBIEGgAgYw" in line)
        assertTrue(line, "<email>" in line && "<token>" in line)
    }

    @Test
    fun ordinaryLinesStayReadable() {
        val line = "Player error occurred for dQw4w9WgXcQ: errorCode=2004, message=Source error"
        assertEquals(line, ProblemLog.scrub(line))
    }

    @Test
    fun oneLinePerEntry() {
        assertEquals("a b", ProblemLog.scrub("a\nb"))
    }
}
