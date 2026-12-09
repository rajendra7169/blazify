/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.lyricvideo

import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.Paint
import android.graphics.Typeface
import androidx.palette.graphics.Palette
import com.blazify.music.ui.screens.wrapped.share.VideoFonts
import java.util.Locale

/** The fonts Your style offers: the ones the app carries, and ones every phone already has. */
enum class LyricFont { AUTO, CLEAN, TALL, NARROW, ELEGANT, CLASSIC, FANCY, HANDWRITTEN, PLAYFUL, CODE, TYPED }

/** What sits around the words so they read on any photo. */
enum class TextEffect { NONE, OUTLINE, BOX, SHADOW, GLOW }

/** How quickly each word makes its entrance. */
enum class TextPace(val k: Float) { SLOW(1.7f), NORMAL(1f), FAST(.55f) }

/** A colour treatment for the photos (and the cover's backdrop). */
enum class PhotoFilter { NONE, WARM, COOL, MONO, FADED, VIVID }

/** The frame's shape, as its height on the 1080-wide drawing. */
enum class VideoShape(val h: Float) { TALL(1920f), PORTRAIT(1350f), SQUARE(1080f) }

/** How much of the song a video covers: the lines picked, or a set length from the first. */
/** How long the video runs; CUSTOM is the part the person marked on the song ([ClipEdits.fromMs]–[ClipEdits.toMs]). */
enum class ClipLength(val ms: Long) { PICKED(0), S15(15_000), S30(30_000), S60(60_000), CUSTOM(0) }

/** Stands for "the colour from the song's cover" in [TextLook.highlight]. */
internal const val AUTO_COLOR = 0

/** Everything about how Your style looks. The same look always makes the same video. */
internal data class TextLook(
    val style: LyricTextStyle = LyricTextStyle.KARAOKE,
    val font: LyricFont = LyricFont.AUTO,
    val color: Int = 0xffffffff.toInt(),
    val highlight: Int = AUTO_COLOR,
    val effect: TextEffect = TextEffect.NONE,
    val pace: TextPace = TextPace.NORMAL,
    val place: TextPlace = TextPlace(),
    val filter: PhotoFilter = PhotoFilter.NONE,
    val vignette: Boolean = false,
    val grain: Boolean = false,
    val shape: VideoShape = VideoShape.TALL,
) {
    /** All of it, for the video's name and for keeping it between videos. */
    fun encode(): String =
        listOf(
            "1",
            style.name,
            font.name,
            Integer.toHexString(color),
            Integer.toHexString(highlight),
            effect.name,
            pace.name,
            String.format(Locale.US, "%.3f", place.x),
            String.format(Locale.US, "%.3f", place.y),
            String.format(Locale.US, "%.2f", place.scale),
            filter.name,
            if (vignette) "1" else "0",
            if (grain) "1" else "0",
            shape.name,
        ).joinToString(";")

    /** What the scene bakes in: all but where the words sit, which the preview moves live. */
    val bakedKey: String get() = copy(place = TextPlace(scale = place.scale)).encode()

    companion object {
        fun decode(s: String?): TextLook? {
            val p = s?.split(';') ?: return null
            if (p.size < 14 || p[0] != "1") return null
            return runCatching {
                TextLook(
                    style = LyricTextStyle.valueOf(p[1]),
                    font = LyricFont.valueOf(p[2]),
                    color = java.lang.Long.parseLong(p[3], 16).toInt(),
                    highlight = java.lang.Long.parseLong(p[4], 16).toInt(),
                    effect = TextEffect.valueOf(p[5]),
                    pace = TextPace.valueOf(p[6]),
                    place =
                        TextPlace(
                            p[7].toFloat().coerceIn(0f, 1f),
                            p[8].toFloat().coerceIn(0f, 1f),
                            p[9].toFloat().coerceIn(TextPlace.MIN_SCALE, TextPlace.MAX_SCALE),
                        ),
                    filter = PhotoFilter.valueOf(p[10]),
                    vignette = p[11] == "1",
                    grain = p[12] == "1",
                    shape = VideoShape.valueOf(p[13]),
                )
            }.getOrNull()
        }
    }
}

/**
 * Changes to the song's side of the video, for every look: how long it runs, the lyrics moved
 * earlier or later against the sound, and lines whose words were fixed (by the lyric's index).
 */
internal data class ClipEdits(
    val length: ClipLength = ClipLength.PICKED,
    val shiftMs: Int = 0,
    val texts: Map<Int, String> = emptyMap(),
    val fromMs: Long = 0,
    val toMs: Long = 0,
) {
    /** The part of the song the person marked, when they chose one. */
    val range get() = if (length == ClipLength.CUSTOM && toMs > fromMs) fromMs to toMs else null

    companion object {
        const val SHIFT_STEP = 100
        const val SHIFT_MAX = 1500
        const val RANGE_MIN = 5_000L
        const val RANGE_MAX = 60_000L
    }
}

/** Typefaces for [LyricFont], and which of the phone's own fonts this phone really has. */
internal object LyricFonts {
    private val system = HashMap<String, Typeface?>()

