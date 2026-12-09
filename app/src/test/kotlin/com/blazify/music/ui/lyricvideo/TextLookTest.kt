/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.lyricvideo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TextLookTest {
    private val picked =
        TextLook(
            style = LyricTextStyle.NEON,
            font = LyricFont.HANDWRITTEN,
            color = 0xff112233.toInt(),
            highlight = 0xffff5c93.toInt(),
            effect = TextEffect.BOX,
            pace = TextPace.SLOW,
            place = TextPlace(.3f, .7f, 1.25f),
            filter = PhotoFilter.FADED,
            vignette = true,
            grain = true,
            shape = VideoShape.SQUARE,
        )

    @Test
    fun aKeptStyleComesBackTheSame() {
        assertEquals(picked, TextLook.decode(picked.encode()))
        assertEquals(TextLook(), TextLook.decode(TextLook().encode()))
    }

    @Test
    fun somethingUnreadableIsIgnored() {
        assertNull(TextLook.decode(null))
        assertNull(TextLook.decode(""))
        assertNull(TextLook.decode("2;KARAOKE"))
        assertNull(TextLook.decode(picked.encode().replace("NEON", "SPARKLE")))
    }

    @Test
    fun movingTheWordsDoesNotRemakeTheScene() {
        val moved = picked.copy(place = picked.place.copy(x = .6f, y = .2f))
        assertEquals(picked.bakedKey, moved.bakedKey)
        assertNotEquals(picked.encode(), moved.encode())
        assertNotEquals(picked.bakedKey, picked.copy(place = picked.place.copy(scale = 1.3f)).bakedKey)
    }

    @Test
    fun everyChoiceMakesItsOwnVideo() {
        val a = LyricSpec(LyricVideoLook.CUSTOM, picked)
        assertEquals(a.id, LyricSpec(LyricVideoLook.CUSTOM, picked.copy()).id)
        assertNotEquals(a.id, LyricSpec(LyricVideoLook.CUSTOM, picked.copy(effect = TextEffect.OUTLINE)).id)
        assertNotEquals(a.id, LyricSpec(LyricVideoLook.CUSTOM, picked.copy(shape = VideoShape.TALL)).id)
        assertEquals(1080f, a.frameH)
        assertEquals(1920f, LyricSpec(LyricVideoLook.COVER, picked).frameH)
    }
}
