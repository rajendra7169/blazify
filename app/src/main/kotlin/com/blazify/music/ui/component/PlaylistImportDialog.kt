/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */
package com.blazify.music.ui.component

import android.content.res.Configuration
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.DialogWindowProvider
import com.blazify.music.LocalDatabase
import com.blazify.music.R
import com.blazify.music.utils.ImportSource
import com.blazify.music.utils.SpotifyImport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sin
import kotlin.random.Random

/** Each app's own colour, used only for the glow and the songs leaving its mark. */
private val ImportSource.colour: Color
    get() =
        when (this) {
            ImportSource.SPOTIFY -> Color(0xFF1ED760)
            ImportSource.APPLE_MUSIC -> Color(0xFFFA2D48)
            ImportSource.YOUTUBE_MUSIC -> Color(0xFFFF0033)
            ImportSource.JIOSAAVN -> Color(0xFF2BC5B4)
            ImportSource.DEEZER -> Color(0xFFA238FF)
            ImportSource.GAANA -> Color(0xFFE72C30)
        }

/**
 * The apps a playlist can come from, their real marks overlapping in a row, so it is plain at a
 * glance where playlists can be brought in from. Each mark gets a thin ring of [ring] so the
 * overlaps read as separate coins.
 */
@Composable
fun ImportLogoStack(
    size: Dp,
    ring: Color,
    modifier: Modifier = Modifier,
    sources: List<ImportSource> = ImportSource.entries,
) {
    val step = size * 0.62f
    Box(modifier = modifier.width(size + step * (sources.size - 1)).height(size)) {
        sources.forEachIndexed { index, source ->
            Image(
                painter = painterResource(source.logo),
                contentDescription = null,
                modifier =
                    Modifier
                        .padding(start = step * index)
                        .size(size)
                        .clip(CircleShape)
                        .border(size / 16, ring, CircleShape),
            )
        }
    }
}

/**
 * Paste a link from another music app, get the playlist here.
 *
 * First the apps are listed, each with its own mark; picking one opens its row into a link field
 * with the Import button beside it. A link from a different app than the one picked is taken for
 * what it is. The work is a search per song, so it takes a while: songs travel from the app's
 * mark to Blazify's, and at the end it says plainly how many were found.
 */
@Composable
fun PlaylistImportDialog(
    onDismiss: () -> Unit,
    onImported: (String) -> Unit,
    /** Opens the CSV picker for apps that cannot be read from a link; null hides that row. */
    onCsv: (() -> Unit)? = null,
) {
    val database = LocalDatabase.current
    val scope = rememberCoroutineScope()
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    var link by rememberSaveable { mutableStateOf("") }
    var running by remember { mutableStateOf(false) }
    var done by remember { mutableIntStateOf(0) }
    var total by remember { mutableIntStateOf(0) }
    var outcome by remember { mutableStateOf<SpotifyImport.Outcome?>(null) }
    var failed by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf<ImportSource?>(null) }

    val chosen = picked?.let { name -> ImportSource.entries.firstOrNull { it.name == name } }
    val result = outcome

    fun start(source: ImportSource) {
        val from = ImportSource.of(link) ?: source
        working = from
        running = true
        failed = false
        done = 0
        total = 0
        scope.launch(Dispatchers.IO) {
            SpotifyImport
                .import(from, link, database) { progress ->
                    done = progress.done
                    total = progress.total
                }.onSuccess { outcome = it }
                .onFailure { failed = true }
            running = false
        }
    }

    DefaultDialog(
        onDismiss = { if (!running) onDismiss() },
        buttons = {
            if (result != null) {
                TextButton(onClick = { onImported(result.playlistId) }) {
                    Text(stringResource(R.string.open_playlist))
                }
                TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.ok)) }
            } else {
                TextButton(enabled = !running, onClick = onDismiss) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        },
    ) {
        // Dialogs slide up whole when the keyboard opens, which leaves a field low in the list
        // half under it once typing starts. Shrinking the dialog to the space above the keyboard
        // lets the list scroll instead, so the open app's field always stays in sight.
        val dialogView = LocalView.current
        DisposableEffect(dialogView) {
            (dialogView.parent as? DialogWindowProvider)
                ?.window
                ?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            onDispose { }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (landscape) 8.dp else 12.dp),
            // Sideways there is little height; the contents scroll rather than push the
            // buttons off the screen.
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
        ) {
            val from = working
            if (from != null && (running || result != null)) {
                TravellingSongs(
                    source = from,
                    running = running,
                    finished = result != null,
                    fraction = if (total > 0) done.toFloat() / total else 0f,
                    compact = landscape,
                )
            } else {
                ImportLogoStack(
                    size = if (landscape) 32.dp else 40.dp,
                    ring = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            Text(
                text = stringResource(R.string.import_playlist),
                style = if (landscape) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )

            when {
                result != null && from != null -> {
                    Text(
                        text = stringResource(R.string.import_spotify_done, result.matched, result.total),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                    if (result.missing.isNotEmpty()) {
                        Note(stringResource(R.string.import_spotify_missing, result.missing.take(5).joinToString(", ")))
                    }
                    if (result.mayHaveMore) {
                        if (from == ImportSource.SPOTIFY) {
                            Note(stringResource(R.string.import_spotify_only_hundred))
                            Note(stringResource(R.string.import_spotify_csv_tip))
                        } else {
                            Note(stringResource(R.string.import_playlist_cut, from.label, result.total))
                        }
                    }
                }

                running -> {
                    Text(
                        text =
                            if (total == 0) {
                                stringResource(R.string.import_spotify_reading)
                            } else {
                                stringResource(R.string.import_spotify_progress, done, total)
                            },
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                    if (total == 0) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().clip(CircleShape))
                    } else {
                        LinearProgressIndicator(
                            progress = { done.toFloat() / total },
                            modifier = Modifier.fillMaxWidth().clip(CircleShape),
                        )
                    }
                }

                else -> {
                    Note(stringResource(R.string.import_playlist_pick))
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ImportSource.entries.forEach { source ->
                            SourceRow(
                                source = source,
                                open = chosen == source,
                                onClick = {
                                    picked = if (chosen == source) null else source.name
                                    failed = false
                                },
                                link = link,
                                onLink = {
                                    link = it
                                    failed = false
                                },
                                failed = failed && chosen == source,
                                onImport = { start(source) },
                            )
                        }
                        OtherAppsRow(onCsv = onCsv)
                    }
                }
            }
        }
    }
}

