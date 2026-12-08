/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped.share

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
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.res.stringResource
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

private val Amber = Color(0xFFFFA726)
private val Ink = Color(0xFF0E0B09)
private val Soft = Color.White.copy(alpha = .68f)

private sealed interface Stage {
    data object Loading : Stage

    data object NotEnough : Stage

    data object Pick : Stage

    data class Making(val phase: YearVideoMaker.Phase, val progress: Float) : Stage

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
    var progress by remember { mutableFloatStateOf(0f) }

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
    }
    DisposableEffect(Unit) {
        onDispose {
            job?.cancel()
            view.keepScreenOn = false
            maker.cleanUp()
        }
    }

    fun start() {
        val d = data ?: return
        job?.cancel()
        view.keepScreenOn = true
        stage = Stage.Making(YearVideoMaker.Phase.FETCHING, 0f)
        job =
            scope.launch {
                stage =
                    try {
                        val (file, silent) =
                            maker.make(d, theme) { phase, p ->
                                // Fetching is the first 35 %, drawing the rest.
                                progress = if (phase == YearVideoMaker.Phase.FETCHING) p * .35f else .35f + p * .65f
                                val s = Stage.Making(phase, progress)
                                if ((stage as? Stage.Making)?.phase != phase) stage = s
                            }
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
                    Text(
                        stringResource(R.string.year_video_title),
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
                                Text(stringResource(R.string.year_video_intro), color = Soft, fontSize = 15.sp, lineHeight = 21.sp)
                                Spacer(Modifier.height(20.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    YearVideoTheme.entries.forEach { th ->
                                        ThemeCard(th, previews[th], th == theme, Modifier.weight(1f)) { theme = th }
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                Pill(stringResource(R.string.year_video_create), primary = true, modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) { start() }
                            }
                        is Stage.Making ->
                            Centered {
                                previews[theme]?.let {
                                    Image(it.asImageBitmap(), null, Modifier.height(300.dp).aspectRatio(9f / 16f).clip(RoundedCornerShape(18.dp)), contentScale = ContentScale.Crop)
                                    Spacer(Modifier.height(24.dp))
                                }
                                Text(
                                    stringResource(if (s.phase == YearVideoMaker.Phase.FETCHING) R.string.year_video_fetching else R.string.year_video_drawing),
                                    color = Color.White,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(Modifier.height(12.dp))
                                LinearProgressIndicator(
                                    progress = { progress },
                                    color = Amber,
                                    trackColor = Color.White.copy(alpha = .14f),
                                    modifier = Modifier.fillMaxWidth(.7f).height(6.dp).clip(RoundedCornerShape(3.dp)),
                                )
                                Spacer(Modifier.height(10.dp))
                                Note(stringResource(R.string.year_video_keep_open))
                            }
                        is Stage.Done -> Done(s, onAnother = { stage = Stage.Pick })
                    }
                }
            }
        }
    }
}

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
        }
        Spacer(Modifier.height(8.dp))
        Text(name, color = if (selected) Amber else Color.White, fontSize = 14.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
private fun Centered(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally, content = content)
}

@Composable
private fun Note(text: String) {
    Text(text, color = Soft, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 12.dp))
}

@Composable
private fun Pill(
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

private fun shareVideo(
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

private fun saveVideo(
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
