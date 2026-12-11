/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.whatsnew.demos

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import com.blazify.music.R
import java.util.Locale

/** A few of the new languages, in different scripts. */
private val TAGS = listOf("sv", "ta", "fa", "ml", "fi", "pa")

/** The ones the finger picks, as places in [TAGS]. */
private val PICKS = listOf(1, 2, 3)

/** One language as the app shows it: its own name, and Home's words in it. */
private class Sample(
    val name: String,
    val greeting: String,
    val home: String,
    val search: String,
    val library: String,
)

/**
 * App language: the list of languages in their own names, a finger picks Tamil, then Persian,
 * then Malayalam, and the little Home beside it switches to each, with the app's real words.
 */
@Composable
internal fun LanguagesDemo(
    playing: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val measurer = rememberTextMeasurer()
    val heading = stringResource(R.string.app_language)
    val homeIcon = painterResource(R.drawable.home_filled)
    val searchIcon = painterResource(R.drawable.search)
    val libraryIcon = painterResource(R.drawable.library_music_outlined)
    val samples =
        remember(context) {
            TAGS.map { tag ->
                val locale = Locale.forLanguageTag(tag)
                val config = Configuration(context.resources.configuration).apply { setLocale(locale) }
                val res = context.createConfigurationContext(config).resources
                Sample(
                    name = locale.getDisplayName(locale).replaceFirstChar { it.titlecase(locale) },
                    greeting = res.getString(R.string.home_greeting_afternoon).replace("\n", " "),
                    home = res.getString(R.string.home),
                    search = res.getString(R.string.search),
                    library = res.getString(R.string.filter_library),
                )
            }
        }
    DemoCanvas(loopMs = 6600, stillAt = 0.62f, playing = playing, modifier = modifier) { t, c ->
        inDesignBox { u ->
            // Which pick is showing: each holds a third of the story.
            val stage = when {
                t < 0.30f -> -1
                t < 0.55f -> 0
                t < 0.80f -> 1
                t < 0.96f -> 2
                else -> -1
            }
            val chosen = if (stage < 0) 0 else PICKS[stage]

            // The list.
            text(measurer, heading, 14f, 4f, 11f, c.ink, u, bold = true, maxWidth = 130f)
            samples.forEachIndexed { i, s ->
                val y = 22f + i * 18f
                val on = i == chosen
                if (on) pill(c.control, 8f, y - 1f, 132f, 17f, u, radius = 6f)
                drawCircle(
                    (if (on) c.accent else c.inkSoft),
                    5f * u,
                    Offset(20f * u, (y + 7.5f) * u),
                    style = Stroke(1.4f * u),
                )
                if (on) drawCircle(c.accent, 2.6f * u, Offset(20f * u, (y + 7.5f) * u))
                text(measurer, s.name, 32f, y + 1.5f, 9f, if (on) c.onControl else c.ink, u, bold = on, maxWidth = 104f)
            }

            // A little Home in the chosen language.
            val s = samples[chosen]
            val switch = when (stage) {
                0 -> seg(t, 0.30f, 0.36f)
                1 -> seg(t, 0.55f, 0.61f)
                2 -> seg(t, 0.80f, 0.86f)
                else -> 1f
            }
            val fadeIn = ease(switch)
            val px = 158f
            drawRoundRect(c.raised, Offset(px * u, 4f * u), Size(112f * u, 124f * u), CornerRadius(12f * u))
            drawRoundRect(
                Brush.linearGradient(listOf(c.accent, c.artEnd), Offset((px + 6f) * u, 14f * u), Offset((px + 106f) * u, 60f * u)),
                Offset((px + 6f) * u, 12f * u),
                Size(100f * u, 46f * u),
                CornerRadius(9f * u),
            )
            text(measurer, s.greeting, px + 12f, 18f, 10f, c.onAccent.fade(fadeIn), u, bold = true, maxWidth = 88f, lines = 2)
            for (row in 0 until 2) {
                cover(c, row, null, px + 8f, 66f + row * 18f, 14f, 3f, u)
                pill(c.inkSoft.fade(0.5f), px + 27f, 69f + row * 18f, 54f, 3.5f, u)
                pill(c.inkSoft.fade(0.3f), px + 27f, 75f + row * 18f, 36f, 3f, u)
            }
            val tabs = listOf(homeIcon to s.home, searchIcon to s.search, libraryIcon to s.library)
            tabs.forEachIndexed { i, (painter, label) ->
                val cx = px + 20f + i * 36f
                if (i == 0) pill(c.control, cx - 10f, 104f, 20f, 11f, u)
                icon(painter, cx, 109.5f, 8f, if (i == 0) c.onControl else c.inkSoft, u)
                centredText(measurer, label, cx, 121f, 6.2f, c.ink.fade(fadeIn), u, bold = i == 0)
            }

            // The finger picks each language in turn.
            val target = if (stage < 0) PICKS[0] else PICKS[stage]
            val from = if (stage <= 0) 260f to 120f else 74f to (22f + PICKS[stage - 1] * 18f + 7.5f)
            val moveStart = when (stage) {
                0, -1 -> 0.18f
                1 -> 0.47f
                else -> 0.72f
            }
            val k = ease(seg(t, moveStart, moveStart + 0.07f))
            val tapStart = moveStart + 0.08f
            finger(
                c,
                cx = mix(from.first, 74f, k),
                cy = mix(from.second, 22f + target * 18f + 7.5f, k),
                visible = seg(t, 0.16f, 0.19f) * (1f - seg(t, 0.90f, 0.95f)),
                tap = seg(t, tapStart, tapStart + 0.05f),
                u = u,
            )
        }
    }
}
