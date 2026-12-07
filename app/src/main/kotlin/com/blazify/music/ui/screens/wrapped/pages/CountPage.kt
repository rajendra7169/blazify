/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped.pages

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blazify.music.R
import com.blazify.music.ui.screens.wrapped.components.FireNumber
import com.blazify.music.ui.screens.wrapped.components.Glow
import com.blazify.music.ui.screens.wrapped.components.GlowingArt
import com.blazify.music.ui.screens.wrapped.components.RankRow
import com.blazify.music.ui.screens.wrapped.components.Reveal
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

/** "You've listened to / 1,234 / unique songs!": a count rising in the Blaze gradient. */
@Composable
internal fun CountPage(
    title: String,
    count: Long,
    subtitle: String,
    isVisible: Boolean,
    glow: Glow,
    above: (@Composable () -> Unit)? = null,
    below: (@Composable () -> Unit)? = null,
) {
    val shown = rememberShown(isVisible)
    val counter = remember { Animatable(0f) }
    LaunchedEffect(isVisible, count) {
        if (isVisible && count > 0) counter.animateTo(count.toFloat(), tween(1600, easing = FastOutSlowInEasing))
    }
    WrappedColumn(glow = glow) {
        Reveal(shown, 100) { above?.invoke() ?: WrappedHeadline(title) }
        Spacer(Modifier.height(20.dp))
        Reveal(shown, 250) {
            FireNumber(shown = { "%,d".format(counter.value.toLong()) }, finalText = "%,d".format(count))
        }
        Spacer(Modifier.height(12.dp))
        Reveal(shown, 600) { below?.invoke() ?: WrappedSubline(subtitle) }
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
    glow: Glow,
) {
    val shown = rememberShown(isVisible)
    WrappedColumn(glow = glow) {
        Reveal(shown, 100) { WrappedHeadline(title) }
        Spacer(Modifier.height(4.dp))
        Reveal(shown, 300) { GlowingArt(url = imageUrl, size = 200.dp, circle = circle, contentDescription = imageDescription) }
        Spacer(Modifier.height(8.dp))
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
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(WrappedColors.Amber.copy(alpha = 0.16f))
                    .padding(horizontal = 18.dp, vertical = 8.dp),
            ) {
                Text(text = minutesLine, color = WrappedColors.Amber, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, textAlign = TextAlign.Center)
            }
        }
    }
}

/** A top-five list, each row arriving a beat after the last. */
@Composable
internal fun <T> TopFivePage(
    title: String,
    items: List<T>,
    isVisible: Boolean,
    glow: Glow,
    circle: Boolean,
    row: (T) -> Triple<String?, String, String>,
) {
    val shown = rememberShown(isVisible)
    WrappedColumn(glow = glow) {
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
                Reveal(shown, 350 + index * 170) {
                    RankRow(rank = index + 1, imageUrl = image, title = name, subtitle = sub, circle = circle)
                }
            }
        }
    }
}

/** The bold call-to-action pill, in the Blaze gradient. */
@Composable
internal fun FirePill(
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
                .background(WrappedColors.Fire)
                .clickable(onClick = onClick)
                .padding(horizontal = 36.dp),
    ) {
        if (content != null) {
            content()
        } else {
            Text(text = text, color = Color(0xFF2A0E00), fontWeight = FontWeight.Black, fontSize = 17.sp)
        }
    }
}
