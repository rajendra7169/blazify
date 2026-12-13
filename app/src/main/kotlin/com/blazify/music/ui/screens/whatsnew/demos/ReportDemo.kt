/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.whatsnew.demos

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import com.blazify.music.BuildConfig
import com.blazify.music.R

/** The choice the finger makes, as a place in the list of kinds. */
private const val PICK = 2

/**
 * Report a problem as it is: What's wrong? with its five one-tap choices, a finger picks
 * "Stops or skips by itself", what is sent appears under it, then Copy it to the clipboard
 * and the note that nothing else is needed.
 */
@Composable
internal fun ReportDemo(
    playing: Boolean,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val bug = painterResource(R.drawable.bug_report)
    val title = stringResource(R.string.report_problem)
    val what = stringResource(R.string.report_problem_what)
    val kinds =
        listOf(
            stringResource(R.string.report_kind_no_sound),
            stringResource(R.string.report_kind_wont_play),
            stringResource(R.string.report_kind_stops),
            stringResource(R.string.report_kind_crash),
            stringResource(R.string.report_kind_other),
        )
    val copy = stringResource(R.string.report_problem_copy)
    val email = stringResource(R.string.report_problem_email)
    val copied = stringResource(R.string.report_problem_copied)
    // The first lines of a real report: the choice, then the version and the phone.
    val details =
        listOf(
            kinds[PICK],
            "Blazify ${BuildConfig.VERSION_NAME}",
            "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        )
    DemoCanvas(loopMs = 6000, stillAt = 0.82f, playing = playing, modifier = modifier) { t, c ->
        inDesignBox { u ->
            val reset = 1f - seg(t, 0.95f, 0.99f)
            drawRoundRect(c.raised, Offset(0f, 0f), Size(DESIGN_W * u, DESIGN_H * u), CornerRadius(12f * u))
            icon(bug, DESIGN_W / 2f, 10f, 10f, c.accent, u)
            centredText(measurer, title, DESIGN_W / 2f, 24f, 11f, c.ink, u, bold = false)
            text(measurer, what, 12f, 33f, 7.5f, c.inkSoft, u)

            // The five choices, wrapped like chips.
            val picked = seg(t, 0.20f, 0.24f) * reset
            var x = 12f
            var y = 44f
            var pickCentre = Offset(0f, 0f)
            kinds.forEachIndexed { i, kind ->
                val w = textWidth(measurer, kind, 7.5f, u) + 14f
                if (x + w > DESIGN_W - 12f) {
                    x = 12f
                    y += 19f
                }
                val on = i == PICK
                if (on && picked > 0f) pill(c.control.fade(picked), x, y, w, 15f, u, radius = 4f)
                drawRoundRect(
                    c.line,
                    Offset(x * u, y * u),
                    Size(w * u, 15f * u),
                    CornerRadius(4f * u),
                    style = Stroke(1f * u),
                )
                text(measurer, kind, x + 7f, y + 3f, 7.5f, if (on && picked > 0.5f) c.onControl else c.ink, u)
                if (on) pickCentre = Offset(x + w / 2f, y + 7.5f)
                x += w + 5f
            }

            // What is sent, appearing once a choice is made.
            val shown = ease(seg(t, 0.28f, 0.40f)) * reset
            // Copied: the note that nothing else is needed; the lines under it step aside.
            val toast = seg(t, 0.64f, 0.68f) * (1f - seg(t, 0.90f, 0.94f))
            // The ways to send it sit at a fixed height. Languages with long choices wrap them
            // onto a third row, so the report lines start closer and only those that fit are drawn,
            // instead of running into Copy.
            val ay = 112f
            val lineH = 8.5f
            val roomEnd = ay - 2f
            val glyphH = 7.5f
            val top = if (y + 22f + glyphH <= roomEnd) y + 22f else y + 19f
            details.forEachIndexed { i, line ->
                val ly = top + i * lineH
                if (ly + glyphH > roomEnd) return@forEachIndexed
                val a = seg(shown, i * 0.25f, i * 0.25f + 0.5f) * (1f - toast)
                text(measurer, line, 12f, ly, 6.5f, c.inkSoft.fade(a), u, maxWidth = 160f)
            }
            val cp = press(seg(t, 0.58f, 0.64f))
            if (cp > 0f) pill(c.accent.fade(0.12f * cp), 8f, ay - 3f, textWidth(measurer, copy, 8f, u, bold = true) + 10f, 15f, u, radius = 4f)
            text(measurer, copy, 13f, ay, 8f, c.accent.fade(shown), u, bold = true, maxWidth = 130f)
            text(measurer, email, 152f, ay, 8f, c.accent.fade(shown), u, bold = true, maxWidth = 120f)

            if (toast > 0f) {
                pill(c.ink.fade(0.92f * toast), 20f, 84f, DESIGN_W - 40f, 20f, u, radius = 6f)
                text(measurer, copied, 28f, 88.5f, 6.8f, c.panel.fade(toast), u, maxWidth = DESIGN_W - 56f)
            }

            // The finger: the choice, then Copy.
            val toPick = ease(seg(t, 0.06f, 0.16f))
            val toCopy = ease(seg(t, 0.46f, 0.55f))
            finger(
                c,
                cx = mix(mix(240f, pickCentre.x, toPick), 50f, toCopy),
                cy = mix(mix(122f, pickCentre.y, toPick), ay + 4.5f, toCopy),
                visible = seg(t, 0.04f, 0.08f) * (1f - seg(t, 0.74f, 0.80f)),
                tap = if (t < 0.4f) seg(t, 0.18f, 0.24f) else seg(t, 0.58f, 0.64f),
                u = u,
            )
        }
    }
}
