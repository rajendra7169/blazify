/**
 * Blazify Project (C) 2026
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped.pages

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blazify.music.R
import com.blazify.music.ui.screens.wrapped.WrappedConstants
import com.blazify.music.ui.screens.wrapped.components.PulseLogo
import com.blazify.music.ui.screens.wrapped.components.Reveal
import com.blazify.music.ui.screens.wrapped.components.WrappedColors
import com.blazify.music.ui.screens.wrapped.components.WrappedColumn
import com.blazify.music.ui.screens.wrapped.components.WrappedSubline

@Composable
fun ConclusionPage(
    isVisible: Boolean,
    onClose: () -> Unit,
    onMakeVideo: () -> Unit = {},
) {
    val shown = rememberShown(isVisible)
    WrappedColumn {
        Reveal(shown, 0) { PulseLogo(size = 88.dp) }
        Reveal(shown, 250) {
            Text(
                text = stringResource(R.string.wrapped_thank_you),
                color = WrappedColors.Text,
                fontSize = 30.sp,
                lineHeight = 36.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 28.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Reveal(shown, 450) { WrappedSubline(stringResource(R.string.wrapped_special_thanks)) }
        Spacer(Modifier.height(6.dp))
        Reveal(shown, 600) {
            Text(
                text = "BLAZIFY · " + stringResource(R.string.wrapped_group_title).uppercase() + " " + WrappedConstants.year(),
                color = WrappedColors.Accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 3.sp,
            )
        }
        Spacer(Modifier.height(36.dp))
        Reveal(shown, 750) {
            // The year as a 30-second video with the real songs, ready for Stories.
            Button(
                onClick = onMakeVideo,
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(containerColor = WrappedColors.Accent, contentColor = WrappedColors.OnAccent),
                modifier = Modifier.height(54.dp),
            ) {
                Text(stringResource(R.string.year_video_make), fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 18.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        Reveal(shown, 850) {
            OutlinedButton(
                onClick = onClose,
                shape = RoundedCornerShape(26.dp),
                border = BorderStroke(1.5.dp, WrappedColors.Accent),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = WrappedColors.Text),
                modifier = Modifier.height(52.dp),
            ) {
                Text(stringResource(R.string.wrapped_close), fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp))
            }
        }
    }
}
