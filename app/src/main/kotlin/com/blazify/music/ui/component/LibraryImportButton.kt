/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.component

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.blazify.music.R

/**
 * The Import playlist capsule in the Library top bar. It never takes the title's room:
 * where the whole label does not fit beside the title (Russian, German, a narrow phone,
 * large text) it falls back to the short "Import", then to the word alone, then to the
 * app logos alone.
 */
@Composable
fun LibraryImportButton(
    maxWidth: Dp,
    onClick: () -> Unit,
) {
    val full = stringResource(R.string.import_playlist)
    val short = stringResource(R.string.import_action)
    val options: List<@Composable () -> Unit> = listOf(
        { ImportCapsule(logos = true, label = full, onClick = onClick) },
        { ImportCapsule(logos = true, label = short, onClick = onClick) },
        { ImportCapsule(logos = false, label = short, onClick = onClick) },
        { ImportCapsule(logos = true, label = null, onClick = onClick) },
    )
    SubcomposeLayout { constraints ->
        val limit = maxWidth.roundToPx().coerceAtMost(constraints.maxWidth)
        var chosen = subcompose(0, options[0]).first().measure(Constraints())
        if (chosen.width > limit) {
            for (i in 1 until options.size) {
                chosen = subcompose(i, options[i]).first().measure(Constraints())
                if (chosen.width <= limit) break
            }
        }
        layout(chosen.width, chosen.height) { chosen.place(0, 0) }
    }
}

@Composable
private fun ImportCapsule(
    logos: Boolean,
    label: String?,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        shape = CircleShape,
        // A quiet capsule behind it, so it reads as something to press rather than a label.
        colors = ButtonDefaults.textButtonColors(
            containerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f),
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        modifier = Modifier.height(34.dp),
    ) {
        // Every app a playlist can come from, so it is plain at a glance what can be brought in.
        if (logos) {
            ImportLogoStack(size = 18.dp, ring = MaterialTheme.colorScheme.surfaceContainerHigh)
        }
        if (logos && label != null) Spacer(Modifier.width(8.dp))
        if (label != null) {
            Text(text = label, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
        }
    }
}