    /** Null for Auto: the text animation's own font. */
    fun typeface(
        f: LyricFont,
        fonts: VideoFonts,
    ): Typeface? =
        when (f) {
            LyricFont.AUTO -> null
            LyricFont.CLEAN -> fonts.dmSans
            LyricFont.TALL -> fonts.bigShoulders
            LyricFont.NARROW -> system("sans-serif-condensed", Typeface.BOLD)
            LyricFont.ELEGANT -> fonts.serif
            LyricFont.CLASSIC -> system("serif", Typeface.BOLD)
            LyricFont.FANCY -> fonts.fraunces
            LyricFont.HANDWRITTEN -> system("cursive", Typeface.BOLD)
            LyricFont.PLAYFUL -> system("casual", Typeface.NORMAL)
            LyricFont.CODE -> fonts.mono
            LyricFont.TYPED -> system("serif-monospace", Typeface.NORMAL)
        }

    /** The weight for the app's variable fonts; the phone's own come with theirs. */
    fun weight(f: LyricFont): Int? =
        when (f) {
            LyricFont.CLEAN, LyricFont.TALL -> 800
            LyricFont.FANCY -> 700
            else -> null
        }

    fun available(
        f: LyricFont,
        fonts: VideoFonts,
    ): Boolean = f == LyricFont.AUTO || typeface(f, fonts) != null

    /**
     * One of the phone's fonts, or null when it has none by that name. Some phones answer every
     * name with their own default, so a font that measures the same as the default counts as missing.
     */
    @Synchronized
    private fun system(
        name: String,
        style: Int,
    ): Typeface? =
        system.getOrPut("$name/$style") {
            val tf = Typeface.create(name, style)
            val plain = Typeface.create(Typeface.DEFAULT, style)
            if (tf === plain) return@getOrPut null
            val sample = "Blazify lyrics Mgw 0123"
            val a = Paint().apply { typeface = tf; textSize = 48f }.measureText(sample)
            val b = Paint().apply { typeface = plain; textSize = 48f }.measureText(sample)
            if (kotlin.math.abs(a - b) < .5f) null else tf
        }
}

/** The colour matrix of a photo filter, or null for none. */
internal fun PhotoFilter.matrix(): ColorMatrix? =
    when (this) {
        PhotoFilter.NONE -> null
        PhotoFilter.WARM ->
            ColorMatrix(
                floatArrayOf(
                    1.08f, 0f, 0f, 0f, 14f,
                    0f, 1.0f, 0f, 0f, 4f,
                    0f, 0f, .84f, 0f, -10f,
                    0f, 0f, 0f, 1f, 0f,
                ),
            )
        PhotoFilter.COOL ->
            ColorMatrix(
                floatArrayOf(
                    .9f, 0f, 0f, 0f, -6f,
                    0f, 1.0f, 0f, 0f, 2f,
                    0f, 0f, 1.12f, 0f, 14f,
                    0f, 0f, 0f, 1f, 0f,
                ),
            )
        PhotoFilter.MONO ->
            ColorMatrix().apply { setSaturation(0f) }.also { m ->
                m.postConcat(ColorMatrix(floatArrayOf(1.12f, 0f, 0f, 0f, -12f, 0f, 1.12f, 0f, 0f, -12f, 0f, 0f, 1.12f, 0f, -12f, 0f, 0f, 0f, 1f, 0f)))
            }
        PhotoFilter.FADED ->
            ColorMatrix().apply { setSaturation(.6f) }.also { m ->
                // Lifted blacks, softer whites, a little warmth: an old print.
                m.postConcat(ColorMatrix(floatArrayOf(.82f, 0f, 0f, 0f, 38f, 0f, .8f, 0f, 0f, 34f, 0f, 0f, .76f, 0f, 30f, 0f, 0f, 0f, 1f, 0f)))
            }
        PhotoFilter.VIVID ->
            ColorMatrix().apply { setSaturation(1.45f) }.also { m ->
                m.postConcat(ColorMatrix(floatArrayOf(1.08f, 0f, 0f, 0f, -10f, 0f, 1.08f, 0f, 0f, -10f, 0f, 0f, 1.08f, 0f, -10f, 0f, 0f, 0f, 1f, 0f)))
            }
    }

/**
 * A few colours that suit the pictures: the lively and soft colours of each photo (or the cover),
 * with near repeats dropped, the strongest first.
 */
internal fun swatches(
    pictures: List<Bitmap>,
    max: Int = 6,
): List<Int> {
    val found = ArrayList<Pair<Int, Int>>()
    pictures.take(10).forEach { b ->
        val p = runCatching { Palette.from(b).maximumColorCount(12).generate() }.getOrNull() ?: return@forEach
        listOfNotNull(p.vibrantSwatch, p.lightVibrantSwatch, p.darkVibrantSwatch, p.mutedSwatch, p.lightMutedSwatch, p.dominantSwatch)
            .forEach { s -> found += s.rgb or 0xff000000.toInt() to s.population }
    }
    val out = ArrayList<Int>()
    for ((c, _) in found.sortedByDescending { it.second }) {
        if (out.none { near(it, c) } && !near(c, 0xffffffff.toInt()) && !near(c, 0xff000000.toInt())) out += c
        if (out.size >= max) break
    }
    return out
}

private fun near(
    a: Int,
    b: Int,
): Boolean {
    val dr = (a shr 16 and 255) - (b shr 16 and 255)
    val dg = (a shr 8 and 255) - (b shr 8 and 255)
    val db = (a and 255) - (b and 255)
    return dr * dr + dg * dg + db * db < 60 * 60
}

/** True for colours light enough that dark goes around them. */
internal fun isLight(color: Int): Boolean {
    val r = (color shr 16 and 255) / 255f
    val g = (color shr 8 and 255) / 255f
    val b = (color and 255) / 255f
    return .299f * r + .587f * g + .114f * b > .6f
}
