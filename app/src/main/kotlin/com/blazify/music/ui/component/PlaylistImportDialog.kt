/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */
package com.blazify.music.ui.component

import android.content.res.Configuration
import android.view.WindowManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.zIndex
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import coil3.compose.AsyncImage
import com.blazify.music.ui.theme.BlazeGradientEnd
import com.blazify.music.ui.theme.BlazeThemeColor
import kotlin.math.PI
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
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
import androidx.compose.ui.window.DialogWindowProvider
import com.blazify.music.LocalDatabase
import com.blazify.music.R
import com.blazify.music.db.MusicDatabase
import com.blazify.music.utils.ImportSource
import com.blazify.music.utils.SpotifyImport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.sin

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
    /** The app a pasted link belongs to: its mark lifts and grows while the others fade back. */
    highlight: ImportSource? = null,
) {
    val step = size * 0.62f
    Box(modifier = modifier.width(size + step * (sources.size - 1)).height(size)) {
        sources.forEachIndexed { index, source ->
            val picked = highlight == source
            val scale by animateFloatAsState(
                targetValue = if (picked) 1.22f else 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                label = "logoScale",
            )
            val lift by animateFloatAsState(
                targetValue = if (picked) 1f else 0f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                label = "logoLift",
            )
            val fade by animateFloatAsState(
                targetValue = if (highlight == null || picked) 1f else 0.35f,
                animationSpec = tween(250),
                label = "logoFade",
            )
            Image(
                painter = painterResource(source.logo),
                contentDescription = null,
                modifier =
                    Modifier
                        .zIndex(if (picked) 1f else 0f)
                        .padding(start = step * index)
                        .size(size)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationY = -lift * size.toPx() * 0.18f
                            alpha = fade
                        }.clip(CircleShape)
                        .border(size / 16, ring, CircleShape),
            )
        }
    }
}

/**
 * The import being made, kept outside the dialog: turning the phone builds the dialog afresh,
 * and the import carries on (showing what it had so far) instead of being cancelled with it.
 */
internal object PlaylistImportRun {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    var running by mutableStateOf(false)
        private set
    var done by mutableIntStateOf(0)
        private set
    var total by mutableIntStateOf(0)
        private set
    var outcome by mutableStateOf<SpotifyImport.Outcome?>(null)
        private set
    var failed by mutableStateOf(false)
    var working by mutableStateOf<ImportSource?>(null)
        private set

    // Songs that are done (found or not), in the order they finished, and the one most recently
    // started: four searches run at once, so listing every spinner would push the finished songs,
    // with their covers and ticks, out of sight before anyone saw them.
    val finishedSongs = mutableStateListOf<SpotifyImport.Song>()
    var searching by mutableStateOf<SpotifyImport.Song?>(null)
        private set

    fun start(
        from: ImportSource,
        link: String,
        database: MusicDatabase,
    ) {
        if (running) return
        working = from
        running = true
        failed = false
        outcome = null
        done = 0
        total = 0
        finishedSongs.clear()
        searching = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    SpotifyImport.import(from, link, database) { progress ->
                        // Up to four searches report at once from different threads; the list is
                        // only ever changed on the main thread, one update after another.
                        scope.launch {
                            done = progress.done
                            total = progress.total
                            progress.song?.let { song ->
                                if (song.state == SpotifyImport.SongState.SEARCHING) {
                                    searching = song
                                } else {
                                    finishedSongs.add(song)
                                    if (searching?.index == song.index) searching = null
                                }
                            }
                        }
                    }
                }.onSuccess { outcome = it }
                    .onFailure { failed = true }
            } finally {
                running = false
            }
        }
    }

    /** Forgets a finished import, so the next dialog opens on an empty field. */
    fun reset() {
        if (running) return
        working = null
        outcome = null
        failed = false
        done = 0
        total = 0
        finishedSongs.clear()
        searching = null
    }
}

