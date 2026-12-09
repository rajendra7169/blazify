/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.lyricvideo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.createBitmap
import androidx.media3.common.util.UnstableApi
import coil3.compose.AsyncImage
import com.blazify.music.R
import com.blazify.music.ui.screens.wrapped.components.rememberCalmMotion
import com.blazify.music.ui.screens.wrapped.share.Amber
import com.blazify.music.ui.screens.wrapped.share.GLYPHS
import com.blazify.music.ui.screens.wrapped.share.Ink
import com.blazify.music.ui.screens.wrapped.share.Note
import com.blazify.music.ui.screens.wrapped.share.Pill
import com.blazify.music.ui.screens.wrapped.share.Soft
import com.blazify.music.ui.screens.wrapped.share.saveVideo
import com.blazify.music.ui.screens.wrapped.share.shareVideo
import com.blazify.music.ui.screens.wrapped.share.Timeline
import com.blazify.music.ui.screens.wrapped.share.YearScene
import com.blazify.music.ui.screens.wrapped.share.still
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File

private sealed interface Step {
    data object Loading : Step

    data object NoTiming : Step

    data object Pick : Step

    data class Making(val render: LyricRender) : Step

    data class Done(val file: File) : Step

    data object Failed : Step
}

/** One video being made: its progress, the latest frame, and the file when it is done. */
internal class LyricRender(val spec: LyricSpec) {
    val progress = MutableStateFlow(0f)
    val phase = MutableStateFlow(LyricVideoMaker.Phase.SONG)
    val frame = MutableStateFlow<Bitmap?>(null)
    lateinit var result: Deferred<File>
}

/**
 * The lyric video: the lines picked on the lyrics screen, sung word by word over the song's own
 * sound, in a look of the person's choosing. Pick a look, wait a few seconds, share or save.
 */