/** One app: its mark and name; picked, it opens into the link field and the Import button. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SourceRow(
    source: ImportSource,
    open: Boolean,
    onClick: () -> Unit,
    link: String,
    onLink: (String) -> Unit,
    failed: Boolean,
    onImport: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onClick)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Image(
                painter = painterResource(source.logo),
                contentDescription = null,
                modifier = Modifier.size(32.dp).clip(CircleShape),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = source.label,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            Icon(
                painter = painterResource(if (open) R.drawable.expand_less else R.drawable.expand_more),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AnimatedVisibility(
            visible = open,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            // The keyboard covers the lower half of the screen: whenever the field is picked or
            // typed into, the open part (field, button and hint) scrolls up above it. The tries
            // spread over the keyboard's slide-in, as the dialog only shrinks once it is up.
            val inView = remember { BringIntoViewRequester() }
            var focused by remember { mutableStateOf(false) }
            LaunchedEffect(focused) {
                if (focused) {
                    repeat(4) {
                        delay(150)
                        inView.bringIntoView()
                    }
                }
            }
            LaunchedEffect(Unit) {
                delay(250)
                inView.bringIntoView()
            }
            // Typing makes the field ask only for its cursor to be seen, which can leave the
            // bottom half under the keyboard; each change brings the whole open part back.
            LaunchedEffect(link) {
                if (focused) {
                    delay(60)
                    inView.bringIntoView()
                }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier =
                    Modifier
                        .bringIntoViewRequester(inView)
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
            ) {
                LinkAndImport(
                    link = link,
                    onLink = onLink,
                    failed = failed,
                    onImport = onImport,
                    onFocus = { focused = it },
                )
                if (failed) {
                    Text(
                        text = stringResource(R.string.import_spotify_failed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.import_playlist_hint, source.label),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * The link field and the Import button as one connected pair: each keeps a round outer end and
 * a nearly square inner edge, with a thin gap between them. Slim, so it reads as one line.
 */