/**
 * Paste a link from another music app, get the playlist here.
 *
 * One field takes a link from any of the apps; which app it is gets read off the link, and its
 * mark pops into the field and lifts out of the row above. The work is a search per song, so it takes a while: songs travel from the app's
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
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    // A dialog opened afresh (not the same one back after the phone turned) starts clean,
    // unless an import is still going: then it shows that one.
    rememberSaveable {
        if (!PlaylistImportRun.running) PlaylistImportRun.reset()
        true
    }
    val importRun = PlaylistImportRun
    var link by rememberSaveable { mutableStateOf("") }
    val running = importRun.running
    val done = importRun.done
    val total = importRun.total
    val failed = importRun.failed
    val working = importRun.working
    val finishedSongs = importRun.finishedSongs
    val searching = importRun.searching

    // Which app the link is from is read off the link itself; nothing needs picking first.
    val detected = ImportSource.of(link)
    val result = importRun.outcome

    fun start() {
        val from = ImportSource.of(link) ?: return
        importRun.start(from, link, database)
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
                FillingFlame(
                    source = from,
                    reading = running && total == 0,
                    finished = result != null,
                    fraction = if (total > 0) done.toFloat() / total else 0f,
                    compact = landscape,
                )
            } else {
                ImportLogoStack(
                    size = if (landscape) 32.dp else 40.dp,
                    ring = MaterialTheme.colorScheme.surfaceContainerHigh,
                    highlight = detected,
                    modifier = Modifier.padding(top = if (landscape) 6.dp else 10.dp),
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
                    if (finishedSongs.isNotEmpty() || searching != null) {
                        SongList(
                            finished = finishedSongs,
                            searching = searching,
                            source = from ?: ImportSource.SPOTIFY,
                            rows = if (landscape) 2 else 3,
                        )
                    }
                    Text(
                        text =
                            if (total == 0) {
                                stringResource(R.string.import_spotify_reading)
                            } else {
                                stringResource(R.string.import_playlist_checked, done, total)
                            },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }

                else -> {
                    Note(stringResource(R.string.import_playlist_any))
                    Spacer(Modifier.height(2.dp))
                    LinkAndImport(
                        detected = detected,
                        link = link,
                        onLink = {
                            link = it
                            importRun.failed = false
                        },
                        failed = failed,
                        onImport = ::start,
                    )
                    val wrong = link.isNotBlank() && detected == null
                    Text(
                        text =
                            when {
                                failed -> stringResource(R.string.import_spotify_failed)
                                wrong -> stringResource(R.string.import_playlist_unknown)
                                detected != null -> stringResource(R.string.import_playlist_found, detected.label)
                                else -> stringResource(R.string.import_playlist_how)
                            },
                        style = MaterialTheme.typography.bodySmall,
                        color =
                            if (failed || wrong) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                    )
                    Spacer(Modifier.height(2.dp))
                    OtherAppsRow(onCsv = onCsv)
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
    detected: ImportSource?,
    link: String,
    onLink: (String) -> Unit,
    failed: Boolean,
    onImport: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val height = 44.dp
    val outer = height / 2
    val inner = 6.dp
    val usable = detected != null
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
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .then(
                        if (wrong) {
                            Modifier.border(1.dp, MaterialTheme.colorScheme.error, fieldShape)
                        } else {
                            Modifier
                        },
                    ).padding(start = 14.dp, end = 10.dp),
        ) {
            // The link icon turns into the app's own mark the moment its link is recognised.
            AnimatedContent(
                targetState = detected,
                transitionSpec = {
                    (
                        scaleIn(
                            initialScale = 0.3f,
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                        ) + fadeIn()
                    ).togetherWith(scaleOut(targetScale = 0.6f) + fadeOut())
                },
                contentAlignment = Alignment.Center,
                label = "linkMark",
                modifier = Modifier.size(24.dp),
            ) { app ->
                if (app == null) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(24.dp)) {
                        Icon(
                            painter = painterResource(R.drawable.link),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                } else {
                    Image(
                        painter = painterResource(app.logo),
                        contentDescription = app.label,
                        modifier = Modifier.size(24.dp).clip(CircleShape),
                    )
                }
            }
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
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (link.isEmpty()) {
                Text(
                    text = stringResource(R.string.together_paste),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier =
                        Modifier
                            .clip(CircleShape)
                            .clickable { clipboard.getText()?.text?.trim()?.let(onLink) }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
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
 * Blazify's flame in a round window that fills with a moving amber wave as the songs come in.
 *
 * The app the list comes from sits on the rim and drips notes into it. Where the wave covers the
 * flame the flame turns white, so it still reads when the window is full; at the end the wave
 * calms and a tick pops onto the edge. Every moving part is read while drawing, so the dialog
 * itself is not recomposed frame by frame.
 */