@OptIn(UnstableApi::class)
@Composable
fun LyricVideoDialog(
    request: LyricVideoRequest,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val maker = remember { LyricVideoMaker(context) }
    var step by remember { mutableStateOf<Step>(Step.Loading) }
    var data by remember { mutableStateOf<LyricVideoData?>(null) }
    var look by remember { mutableStateOf(LyricVideoLook.COVER) }
    var style by remember { mutableStateOf(LyricTextStyle.KARAOKE) }
    var photos by remember { mutableStateOf(PhotoSet.NONE) }
    var place by remember { mutableStateOf(TextPlace()) }
    // True once the song's sound is in and its beats found: previews then change on the beat.
    var beatsReady by remember { mutableStateOf(false) }
    var addingPhotos by remember { mutableStateOf(false) }
    var withSound by remember { mutableStateOf(true) }
    // Keyed by the video's id, so each style and set of photos has its own still and file.
    val previews = remember { mutableStateMapOf<String, Bitmap>() }
    val made = remember { mutableStateMapOf<String, Boolean>() }
    val renders = remember { HashMap<String, LyricRender>() }
    // Its own scope, so a look that fails never takes the screen's other work down with it.
    val renderScope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Default) }

    fun specOf(l: LyricVideoLook) = if (l == LyricVideoLook.CUSTOM) LyricSpec(l, style, photos, place) else LyricSpec(l)
    val spec = specOf(look)

    fun stillTime(d: LyricVideoData): Float {
        val first = d.lines.firstOrNull() ?: return d.seconds / 2f
        return first.start + (first.end - first.start) * .6f
    }

    fun render(
        d: LyricVideoData,
        sp: LyricSpec,
    ): LyricRender {
        renders[sp.id]?.takeIf { it.result.isActive || it.result.isCompleted && !it.result.isCancelled }?.let { return it }
        val r = LyricRender(sp)
        r.result =
            renderScope.async {
                maker.make(
                    d,
                    sp,
                    progress = { ph, p ->
                        r.phase.value = ph
                        r.progress.value = if (ph == LyricVideoMaker.Phase.SONG) p * .15f else .15f + p * .85f
                    },
                    preview = { r.frame.value = it },
                )
            }
        renders[sp.id] = r
        return r
    }

    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PHOTOS)) { picked ->
            if (picked.isEmpty()) return@rememberLauncherForActivityResult
            scope.launch {
                addingPhotos = true
                val all = (photos.uris + picked).distinct().take(MAX_PHOTOS)
                photos = runCatching { maker.photos(all, photos) }.onFailure { Timber.tag("LyricVideo").e(it) }.getOrDefault(photos)
                addingPhotos = false
                look = LyricVideoLook.CUSTOM
            }
        }

    fun pickPhotos() = picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    LaunchedEffect(Unit) {
        val d = runCatching { maker.load(request) }.onFailure { Timber.tag("LyricVideo").e(it) }.getOrNull()
        if (d == null) {
            step = if (LyricClip.synced(request.entries)) Step.Failed else Step.NoTiming
            return@LaunchedEffect
        }
        data = d
        step = Step.Pick
        // Each preview is a real frame, partway through the first line.
        val t = stillTime(d)
        val specs = LyricVideoLook.entries.map { specOf(it) }
        withContext(Dispatchers.Default) {
            specs.forEach { sp -> previews[sp.id] = maker.scene(d, sp).still(t, 432) }
        }
        withContext(Dispatchers.IO) { specs.filter { maker.ready(d, it) != null } }.forEach { made[it.id] = true }
        runCatching { maker.prepare(d) }.onFailure { Timber.tag("LyricVideo").w(it, "No beats") }
        previews.keys.filter { it.startsWith("custom") }.forEach { previews.remove(it) }
        beatsReady = true
    }
    // Your style's still follows its text animation, photos and text place.
    LaunchedEffect(data, style, photos, place, beatsReady) {
        val d = data ?: return@LaunchedEffect
        delay(250)
        val sp = specOf(LyricVideoLook.CUSTOM)
        if (previews[sp.id] == null) previews[sp.id] = withContext(Dispatchers.Default) { maker.scene(d, sp).still(stillTime(d), 432) }
        if (made[sp.id] == null) made[sp.id] = withContext(Dispatchers.IO) { maker.ready(d, sp) != null }
    }
    // The video picked starts being made a moment after it is picked, so Make usually finds it
    // done. One left behind is stopped unless it is nearly done.
    LaunchedEffect(spec.id, step is Step.Pick, data) {
        val d = data ?: return@LaunchedEffect
        val sp = spec
        if (step !is Step.Pick || made[sp.id] == true) return@LaunchedEffect
        delay(1200)
        renders.values.filter { it.spec.id != sp.id && it.result.isActive && it.progress.value < .6f }.forEach {
            it.result.cancel()
            renders.remove(it.spec.id)
        }
        val r = render(d, sp)
        if (runCatching { r.result.await() }.isSuccess) made[sp.id] = true else if (renders[sp.id] === r) renders.remove(sp.id)
    }
    DisposableEffect(Unit) {
        onDispose {
            renderScope.cancel()
            view.keepScreenOn = false
            maker.cleanUp()
        }
    }

    fun start() {
        val d = data ?: return
        val sp = spec
        view.keepScreenOn = true
        val r = render(d, sp)
        step = Step.Making(r)
        scope.launch {
            step =
                try {
                    val file = r.result.await()
                    made[sp.id] = true
                    Step.Done(if (withSound) file else maker.withoutSound(file))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    Timber.tag("LyricVideo").e(e, "Lyric video failed")
                    renders.remove(sp.id)
                    Step.Failed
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
                        if (step is Step.Pick) "" else stringResource(R.string.lyric_video_title),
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
                    targetState = step::class,
                    transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(160)) },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    label = "step",
                ) { _ ->
                    when (val s = step) {
                        Step.Loading -> Centered { CircularProgressIndicator(color = Amber) }
                        Step.NoTiming -> Centered { Note(stringResource(R.string.lyric_video_no_timing)) }
                        Step.Failed ->
                            Centered {
                                Note(stringResource(R.string.year_video_failed))
                                Spacer(Modifier.height(20.dp))
                                Pill(stringResource(R.string.year_video_try_again), primary = true) { if (data != null) step = Step.Pick else onDismiss() }
                            }
                        Step.Pick ->
                            Pick(
                                request = request,
                                data = data,
                                maker = maker,
                                look = look,
                                specOf = ::specOf,
                                previews = previews,
                                made = made,
                                renders = renders,
                                withSound = withSound,
                                style = style,
                                photos = photos,
                                place = place,
                                beatsReady = beatsReady,
                                onPlace = { place = it },
                                addingPhotos = addingPhotos,
                                onLook = { look = it },
                                onSound = { withSound = it },
                                onStyle = { style = it },
                                onAddPhotos = { pickPhotos() },
                                onRemovePhoto = { u ->
                                    val i = photos.uris.indexOf(u)
                                    if (i >= 0) photos = PhotoSet(photos.uris.filterIndexed { k, _ -> k != i }, photos.bitmaps.filterIndexed { k, _ -> k != i })
                                },
                                onMake = { start() },
                            )
                        is Step.Making -> Making(s.render, data)
                        is Step.Done ->
                            Done(
                                file = s.file,
                                startAt = if (withSound) null else data?.songStartMs,
                                onAnother = { step = Step.Pick },
                            )
                    }
                }
            }
        }
    }
}

