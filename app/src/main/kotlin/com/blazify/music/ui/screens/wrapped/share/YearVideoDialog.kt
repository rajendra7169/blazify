/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped.share

import kotlinx.coroutines.delay
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import android.widget.VideoView
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.media3.common.util.UnstableApi
import com.blazify.music.R
import com.blazify.music.ui.screens.wrapped.WrappedConstants
import com.blazify.music.ui.screens.wrapped.WrappedState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File

internal val Amber = Color(0xFFFFA726)
internal val Ink = Color(0xFF0E0B09)
internal val Soft = Color.White.copy(alpha = .68f)

private sealed interface Stage {
    data object Loading : Stage

    data object NotEnough : Stage

    data object Pick : Stage

    data class Making(val render: YearVideoRenders.Render) : Stage

    data class Done(val file: File, val silent: Int) : Stage

    data object Failed : Stage
}

/** The Year in Music video: pick a look (real frames as previews), wait, then share or save. */
@OptIn(UnstableApi::class)
@Composable
fun YearVideoDialog(
    state: WrappedState,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val maker = remember { YearVideoMaker(context) }
    var stage by remember { mutableStateOf<Stage>(Stage.Loading) }
    var data by remember { mutableStateOf<YearVideoData?>(null) }
    var theme by remember { mutableStateOf(YearVideoTheme.VINYL) }
    val previews = remember { mutableStateMapOf<YearVideoTheme, android.graphics.Bitmap>() }
    var job by remember { mutableStateOf<Job?>(null) }
    // Looks already made for this year, marked Ready in the picker.
    val made = remember { mutableStateMapOf<YearVideoTheme, Boolean>() }
    var previewsDone by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val d = runCatching { maker.load(state, WrappedConstants.year()) }.onFailure { Timber.tag("YearVideo").e(it) }.getOrNull()
        if (d == null) {
            stage = if (state.topSongs.size < 5) Stage.NotEnough else Stage.Failed
            return@LaunchedEffect
        }
        data = d
        stage = Stage.Pick
        // Each preview is the real renderer's frame from #1's scene.
        withContext(Dispatchers.Default) {
            YearVideoTheme.entries.forEach { th -> previews[th] = maker.scene(d, th).still(Timeline.SONG[4] + 3.2f, 432) }
        }
        withContext(Dispatchers.IO) { YearVideoTheme.entries.filter { maker.ready(d, it) != null } }.forEach { made[it] = true }
        previewsDone = true
    }
    // Looks made in the background are marked Ready as they finish, and each card shows its
    // own bar while it is being made.
    val active by YearVideoRenders.active.collectAsState()
    LaunchedEffect(Unit) { YearVideoRenders.finished.collect { made[it] = true } }
    // The look picked starts being made while the picker is still open, once it has been the
    // choice for a moment, and the other looks after it, so pressing Make usually finds the
    // video done and trying another look needs no wait either.
    LaunchedEffect(theme, previewsDone, stage is Stage.Pick) {
        val d = data ?: return@LaunchedEffect
        if (!previewsDone || stage !is Stage.Pick) return@LaunchedEffect
        if (made[theme] != true) {
            delay(1200)
            YearVideoRenders.stopBackground(except = theme)
            val r = YearVideoRenders.request(maker, d, theme, background = true)
            if (runCatching { r.result.await() }.isFailure) return@LaunchedEffect
        }
        YearVideoRenders.makeOthers(maker, d, theme)
    }
    DisposableEffect(Unit) {
        onDispose {
            job?.cancel()
            YearVideoRenders.stopAll()
            view.keepScreenOn = false
            maker.cleanUp()
        }
    }

    fun start() {
        val d = data ?: return
        job?.cancel()
        view.keepScreenOn = true
        val picked = theme
        val r = YearVideoRenders.request(maker, d, picked)
        stage = Stage.Making(r)
        job =
            scope.launch {
                stage =
                    try {
                        val (file, silent) = r.result.await()
                        made[picked] = true
                        // The other looks are made behind this one, so trying another is quick.
                        YearVideoRenders.makeOthers(maker, d, picked)
                        Stage.Done(file, silent)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        Timber.tag("YearVideo").e(e, "Video failed")
                        Stage.Failed
                    } finally {
                        view.keepScreenOn = false
                    }
            }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(Modifier.fillMaxSize().background(Ink).statusBarsPadding().navigationBarsPadding()) {
            Column(Modifier.fillMaxSize().padding(horizontal = 22.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    // The picker has the big heading of its own; the other steps keep a small one
                    // here, as the video needs the room.
                    Text(
                        if (stage is Stage.Pick) "" else stringResource(R.string.year_video_title),
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(painterResource(R.drawable.close), stringResource(R.string.close), tint = Color.White)
                    }
                }
                AnimatedContent(
                    targetState = stage::class,
                    transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(160)) },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    label = "stage",
                ) { _ ->
                    when (val s = stage) {
                        Stage.Loading -> Centered { CircularProgressIndicator(color = Amber); Spacer(Modifier.height(16.dp)); Note(stringResource(R.string.year_video_getting_ready)) }
                        Stage.NotEnough -> Centered { Note(stringResource(R.string.year_video_need_five)) }
                        Stage.Failed ->
                            Centered {
                                Note(stringResource(R.string.year_video_failed))
                                Spacer(Modifier.height(20.dp))
                                Pill(stringResource(R.string.year_video_try_again), primary = true) { if (data != null) stage = Stage.Pick else onDismiss() }
                            }
                        Stage.Pick ->
                            Column(Modifier.fillMaxSize()) {
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    "BLAZIFY · " + stringResource(R.string.wrapped_group_title).uppercase() + " " + WrappedConstants.year(),
                                    color = Amber,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 2.5.sp,
                                )
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    stringResource(R.string.year_video_title),
                                    color = Color.White,
                                    fontSize = 42.sp,
                                    lineHeight = 46.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    style = androidx.compose.ui.text.TextStyle(lineBreak = androidx.compose.ui.text.style.LineBreak.Heading),
                                )
                                Spacer(Modifier.height(14.dp))
                                Text(stringResource(R.string.year_video_intro), color = Soft, fontSize = 15.sp, lineHeight = 21.sp)
                                Spacer(Modifier.height(28.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    YearVideoTheme.entries.forEach { th ->
                                        ThemeCard(th, previews[th], th == theme, made[th] == true, active[th], Modifier.weight(1f)) { theme = th }
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                Pill(stringResource(R.string.year_video_create), primary = true, modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) { start() }
                            }
                        is Stage.Making -> Making(s.render, data, previews[s.render.theme])
                        is Stage.Done -> Done(s, onAnother = { stage = Stage.Pick })
                    }
                }
            }
        }
    }
}