@Composable
private fun FillingFlame(
    source: ImportSource,
    reading: Boolean,
    finished: Boolean,
    fraction: Float,
    compact: Boolean,
) {
    val circle = if (compact) 76.dp else 104.dp
    val badge = if (compact) 26.dp else 32.dp
    val brand = source.colour
    val back = MaterialTheme.colorScheme.surfaceContainer
    val rim = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val ring = AlertDialogDefaults.containerColor
    val orange = ImageBitmap.imageResource(R.drawable.blaze_logo)
    val white = ImageBitmap.imageResource(R.drawable.blaze_logo_white)
    val note = painterResource(R.drawable.music_note)

    val level by animateFloatAsState(
        targetValue =
            when {
                finished -> 1f
                reading -> 0.05f
                else -> 0.08f + 0.92f * fraction
            },
        animationSpec = spring(stiffness = Spring.StiffnessVeryLow),
        label = "level",
    )
    val calm by animateFloatAsState(if (finished) 1f else 0f, tween(600), label = "calm")
    val pop by animateFloatAsState(
        targetValue = if (finished) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "tick",
    )
    val motion = rememberInfiniteTransition(label = "fill")
    val wave =
        motion.animateFloat(
            initialValue = 0f,
            targetValue = (2 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
            label = "wave",
        )
    val drip =
        motion.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing)),
            label = "drip",
        )

    Box(modifier = Modifier.padding(top = badge * 0.3f, start = badge * 0.3f).size(circle)) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val r = size.minDimension / 2f
            val c = center
            val surfaceY = c.y + r - level * 2f * r
            val amp = r * 0.09f * (1f - 0.65f * calm)
            fun wavePath(phase: Float): Path =
                Path().apply {
                    moveTo(c.x - r, c.y + r)
                    var x = -r
                    while (x <= r) {
                        lineTo(c.x + x, surfaceY + sin(x / r * 3f + phase) * amp)
                        x += r / 24f
                    }
                    lineTo(c.x + r, c.y + r)
                    close()
                }
            val front = wavePath(wave.value)
            val circlePath = Path().apply { addOval(Rect(c, r)) }
            clipPath(circlePath) {
                drawRect(back)
                drawPath(
                    path = wavePath(wave.value * 0.75f + 2f),
                    brush = Brush.verticalGradient(listOf(brand.copy(alpha = 0.55f), brand.copy(alpha = 0.3f)), startY = surfaceY, endY = c.y + r),
                )
                drawPath(
                    path = front,
                    brush = Brush.verticalGradient(listOf(BlazeThemeColor.copy(alpha = 0.92f), BlazeGradientEnd.copy(alpha = 0.95f)), startY = surfaceY, endY = c.y + r),
                )
            }
            drawCircle(color = rim, radius = r, center = c, style = Stroke(width = 1.5.dp.toPx()))

            // The flame sits inside its own margin in the image, so it is drawn larger than the
            // window's half-width to fill it the way the logo does elsewhere.
            val z = (r * 1.43f).toInt()
            val at = IntOffset((c.x - z / 2f).toInt(), (c.y - z / 2f).toInt())
            drawImage(orange, dstOffset = at, dstSize = IntSize(z, z), filterQuality = FilterQuality.High)
            clipPath(front) {
                drawImage(white, dstOffset = at, dstSize = IntSize(z, z), filterQuality = FilterQuality.High)
            }

            // Notes dripping from the app's mark on the rim into the window.
            if (calm < 1f) {
                val from = Offset(badge.toPx() * 0.2f, badge.toPx() * 0.2f)
                repeat(3) { i ->
                    val u = (drip.value + i / 3f) % 1f
                    val e = FastOutSlowInEasing.transform(u)
                    val x = from.x + (c.x - from.x) * e * 0.75f
                    val y = from.y + (c.y - from.y) * e * 0.9f
                    val s = (if (circle < 90.dp) 12.dp else 15.dp).toPx() * (0.7f + 0.3f * sin(PI.toFloat() * u))
                    translate(x - s / 2f, y - s / 2f) {
                        with(note) {
                            draw(
                                size = Size(s, s),
                                alpha = sin(PI.toFloat() * u) * (1f - calm),
                                colorFilter = ColorFilter.tint(lerp(brand, BlazeThemeColor, u)),
                            )
                        }
                    }
                }
            }
        }
        Image(
            painter = painterResource(source.logo),
            contentDescription = null,
            modifier =
                Modifier
                    .offset(x = -badge * 0.3f, y = -badge * 0.3f)
                    .size(badge)
                    .clip(CircleShape)
                    .border(2.dp, ring, CircleShape),
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(if (compact) 22.dp else 28.dp)
                    .graphicsLayer {
                        scaleX = pop
                        scaleY = pop
                    }.clip(CircleShape)
                    .background(ring)
                    .padding(2.5.dp)
                    .clip(CircleShape)
                    .background(BlazeThemeColor),
        ) {
            Icon(
                painter = painterResource(R.drawable.check),
                contentDescription = null,
                tint = Color(0xFF2A1700),
                modifier = Modifier.size(if (compact) 14.dp else 17.dp),
            )
        }
    }
}