@Composable
private fun Pick(
    request: LyricVideoRequest,
    data: LyricVideoData?,
    maker: LyricVideoMaker,
    look: LyricVideoLook,
    specOf: (LyricVideoLook) -> LyricSpec,
    previews: Map<String, Bitmap>,
    made: Map<String, Boolean>,
    renders: Map<String, LyricRender>,
    withSound: Boolean,
    style: LyricTextStyle,
    photos: PhotoSet,
    place: TextPlace,
    beatsReady: Boolean,
    onPlace: (TextPlace) -> Unit,
    addingPhotos: Boolean,
    onLook: (LyricVideoLook) -> Unit,
    onSound: (Boolean) -> Unit,
    onStyle: (LyricTextStyle) -> Unit,
    onAddPhotos: () -> Unit,
    onRemovePhoto: (Uri) -> Unit,
    onMake: () -> Unit,
) {
    val scroll = rememberScrollState()
    val gap = with(LocalDensity.current) { 10.dp.roundToPx() }
    var panelTop by remember { mutableIntStateOf(0) }
    // Picking Your style scrolls its preview up to the top, whole, with the choices below it.
    LaunchedEffect(look) {
        if (look == LyricVideoLook.CUSTOM) {
            delay(80)
            scroll.animateScrollTo((panelTop - gap).coerceIn(0, scroll.maxValue))
        }
    }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(scroll)) {
            Spacer(Modifier.height(12.dp))
            Text(
                "BLAZIFY · " + stringResource(R.string.lyric_video_eyebrow).uppercase(),
                color = Amber,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.5.sp,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.lyric_video_title),
                color = Color.White,
                fontSize = 40.sp,
                lineHeight = 44.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.lyric_video_meta, request.title, data?.seconds?.let { Math.round(it) } ?: 0),
                color = Soft,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(22.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                LyricVideoLook.entries.forEach { l ->
                    val sp = specOf(l)
                    LookCard(l, previews[sp.id], l == look, made[sp.id] == true, renders[sp.id], Modifier.weight(1f)) { onLook(l) }
                }
            }
            if (look == LyricVideoLook.CUSTOM && data != null) {
                Spacer(Modifier.height(22.dp).onGloballyPositioned { panelTop = it.positionInParent().y.toInt() + it.size.height })
                StylePanel(
                    data = data,
                    maker = maker,
                    spec = specOf(LyricVideoLook.CUSTOM),
                    still = previews[specOf(LyricVideoLook.CUSTOM).id],
                    style = style,
                    onStyle = onStyle,
                    place = place,
                    beatsReady = beatsReady,
                    onPlace = onPlace,
                )
                Spacer(Modifier.height(20.dp))
                PhotoRow(photos = photos, adding = addingPhotos, onAdd = onAddPhotos, onRemove = onRemovePhoto)
            }
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { onSound(!withSound) }) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.lyric_video_sound), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        stringResource(if (withSound) R.string.lyric_video_sound_on else R.string.lyric_video_sound_off),
                        color = Soft,
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = withSound,
                    onCheckedChange = onSound,
                    colors = SwitchDefaults.colors(checkedTrackColor = Amber, checkedThumbColor = Ink),
                )
            }
            Spacer(Modifier.height(16.dp))
        }
        Text(stringResource(R.string.lyric_video_personal), color = Soft.copy(alpha = .5f), fontSize = 11.sp, lineHeight = 15.sp)
        Spacer(Modifier.height(10.dp))
        Pill(stringResource(R.string.year_video_create), primary = true, modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) { onMake() }
    }
}

