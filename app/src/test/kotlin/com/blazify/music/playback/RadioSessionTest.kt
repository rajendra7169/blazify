/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback

import com.blazify.music.playback.queues.RadioSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class RadioSessionTest {
    /** A tap on "Ole Ole": its radio is the queue, so its seed's radio has already run. */
    private fun oleOleRadio(): RadioSession =
        RadioSession(seedId = "oleOle", seedDurationSec = 300).apply {
            noteQueued(listOf("oleOle", "kumarSanu1", "uditAlka2", "abhijeet3"), fromRadioOf = "oleOle")
            noteRadioStarted("oleOle")
        }

    @Test
    fun `the refill never starts from the last queued song`() {
        val session = oleOleRadio()
        // Nothing heard through yet: only the seed is left, even though its radio already ran.
        assertEquals(listOf("oleOle"), session.anchorsToTry(exclude = setOf("kumarSanu1", "abhijeet3")))
        session.notePlayed("abhijeet3")
        // The last queued song is not an anchor even after it was heard.
        assertFalse("abhijeet3" in session.anchorsToTry(exclude = setOf("abhijeet3")))
    }

    @Test
    fun `a song heard through from the seed's radio comes before the used seed`() {
        val session = oleOleRadio()
        session.notePlayed("kumarSanu1")
        session.notePlayed("uditAlka2")
        assertEquals(listOf("uditAlka2", "kumarSanu1", "oleOle"), session.anchorsToTry(exclude = setOf("abhijeet3")))
    }

    @Test
    fun `anchors closer to the seed win over newer ones further away`() {
        val session = oleOleRadio()
        session.notePlayed("kumarSanu1")
        session.noteRadioStarted("kumarSanu1")
        // Second radio, one more step away from the seed.
        session.noteQueued(listOf("farAway1", "farAway2"), fromRadioOf = "kumarSanu1")
        assertEquals(2, session.generationOf("farAway1"))
        session.notePlayed("farAway1")
        session.notePlayed("uditAlka2")
        // uditAlka2 (1 radio from the seed) before farAway1 (2), though farAway1 played first.
        session.notePlayed("farAway1")
        assertEquals("uditAlka2", session.anchorsToTry().first())
        assertEquals(listOf("uditAlka2", "farAway1", "oleOle", "kumarSanu1"), session.anchorsToTry())
    }

    @Test
    fun `a liked song goes before other songs as close to the seed`() {
        val session = oleOleRadio()
        session.notePlayed("kumarSanu1")
        session.notePlayed("uditAlka2")
        session.noteLiked("kumarSanu1")
        assertEquals("kumarSanu1", session.anchorsToTry().first())
    }

    @Test
    fun `a list the listener chose starts from the tapped song when nothing was heard`() {
        val session = RadioSession("tapped")
        session.noteQueued(listOf("a", "tapped", "b"), fromRadioOf = null)
        assertEquals(listOf("tapped"), session.anchorsToTry(exclude = setOf("tapped", "b")))
    }

    @Test
    fun `a song keeps the generation it first came with`() {
        val session = oleOleRadio()
        session.noteQueued(listOf("kumarSanu1"), fromRadioOf = null)
        assertEquals(1, session.generationOf("kumarSanu1"))
        assertEquals(0, session.generationOf("oleOle"))
        assertEquals(RadioSession.UNKNOWN_GENERATION, session.generationOf("neverSeen"))
    }

    /**
     * Today's bug, replayed: three refills, each from the last queued song, walk away from the
     * seed one radio at a time. With anchors every refill comes from a song one radio from the seed.
     */
    @Test
    fun `three refills stay one radio from the seed`() {
        val session = oleOleRadio()
        var lastQueued = "abhijeet3"
        repeat(3) { refill ->
            // The listener hears every song so far through.
            listOf("kumarSanu1", "uditAlka2", "abhijeet3").forEach(session::notePlayed)
            val anchor = session.anchorsToTry(exclude = setOf(lastQueued)).first()
            assertEquals("refill $refill", 1, session.generationOf(anchor))
            session.noteRadioStarted(anchor)
            val added = (1..3).map { "r${refill}_$it" }
            session.noteQueued(added, fromRadioOf = anchor)
            lastQueued = added.last()
        }
    }
}