/**
 * The songs as they are looked for: a spinner while each is searched, then its cover with an
 * amber tick when it is found here, or a grey cross when it is not. The newest stay in view and
 * the older ones slide up and fade out at the top.
 */
@Composable
private fun SongList(
    finished: List<SpotifyImport.Song>,
    searching: SpotifyImport.Song?,
    source: ImportSource,
    rows: Int,
) {
    val rowHeight = 52.dp
    val listState = rememberLazyListState()
    val count = finished.size + if (searching != null) 1 else 0
    LaunchedEffect(count) {
        if (count > rows) listState.animateScrollToItem(count - rows)
    }
    LazyColumn(
        state = listState,
        userScrollEnabled = false,
        modifier =
            Modifier
                .fillMaxWidth()
                .height(rowHeight * rows)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    if (listState.canScrollBackward) {
                        drawRect(
                            brush = Brush.verticalGradient(0f to Color.Transparent, 0.35f to Color.Black),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                },
    ) {
        items(items = finished, key = { it.index }) { song ->
            SongRow(song = song, source = source, height = rowHeight, modifier = Modifier.animateItem())
        }
        if (searching != null) {
            item(key = "searching") {
                SongRow(song = searching, source = source, height = rowHeight, modifier = Modifier.animateItem())
            }
        }
    }
}

@Composable
private fun SongRow(
    song: SpotifyImport.Song,
    source: ImportSource,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().height(height),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(source.colour.copy(alpha = 0.16f)),
        ) {
            Icon(
                painter = painterResource(R.drawable.music_note),
                contentDescription = null,
                tint = if (song.state == SpotifyImport.SongState.MISSING) MaterialTheme.colorScheme.onSurfaceVariant else source.colour,
                modifier = Modifier.size(18.dp),
            )
            if (song.thumbnail != null) {
                AsyncImage(
                    model = song.thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = song.artists,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        AnimatedContent(
            targetState = song.state,
            transitionSpec = {
                (
                    scaleIn(initialScale = 0.2f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn()
                ).togetherWith(fadeOut(tween(120)))
            },
            contentAlignment = Alignment.Center,
            label = "songState",
            modifier = Modifier.size(24.dp),
        ) { state ->
            when (state) {
                SpotifyImport.SongState.SEARCHING ->
                    CircularProgressIndicator(
                        color = BlazeThemeColor,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                    )

                SpotifyImport.SongState.FOUND ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(22.dp).clip(CircleShape).background(BlazeThemeColor),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.check),
                            contentDescription = null,
                            tint = Color(0xFF2A1700),
                            modifier = Modifier.size(15.dp),
                        )
                    }

                SpotifyImport.SongState.MISSING ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(22.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.close),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                    }
            }
        }
    }
}
