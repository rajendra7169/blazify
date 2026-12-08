/**
 * Blazify Project (C) 2026
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped.pages

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blazify.music.ui.screens.wrapped.MessagePair
import com.blazify.music.ui.screens.wrapped.components.WrappedColors

@Composable
fun WrappedMinutesScreen(
    messagePair: MessagePair?,
    totalMinutes: Long,
    isVisible: Boolean,
) {
    CountPage(
        title = "",
        count = totalMinutes,
        subtitle = "",
        isVisible = isVisible,
        above = {
            FormattedText(
                text = messagePair?.let { stringResource(it.tease) } ?: "",
                modifier = Modifier.padding(horizontal = 28.dp),
                style = TextStyle(color = WrappedColors.Text, fontSize = 22.sp, lineHeight = 28.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold),
            )
        },
        below = {
            FormattedText(
                text = messagePair?.let { stringResource(it.reveal, totalMinutes) } ?: "",
                modifier = Modifier.padding(horizontal = 28.dp),
                style = TextStyle(color = WrappedColors.Soft, fontSize = 17.sp, lineHeight = 23.sp, textAlign = TextAlign.Center),
            )
        },
    )
}

/** Text with **bold** parts, the bold ones in Blaze amber. */
@Composable
fun FormattedText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle,
) {
    val annotated =
        buildAnnotatedString {
            val parts = text.split("(?=\\*\\*)|(?<=\\*\\*)".toRegex())
            var bold = false
            for (part in parts) {
                if (part == "**") {
                    bold = !bold
                } else if (bold) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Black, color = WrappedColors.Accent)) { append(part) }
                } else {
                    append(part)
                }
            }
        }
    Text(annotated, modifier, style = style)
}