/** Your style: the video moving in the text animation picked, and the animations to pick from. */
@Composable
private fun StylePanel(
    data: LyricVideoData,
    maker: LyricVideoMaker,
    spec: LyricSpec,
    still: Bitmap?,
    style: LyricTextStyle,
    onStyle: (LyricTextStyle) -> Unit,
    place: TextPlace,
    beatsReady: Boolean,
    onPlace: (TextPlace) -> Unit,
) {
    Row(Modifier.fillMaxWidth()) {
        LivePreview(
            data,
            maker,
            spec,
            still,
            beatsReady,
            place,
            onPlace,
            Modifier.height(340.dp).aspectRatio(9f / 16f).clip(RoundedCornerShape(16.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                stringResource(R.string.lyric_video_text_style).uppercase(),
                color = Amber,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp,
            )
            Spacer(Modifier.height(2.dp))
            LyricTextStyle.entries.forEach { s ->
                val on = s == style
                Text(
                    stringResource(styleName(s)),
                    color = if (on) Ink else Color.White,
                    fontSize = 14.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(50))
                            .background(if (on) Amber else Color.White.copy(alpha = .08f))
                            .clickable { onStyle(s) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
            Spacer(Modifier.height(4.dp))
            // Size, for those who would rather tap than pinch.
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                SizeButton("A−", stringResource(R.string.lyric_video_smaller), Modifier.weight(1f)) {
                    onPlace(place.copy(scale = sized(place.scale - .1f)))
                }
                SizeButton("A+", stringResource(R.string.lyric_video_bigger), Modifier.weight(1f)) {
                    onPlace(place.copy(scale = sized(place.scale + .1f)))
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.lyric_video_text_hint), color = Soft, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.weight(1f))
        if (place != TextPlace()) {
            TextButton(onClick = { onPlace(TextPlace()) }) { Text(stringResource(R.string.lyric_video_reset), color = Amber) }
        }
    }
}

@Composable
private fun SizeButton(
    label: String,
    description: String,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .height(34.dp)
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = .08f))
            .clickable(onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

/** Sizes in steps of 0.05 between the smallest and biggest allowed, so each makes one video. */
private fun sized(x: Float) = (Math.round(x * 20f) / 20f).coerceIn(TextPlace.MIN_SCALE, TextPlace.MAX_SCALE)

/**
 * The video playing in small, drawn as it plays so a new animation shows at once; drag the words
 * to move them and pinch to size them. Frames go straight to the draw step (no recomposition),
 * about 25 a second; a move only shifts the words, a new size makes the scene again. Phones that
 * keep motion down get the still, and can still move the words.
 */
@Composable
private fun LivePreview(
    data: LyricVideoData,
    maker: LyricVideoMaker,
    spec: LyricSpec,
    still: Bitmap?,
    beatsReady: Boolean,
    place: TextPlace,
    onPlace: (TextPlace) -> Unit,
    modifier: Modifier,
) {
    val calm = rememberCalmMotion()
    val holder = remember { arrayOfNulls<Bitmap>(1) }
    val sceneRef = remember { arrayOfNulls<YearScene>(1) }
    val tick = remember { mutableIntStateOf(0) }
    val paint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }
    val current by rememberUpdatedState(place)
    val latestOnPlace by rememberUpdatedState(onPlace)
    // Pinches add up here, so many small steps still reach the next size.
    val rawScale = remember { mutableFloatStateOf(place.scale) }
    LaunchedEffect(place.scale) { if (sized(rawScale.floatValue) != place.scale) rawScale.floatValue = place.scale }

    // The scene, made again only when what is baked into it changes.
    LaunchedEffect(spec.style, spec.photos.key, place.scale, beatsReady, calm) {
        if (calm) return@LaunchedEffect
        sceneRef[0] = withContext(Dispatchers.Default) { maker.scene(data, spec) }
    }
    LaunchedEffect(calm) {
        holder[0] = null
        if (calm) return@LaunchedEffect
        val first = data.lines.firstOrNull() ?: return@LaunchedEffect
        val from = (first.start - .4f).coerceAtLeast(0f)
        val to = minOf(data.seconds, (data.lines.getOrNull(2)?.end ?: data.lines.getOrNull(1)?.end ?: first.end) + .4f, from + 9f)
        if (to - from < .5f) return@LaunchedEffect
        val w = 270
        val h = 480
        val bufs = Array(3) { createBitmap(w, h) }
        withContext(Dispatchers.Default) {
            val t0 = System.nanoTime()
            var i = 0
            while (isActive) {
                val began = System.nanoTime()
                val scene = sceneRef[0]
                if (scene != null) {
                    (scene as? StyleLyricScene)?.place = current
                    val el = ((began - t0) / 1e9f) % (to - from)
                    val b = bufs[i % 3]
                    val c = Canvas(b)
                    c.scale(w / Timeline.W, h / Timeline.H)
                    scene.draw(c, from + el)
                    holder[0] = b
                    tick.intValue++
                    i++
                }
                delay((40 - (System.nanoTime() - began) / 1_000_000).coerceAtLeast(8))
            }
        }
    }
    Box(
        modifier
            .background(Color.White.copy(alpha = .06f))
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val p = current
                    rawScale.floatValue = (rawScale.floatValue * zoom).coerceIn(TextPlace.MIN_SCALE, TextPlace.MAX_SCALE)
                    latestOnPlace(
                        p.copy(
                            x = (p.x + pan.x / size.width).coerceIn(0f, 1f),
                            y = (p.y + pan.y / size.height).coerceIn(0f, 1f),
                            scale = sized(rawScale.floatValue),
                        ),
                    )
                }
            }.drawBehind {
                tick.intValue
                val b = holder[0] ?: still ?: return@drawBehind
                drawIntoCanvas { it.nativeCanvas.drawBitmap(b, null, RectF(0f, 0f, size.width, size.height), paint) }
            },
    )
}

