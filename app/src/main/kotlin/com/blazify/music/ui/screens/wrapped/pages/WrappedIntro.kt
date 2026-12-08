/**
 * Blazify Project (C) 2026
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped.pages

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blazify.music.R
import com.blazify.music.ui.screens.wrapped.WrappedConstants
import com.blazify.music.ui.screens.wrapped.components.ScoreNumber
import com.blazify.music.ui.screens.wrapped.components.PulseLogo
import com.blazify.music.ui.screens.wrapped.components.Reveal
import com.blazify.music.ui.screens.wrapped.components.WrappedColors
import com.blazify.music.ui.screens.wrapped.components.WrappedPage
import com.blazify.music.ui.screens.wrapped.components.WrappedSubline
import kotlinx.coroutines.delay

/** The opening page: the flame, BLAZIFY, the year in fire and WRAPPED. */
@Composable
fun WrappedIntro(onNext: () -> Unit) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(150)
        visible = true
    }
    val year = WrappedConstants.year().toString()

    WrappedPage(particles = 18) {
        Column(
            modifier = Modifier.fillMaxSize().padding(bottom = 96.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        ) {
            Reveal(visible, 0) { PulseLogo(size = 96.dp) }
            Reveal(visible, 250) {
                Text(
                    text = stringResource(R.string.wrapped_intro_title).uppercase(),
                    color = WrappedColors.Text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 9.sp,
                )
            }
            Reveal(visible, 450) { ScoreNumber(text = year, play = visible, maxSize = 132, color = WrappedColors.Accent, stripe = false, durationMillis = 1800) }
            Reveal(visible, 650) {
                Text(
                    text = stringResource(R.string.wrapped_group_title).uppercase(),
                    color = WrappedColors.Text,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 12.sp,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(18.dp))
            Reveal(visible, 850) { WrappedSubline(stringResource(R.string.wrapped_intro_subtitle)) }
        }
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp)) {
            Reveal(visible, 1100) { AccentPill(text = stringResource(R.string.wrapped_intro_button), onClick = onNext) }
        }
    }
}