/**
 * The wait, kept lively and honest: the video's latest frame as it is drawn, a glyph that never
 * stops turning, a word that changes every moment, and underneath, what is really happening —
 * which song is being fetched, which part of the video is being drawn — with the time left.
 */
@Composable
private fun Making(
    r: YearVideoRenders.Render,
    data: YearVideoData?,
    still: android.graphics.Bitmap?,
) {
    val phase by r.phase.collectAsState()
    val progress by r.progress.collectAsState()
    val frame by r.frame.collectAsState()
    val verbs = stringArrayResource(R.array.year_video_verbs)
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(130)
            tick++
        }
    }
    // Time left, from how fast the drawing has gone so far.
    var drawStart by remember { mutableStateOf<Pair<Long, Float>?>(null) }
    LaunchedEffect(phase) {
        if (phase == YearVideoMaker.Phase.DRAWING && r.progress.value < .999f) drawStart = System.nanoTime() to r.progress.value
    }
    val left =
        drawStart?.let { (t0, p0) ->
            val secs = (System.nanoTime() - t0) / 1e9f
            val rate = (progress - p0) / secs
            if (secs < 2f || rate <= 0f) null else ((1f - progress) / rate).toInt().coerceAtLeast(1)
        }
    val drawn = ((progress - .35f) / .65f).coerceIn(0f, 1f)
    val step =
        when {
            phase == YearVideoMaker.Phase.FETCHING && progress < .35f ->
                stringResource(R.string.year_video_step_songs, (progress / .35f * 5).toInt().coerceIn(0, 4) + 1, 5)
            drawn <= 0f -> stringResource(R.string.year_video_step_mixing)
            drawn >= .985f -> stringResource(R.string.year_video_step_finishing)
            else -> {
                val t = drawn * Timeline.TOTAL
                val k = (4 downTo 0).firstOrNull { t >= Timeline.moveStart(it) } ?: -1
                val song = data?.songs?.getOrNull(k)
                when {
                    t >= Timeline.END -> stringResource(R.string.year_video_step_end)
                    t >= Timeline.COLLECT -> stringResource(R.string.year_video_step_five)
                    k >= 0 && song != null -> stringResource(R.string.year_video_step_song, 5 - k, song.title)
                    else -> stringResource(R.string.year_video_step_minutes)
                }
            }
        }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        val shown = frame ?: still
        Box(Modifier.height(300.dp).aspectRatio(9f / 16f).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = .06f))) {
            if (shown != null) Image(shown.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Spacer(Modifier.height(26.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(GLYPHS[tick % GLYPHS.size], color = Amber, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(28.dp))
            Text("${verbs[(tick / 12) % verbs.size]}…", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(10.dp))
            Text("${(progress * 100).toInt()}%", color = Amber, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        Text(step, color = Soft, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 24.dp))
        Spacer(Modifier.height(14.dp))
        LinearProgressIndicator(
            progress = { progress },
            color = Amber,
            trackColor = Color.White.copy(alpha = .14f),
            modifier = Modifier.fillMaxWidth(.7f).height(6.dp).clip(RoundedCornerShape(3.dp)),
        )
        Spacer(Modifier.height(10.dp))
        Note(if (left != null) stringResource(R.string.year_video_left, left) else stringResource(R.string.year_video_keep_open))
    }
}

/** Turns like a spark: out, then back in. */
internal val GLYPHS = listOf("·", "✢", "✳", "✶", "✻", "✽", "✻", "✶", "✳", "✢")

@Composable
private fun Done(
    s: Stage.Done,
    onAnother: () -> Unit,
) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(8.dp))
        Box(Modifier.weight(1f).aspectRatio(9f / 16f).clip(RoundedCornerShape(20.dp)).background(Color.Black)) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setVideoURI(Uri.fromFile(s.file))
                        setOnPreparedListener { mp ->
                            mp.isLooping = true
                            start()
                        }
                    }
                },
                onRelease = { it.stopPlayback() },
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (s.silent > 0) {
            Spacer(Modifier.height(10.dp))
            Note(stringResource(R.string.year_video_some_silent, s.silent))
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Pill(stringResource(R.string.year_video_share), primary = true, modifier = Modifier.weight(1f)) { shareVideo(context, s.file) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Pill(stringResource(R.string.year_video_save), primary = false, modifier = Modifier.weight(1f)) {
                    val ok = runCatching { saveVideo(context, s.file) }.isSuccess
                    Toast.makeText(context, if (ok) R.string.year_video_saved else R.string.year_video_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        androidx.compose.material3.TextButton(onClick = onAnother) {
            Text(stringResource(R.string.year_video_another), color = Soft)
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun ThemeCard(
    theme: YearVideoTheme,
    preview: android.graphics.Bitmap?,
    selected: Boolean,
    ready: Boolean,
    render: YearVideoRenders.Render?,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val name =
        stringResource(
            when (theme) {
                YearVideoTheme.VINYL -> R.string.year_video_theme_vinyl
                YearVideoTheme.NEON -> R.string.year_video_theme_neon
                YearVideoTheme.PAPER -> R.string.year_video_theme_paper
            },
        )
    Column(modifier.clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(9f / 16f)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = .06f))
                .border(if (selected) 2.5.dp else 1.dp, if (selected) Amber else Color.White.copy(alpha = .12f), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (preview != null) {
                Image(preview.asImageBitmap(), name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                CircularProgressIndicator(color = Amber, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
            }
            // Already made: Create shows it at once.
            if (ready) {
                Text(
                    stringResource(R.string.year_video_ready),
                    color = Ink,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Amber)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(name, color = if (selected) Amber else Color.White, fontSize = 14.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
        // While this look is being made: a thin bar, gone once it is Ready. The space stays, so
        // the row never jumps.
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth(.7f).height(4.dp)) {
            if (render != null && !ready) {
                val p by render.progress.collectAsState()
                LinearProgressIndicator(
                    progress = { p },
                    color = Amber,
                    trackColor = Color.White.copy(alpha = .14f),
                    drawStopIndicator = {},
                    gapSize = 0.dp,
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(2.dp)),
                )
            }
        }
    }
}

@Composable
private fun Centered(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally, content = content)
}

@Composable
internal fun Note(text: String) {
    Text(text, color = Soft, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 12.dp))
}

@Composable
internal fun Pill(
    text: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    if (primary) {
        Button(
            onClick = onClick,
            shape = RoundedCornerShape(28.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Amber, contentColor = Color(0xFF1A0E00)),
            modifier = modifier.height(54.dp),
        ) { Text(text, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
    } else {
        OutlinedButton(
            onClick = onClick,
            shape = RoundedCornerShape(28.dp),
            border = BorderStroke(1.5.dp, Amber),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            modifier = modifier.height(54.dp),
        ) { Text(text, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
    }
}

internal fun shareVideo(
    context: Context,
    file: File,
) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.FileProvider", file)
    val send =
        Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

internal fun saveVideo(
    context: Context,
    file: File,
) {
    val values =
        ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Blazify")
        }
    val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: error("No MediaStore entry")
    context.contentResolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
}