@Composable
private fun PhotoRow(
    photos: PhotoSet,
    adding: Boolean,
    onAdd: () -> Unit,
    onRemove: (Uri) -> Unit,
) {
    Text(
        stringResource(R.string.lyric_video_photos).uppercase(),
        color = Amber,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.5.sp,
    )
    Spacer(Modifier.height(4.dp))
    Text(stringResource(R.string.lyric_video_photos_hint, MAX_PHOTOS), color = Soft, fontSize = 13.sp, lineHeight = 17.sp)
    Spacer(Modifier.height(10.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (photos.uris.size < MAX_PHOTOS) {
            item {
                Box(
                    Modifier
                        .size(width = 64.dp, height = 96.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = .08f))
                        .border(1.dp, Color.White.copy(alpha = .18f), RoundedCornerShape(12.dp))
                        .clickable(enabled = !adding, onClick = onAdd),
                    contentAlignment = Alignment.Center,
                ) {
                    if (adding) {
                        CircularProgressIndicator(color = Amber, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    } else {
                        Icon(painterResource(R.drawable.add), stringResource(R.string.lyric_video_photos_add), tint = Color.White)
                    }
                }
            }
        }
        items(photos.uris, key = { it.toString() }) { u ->
            Box(Modifier.size(width = 64.dp, height = 96.dp)) {
                AsyncImage(
                    model = u,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)),
                )
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(22.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = .6f))
                        .clickable { onRemove(u) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.close), stringResource(R.string.lyric_video_photo_remove), tint = Color.White, modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}

private fun styleName(s: LyricTextStyle) =
    when (s) {
        LyricTextStyle.KARAOKE -> R.string.lyric_style_karaoke
        LyricTextStyle.POP -> R.string.lyric_style_pop
        LyricTextStyle.TYPEWRITER -> R.string.lyric_style_typewriter
        LyricTextStyle.BLUR -> R.string.lyric_style_blur
        LyricTextStyle.RISE -> R.string.lyric_style_rise
        LyricTextStyle.NEON -> R.string.lyric_style_neon
        LyricTextStyle.ONE_WORD -> R.string.lyric_style_one_word
    }

private const val MAX_PHOTOS = 10

@Composable
private fun LookCard(
    look: LyricVideoLook,
    preview: Bitmap?,
    selected: Boolean,
    ready: Boolean,
    render: LyricRender?,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val name =
        stringResource(
            when (look) {
                LyricVideoLook.COVER -> R.string.lyric_video_look_cover
                LyricVideoLook.POSTER -> R.string.lyric_video_look_poster
                LyricVideoLook.PAPER -> R.string.year_video_theme_paper
                LyricVideoLook.CUSTOM -> R.string.lyric_video_look_custom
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
        Text(name, color = if (selected) Amber else Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth(.7f).height(4.dp)) {
            if (render != null && !ready && render.result.isActive) {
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

/** The wait, as the year video's: the video taking shape, a turning spark, what is happening. */
@Composable
private fun Making(
    r: LyricRender,
    data: LyricVideoData?,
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
    val drawn = ((progress - .15f) / .85f).coerceIn(0f, 1f)
    val lines = data?.lines.orEmpty()
    val step =
        when {
            phase == LyricVideoMaker.Phase.SONG -> stringResource(R.string.lyric_video_step_song)
            drawn >= .985f || lines.isEmpty() -> stringResource(R.string.year_video_step_finishing)
            else -> {
                val t = drawn * (data?.seconds ?: 1f)
                val k = (lines.indexOfLast { t >= it.start - .25f }).coerceAtLeast(0)
                stringResource(R.string.lyric_video_step_line, k + 1, lines.size)
            }
        }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.height(300.dp).aspectRatio(9f / 16f).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = .06f))) {
            frame?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
        Spacer(Modifier.height(26.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(GLYPHS[tick % GLYPHS.size], color = Amber, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(28.dp))
            Text("${verbs[(tick / 12) % verbs.size]}…", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(10.dp))
            Text("${(progress * 100).toInt()}%", color = Amber, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        Text(step, color = Soft, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(14.dp))
        LinearProgressIndicator(
            progress = { progress },
            color = Amber,
            trackColor = Color.White.copy(alpha = .14f),
            modifier = Modifier.fillMaxWidth(.7f).height(6.dp).clip(RoundedCornerShape(3.dp)),
        )
        Spacer(Modifier.height(10.dp))
        Note(stringResource(R.string.year_video_keep_open))
    }
}

@Composable
private fun Done(
    file: File,
    startAt: Long?,
    onAnother: () -> Unit,
) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(8.dp))
        Box(Modifier.weight(1f).aspectRatio(9f / 16f).clip(RoundedCornerShape(20.dp)).background(Color.Black)) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setVideoURI(Uri.fromFile(file))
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
        // Without sound: where to start the song in the app it is posted to, so the words land.
        if (startAt != null) {
            Spacer(Modifier.height(10.dp))
            val s = startAt / 1000
            Note(stringResource(R.string.lyric_video_start_at, "%d:%02d".format(s / 60, s % 60)))
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Pill(stringResource(R.string.year_video_share), primary = true, modifier = Modifier.weight(1f)) { shareVideo(context, file) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Pill(stringResource(R.string.year_video_save), primary = false, modifier = Modifier.weight(1f)) {
                    val ok = runCatching { saveVideo(context, file) }.isSuccess
                    Toast.makeText(context, if (ok) R.string.year_video_saved else R.string.year_video_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        TextButton(onClick = onAnother) { Text(stringResource(R.string.year_video_another), color = Soft) }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun Centered(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally, content = content)
}
