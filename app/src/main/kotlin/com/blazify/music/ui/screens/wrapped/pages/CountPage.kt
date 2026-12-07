/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blazify.music.R
import com.blazify.music.ui.screens.wrapped.components.HeroArt
import com.blazify.music.ui.screens.wrapped.components.RankRow
import com.blazify.music.ui.screens.wrapped.components.Reveal
import com.blazify.music.ui.screens.wrapped.components.ScoreNumber
import com.blazify.music.ui.screens.wrapped.components.WrappedColors
import com.blazify.music.ui.screens.wrapped.components.WrappedColumn
import com.blazify.music.ui.screens.wrapped.components.WrappedHeadline
import com.blazify.music.ui.screens.wrapped.components.WrappedSubline

/** Turns true once the page is first shown, and stays true. */
@Composable
internal fun rememberShown(isVisible: Boolean): Boolean {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(isVisible) { if (isVisible) shown = true }
    return shown
}

/** "You've listened to / 1,234 / unique songs!": the count rolls in on a scoreboard. */
@Composable
internal fun CountPage(
    title: String,
    count: Long,
    subtitle: String,
    isVisible: Boolean,
    above: (@Composable () -> Unit)? = null,
    below: (@Composable () -> Unit)? = null,
) {
    val shown = rememberShown(isVisible)
    WrappedColumn {
        Reveal(shown, 100) { above?.invoke() ?: WrappedHeadline(title) }
        Spacer(Modifier.height(18.dp))
        Reveal(shown, 250) {
            ScoreNumber(text = "%,d".format(count), play = shown && count > 0)
        }
        Spacer(Modifier.height(14.dp))
        Reveal(shown, 700) { below?.invoke() ?: WrappedSubline(subtitle) }
    }
}

/** "Your top X is …": one picture, a name and the time spent on it. */
@Composable
internal fun HeroPage(
    title: String,
    imageUrl: String?,
    circle: Boolean,
    name: String,
    detail: String?,
    minutesLine: String,
    imageDescription: String,
    isVisible: Boolean,
) {
    val shown = rememberShown(isVisible)
    WrappedColumn {
        Reveal(shown, 100) { WrappedHeadline(title) }
        Spacer(Modifier.height(if (circle) 6.dp else 22.dp))
        Reveal(shown, 300) {
            HeroArt(url = imageUrl, size = if (circle) 196.dp else 210.dp, circle = circle, contentDescription = imageDescription, play = shown)
        }
        Spacer(Modifier.height(if (circle) 6.dp else 22.dp))
        Reveal(shown, 550) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 28.dp)) {
                Text(
                    text = name,
                    color = WrappedColors.Text,
                    fontSize = 28.sp,
                    lineHeight = 33.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!detail.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(text = detail, color = WrappedColors.Soft, fontSize = 16.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Reveal(shown, 850) {
            // Plain text, no capsule: only the number stands out, in bold amber.
            val accent = WrappedColors.Accent
            val line =
                remember(minutesLine, accent) {
                    buildAnnotatedString {
                        var last = 0
                        Regex("[\\d.,]*\\d").findAll(minutesLine).forEach { m ->
                            append(minutesLine.substring(last, m.range.first))
                            withStyle(SpanStyle(color = accent, fontWeight = FontWeight.Black)) { append(m.value) }
                            last = m.range.last + 1
                        }
                        append(minutesLine.substring(last))
                    }
                }
            Text(
                text = line,
                color = WrappedColors.Soft,
                fontSize = 17.sp,
                lineHeight = 23.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 28.dp),
            )
        }
    }
}

/** A top-five list, each row arriving a beat after the last. */
@Composable
internal fun <T> TopFivePage(
    title: String,
    items: List<T>,
    isVisible: Boolean,
    circle: Boolean,
    row: (T) -> Triple<String?, String, String>,
) {
    val shown = rememberShown(isVisible)
    WrappedColumn {
        Reveal(shown, 100) {
            Text(
                text = title,
                color = WrappedColors.Text,
                fontSize = 26.sp,
                lineHeight = 31.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
                maxLines = 2,
                modifier = Modifier.padding(horizontal = 28.dp),
            )
        }
        Spacer(Modifier.height(18.dp))
        if (items.isEmpty()) {
            WrappedSubline(stringResource(R.string.wrapped_no_data))
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        ) {
            items.take(5).forEachIndexed { index, item ->
                val (image, name, sub) = row(item)
                Reveal(shown, 350 + index * 140) {
                    RankRow(rank = index + 1, imageUrl = image, title = name, subtitle = sub, circle = circle)
                }
            }
        }
    }
}

/** The one call-to-action on a page: a solid amber pill. */
@Composable
internal fun AccentPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: (@Composable () -> Unit)? = null,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .height(54.dp)
                .clip(RoundedCornerShape(27.dp))
                .background(WrappedColors.Accent)
                .clickable(onClick = onClick)
                .padding(horizontal = 36.dp),
    ) {
        if (content != null) {
            content()
        } else {
            Text(text = text, color = WrappedColors.OnAccent, fontWeight = FontWeight.Black, fontSize = 17.sp)
        }
    }
}