@Composable
private fun LinkAndImport(
    link: String,
    onLink: (String) -> Unit,
    failed: Boolean,
    onImport: () -> Unit,
    onFocus: (Boolean) -> Unit,
) {
    val height = 44.dp
    val outer = height / 2
    val inner = 6.dp
    val usable = ImportSource.of(link) != null
    val wrong = failed || (link.isNotBlank() && !usable)
    val fieldShape = RoundedCornerShape(topStart = outer, bottomStart = outer, topEnd = inner, bottomEnd = inner)
    val textStyle = MaterialTheme.typography.bodyMedium
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().height(height),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(fieldShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .then(
                        if (wrong) {
                            Modifier.border(1.dp, MaterialTheme.colorScheme.error, fieldShape)
                        } else {
                            Modifier
                        },
                    ).padding(start = 14.dp, end = 10.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.link),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.weight(1f)) {
                if (link.isEmpty()) {
                    Text(
                        text = stringResource(R.string.import_playlist_paste),
                        style = textStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = link,
                    onValueChange = onLink,
                    singleLine = true,
                    textStyle = textStyle.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { if (usable) onImport() }),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .onFocusEvent { onFocus(it.isFocused) },
                )
            }
        }
        Button(
            onClick = onImport,
            enabled = usable,
            shape = RoundedCornerShape(topStart = inner, bottomStart = inner, topEnd = outer, bottomEnd = outer),
            contentPadding = PaddingValues(horizontal = 16.dp),
            colors = ButtonDefaults.buttonColors(),
            modifier = Modifier.fillMaxHeight(),
        ) {
            Text(
                text = stringResource(R.string.import_action),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/**
 * Apps whose lists cannot be read from a link come in through a CSV file: straight to the file
 * picker where there is one, otherwise a line saying where the CSV import lives.
 */
@Composable
private fun OtherAppsRow(onCsv: (() -> Unit)?) {
    var where by rememberSaveable { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .clickable { if (onCsv != null) onCsv() else where = !where }
                .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
        ) {
            Icon(
                painter = painterResource(R.drawable.playlist_add),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.import_playlist_other), style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(if (where) R.string.import_playlist_other_where else R.string.import_playlist_other_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

/**
 * The app's mark on one side, Blazify's on the other, and the songs crossing between them.
 *
 * The app starts as the larger of the two, since that is where the music is. As songs arrive the
 * weight shifts: Blazify grows, the app settles back, and both glow while the work is going on.
 * When it finishes the glow stops, which is how the picture says "done" without a word.
 */
@Composable
private fun TravellingSongs(
    source: ImportSource,
    running: Boolean,
    finished: Boolean,
    fraction: Float,
    compact: Boolean,
) {
    val base = if (compact) 40.dp else 56.dp
    val accent = MaterialTheme.colorScheme.primary
    val brand = source.colour

    val shift by animateFloatAsState(
        targetValue = if (finished) 1f else fraction,
        animationSpec = tween(durationMillis = 600),
        label = "shift",
    )
    val appSize = base * lerp(1f, 0.82f, shift)
    val blazifySize = base * lerp(1f, 1.2f, shift)

    val pulse by rememberInfiniteTransition(label = "import").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec =
            infiniteRepeatable(
                animation = tween(durationMillis = 1400, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
        label = "pulse",
    )
    val flight by rememberInfiniteTransition(label = "flight").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec =
            infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
        label = "travel",
    )
    // The glow belongs to the work: it fades in when it starts and out when it is over.
    val glow by animateFloatAsState(
        targetValue = if (running) 1f else 0f,
        animationSpec = tween(durationMillis = 500),
        label = "glow",
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().height(base * 1.6f).padding(top = 4.dp),
    ) {
        Badge(size = appSize, glow = glow * (0.45f + 0.55f * pulse), glowColor = brand) {
            Image(
                painter = painterResource(source.logo),
                contentDescription = null,
                modifier = Modifier.size(appSize).clip(CircleShape),
            )
        }

        Canvas(
            modifier =
                Modifier
                    .weight(1f)
                    .height(base)
                    .padding(horizontal = 6.dp),
        ) {
            val y = size.height / 2f
            // Nothing is drawn between the two marks but the songs on their way across.
            if (!running) return@Canvas

            val notes = 5
            repeat(notes) { index ->
                // Each note starts a fifth of a lap after the one before it, so they
                // arrive one at a time rather than in a clump.
                val position = (flight + index / notes.toFloat()) % 1f
                val lift = sin(position * Math.PI).toFloat()
                val radius = (2.5f + 2f * lift) * density
                val fade = (1f - kotlin.math.abs(position - 0.5f) * 1.6f).coerceIn(0f, 1f)
                drawCircle(
                    color = if (index % 2 == 0) accent else brand,
                    radius = radius,
                    center = Offset(position * size.width, y - lift * size.height * 0.22f * seed(index)),
                    alpha = fade,
                )
            }
        }

        Badge(size = blazifySize, glow = glow * (0.45f + 0.55f * (1f - pulse)), glowColor = accent) {
            Image(
                painter = painterResource(R.drawable.blaze_logo),
                contentDescription = null,
                // The flame sits inside its own margin, so it is drawn a little larger to
                // stand level with the other mark rather than looking smaller than it.
                modifier = Modifier.size(blazifySize * 1.22f),
            )
        }
    }
}

/** A fixed wobble per note, so they do not all fly the same arc. */
private fun seed(index: Int) = Random(index).nextFloat() * 0.8f + 0.6f

@Composable
private fun Badge(
    size: Dp,
    glow: Float,
    glowColor: Color,
    content: @Composable () -> Unit,
) {
    Box(contentAlignment = Alignment.Center) {
        if (glow > 0.01f) {
            Box(
                modifier =
                    Modifier
                        .size(size * 1.55f)
                        .background(
                            Brush.radialGradient(
                                listOf(glowColor.copy(alpha = 0.38f * glow), Color.Transparent),
                            ),
                            CircleShape,
                        ),
            )
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(size),
        ) {
            content()
        }
    }
}
