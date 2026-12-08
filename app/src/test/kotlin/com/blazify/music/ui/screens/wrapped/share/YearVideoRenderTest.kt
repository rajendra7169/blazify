/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped.share

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Draws every theme of the Year in Music video at its key moments with real Android graphics.
 * It checks nothing crashes and that frames are not blank. Set YEARVIDEO_ART to a folder of
 * sample covers (tum_hi_ho.jpg, a_arijit.jpg, …) and YEARVIDEO_OUT to a folder to get the frames
 * as PNGs for a look.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class YearVideoRenderTest {
    private val art = System.getenv("YEARVIDEO_ART")?.let(::File)?.takeIf { it.isDirectory }
    private val out = System.getenv("YEARVIDEO_OUT")?.let(::File)?.apply { mkdirs() }

    private fun image(
        name: String,
        color: Int,
    ): Bitmap =
        art?.let { File(it, "$name.jpg") }?.takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }
            ?: createBitmap(600, 600).also {
                Canvas(it).drawRect(0f, 0f, 600f, 600f, Paint().apply { shader = LinearGradient(0f, 0f, 600f, 600f, color, 0xff111111.toInt(), Shader.TileMode.CLAMP) })
            }

    private fun line(
        text: String,
        start: Float,
        end: Float,
    ): VideoLine {
        val spans = Regex("\\S+").findAll(text).map { it.range }.toList()
        val total = spans.sumOf { it.last - it.first + 2 }
        var acc = 0
        return VideoLine(
            text,
            start,
            end,
            spans.map { r ->
                val a = start + (end - start) * acc / total
                acc += r.last - r.first + 2
                VideoWord(r.first, r.last + 1, a, start + (end - start) * acc / total)
            },
        )
    }

    private fun data(): YearVideoData {
        val s = Timeline.SONG
        val songs =
            listOf(
                VideoSong("a", "05", "Gulabi Aankhen", "Mohammed Rafi", image("gulabi", 0xffbc8c5d.toInt()), image("a_rafi", 0xff666666.toInt()), 0xffbc8c5d.toInt(), 61, emptyList(), 40_000, 200_000),
                VideoSong("b", "04", "Khai", "Bartika Eam Rai", image("bartika", 0xff55708a.toInt()), image("a_bartika", 0xff777777.toInt()), 0xff55708a.toInt(), 74, listOf(line("बिहानी सबेरै जुरुक्क उठेर दुगुर्छौ खै के लक्ष्य समात्न", s[1], s[1] + 3.3f)), 16_300, 240_000),
                VideoSong("c", "03", "Hataarindai", "Sajjan Raj Vaidya", image("hataarindai", 0xff876f61.toInt()), image("a_sajjan", 0xff888888.toInt()), 0xff876f61.toInt(), 88, listOf(line("कुन गीतको कुन बोलमा आफैलाई पहिल्याउँदै?", s[2], s[2] + 3.2f)), 48_780, 260_000),
                VideoSong("d", "02", "Blinding Lights", "The Weeknd", image("blinding_lights", 0xffb2640e.toInt()), image("a_weeknd", 0xff999999.toInt()), 0xffb2640e.toInt(), 103, listOf(line("No, I can't sleep until I feel your touch", s[3], s[3] + 3.2f)), 89_720, 200_000),
                VideoSong(
                    "e", "01", "Tum Hi Ho", "Arijit Singh", image("tum_hi_ho", 0xff437274.toInt()), image("a_arijit", 0xffaaaaaa.toInt()), 0xff437274.toInt(), 142,
                    listOf(line("Kyun ki tum hi ho", s[4], s[4] + 1.4f), line("Ab tum hi ho", s[4] + 1.5f, s[4] + 2.5f), line("Zindagi ab tum hi ho", s[4] + 2.6f, s[4] + 4.3f)),
                    48_220, 262_000,
                ),
            )
        val strings =
            VideoStrings(
                introYour = "Your 2026", introInMusic = "in music.", minutesLabel = "Minutes listened", days = "That's 33 days of sound.",
                songsPlayed = "songs played", artists = "artists", topSong = "Your top song", plays = { "$it plays this year" }, playsShort = { "$it plays" },
                artistOfYear = "Artist of the year", artistOfYearLine = { "$it was your artist of the year" }, title = "Rajendra's 2026",
                folio = "BLAZIFY — YEAR IN MUSIC", numbers = "THE NUMBERS", contents = "CONTENTS", number = { "NO. $it" },
                inThisIssue = "In this issue", issueFor = "Five songs, one year.", noLyrics = { "No synced lyrics for this one. It played $it times anyway." },
                recap = "48,213 minutes · 2,941 songs · 418 artists",
            )
        val logo = createBitmap(256, 256).also { Canvas(it).drawCircle(128f, 128f, 100f, Paint().apply { color = 0xffffa726.toInt() }) }
        return YearVideoData(2026, 48_213, 2_941, 418, "Arijit Singh", songs, strings, logo, logo)
    }

    @Test
    fun everyThemeDrawsEveryMoment() {
        val fonts = VideoFonts(ApplicationProvider.getApplicationContext())
        val d = data()
        val moments = floatArrayOf(1.2f, 3.9f, 7.6f, 11.6f, 15.6f, 19.6f, 21.3f, 24.6f, 26.4f, 29.6f)
        for (theme in YearVideoTheme.entries) {
            val scene = sceneFor(theme, d, fonts)
            for (t in moments) {
                val frame = scene.still(t, 540)
                val px = IntArray(frame.width * frame.height)
                frame.getPixels(px, 0, frame.width, 0, 0, frame.width, frame.height)
                assertTrue("$theme at $t is blank", px.distinct().size > 50)
                out?.let { dir -> File(dir, "${theme.name.lowercase()}_$t.png").outputStream().use { frame.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            }
        }
    }

    @Test
    fun timelineIsOrdered() {
        for (k in 0 until 5) {
            assertTrue(Timeline.moveStart(k) < Timeline.SONG[k])
            assertTrue(Timeline.songEnd(k) > Timeline.SONG[k])
            assertTrue(Timeline.audioEnd(k) > Timeline.audioStart(k))
        }
        assertTrue(Ease.expo(0.5f) in 0.8f..1f)
        assertTrue(Ease.sine(0.5f) in 0.45f..0.55f)
    }
}
