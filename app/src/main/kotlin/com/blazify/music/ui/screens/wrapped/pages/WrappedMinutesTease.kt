/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped.pages

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blazify.music.ui.screens.wrapped.MessagePair
import com.blazify.music.ui.screens.wrapped.components.Glow
import com.blazify.music.ui.screens.wrapped.components.WrappedColors
import com.blazify.music.ui.screens.wrapped.components.WrappedPage
import kotlinx.coroutines.delay

@Composable
fun WrappedMinutesTease(
    messagePair: MessagePair?,
    onNavigateForward: () -> Unit,
    isDataReady: Boolean,
) {
    LaunchedEffect(Unit) {
        delay(3500)
        onNavigateForward()
    }
    WrappedPage(glow = Glow(0.5f, 0.85f), embers = 30) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AnimatedVisibility(
                visible = messagePair != null && isDataReady,
                enter = fadeIn(tween(1000)) + scaleIn(initialScale = 0.9f, animationSpec = tween(1000)),
            ) {
                Text(
                    text = messagePair?.tease ?: "",
                    modifier = Modifier.padding(horizontal = 32.dp),
                    color = WrappedColors.Text,
                    fontSize = 32.sp,
                    lineHeight = 38.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
