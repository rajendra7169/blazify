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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.createBitmap
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.media3.common.util.UnstableApi
import com.blazify.music.R
import com.blazify.music.ui.screens.wrapped.components.rememberCalmMotion
import com.blazify.music.ui.screens.wrapped.share.GLYPHS
import com.blazify.music.ui.screens.wrapped.share.Timeline
import com.blazify.music.ui.screens.wrapped.share.YearScene
import com.blazify.music.ui.screens.wrapped.share.saveVideo
import com.blazify.music.ui.screens.wrapped.share.shareVideo
import com.blazify.music.ui.screens.wrapped.share.still
import com.blazify.music.utils.dataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File

/** The last Your style made, so the next video starts from it, and the last look picked. */
private val LyricStyleKey = stringPreferencesKey("lyricVideoStyle")
private val LyricLookKey = stringPreferencesKey("lyricVideoLook")
private val LyricSimpleKey = stringPreferencesKey("lyricVideoSimple")

private sealed interface Step {
    data object Loading : Step

    data object NoTiming : Step

    data object Pick : Step

    data class Making(val render: LyricRender, val frameH: Float) : Step

    data class Done(val file: File, val frameH: Float) : Step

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
 * sound, in a look of the person's choosing. Pick a look, change what you like, share or save.
 * Follows the app's light or dark theme, and sits side by side when the screen is wide.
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
    // Opened straight from the lyrics screen: start on choosing the part of the song.
    val ed =
        remember {
            LyricEditorState().apply {
                if (request.direct) {
                    LyricClip.of(request.entries, request.selected, request.durationMs)?.let { c ->
                        start(ClipEdits(length = ClipLength.CUSTOM, fromMs = c.startMs, toMs = c.endMs))
                    }
                }
            }
        }
    var step by remember { mutableStateOf<Step>(Step.Loading) }
    var data by remember { mutableStateOf<LyricVideoData?>(null) }
    var look by remember { mutableStateOf(LyricVideoLook.COVER) }
    var tool by remember { mutableStateOf(if (request.direct) LyricTool.LENGTH else LyricTool.ANIMATION) }
    // True once the song's sound is in and its beats found: previews then change on the beat.
    var beatsReady by remember { mutableStateOf(false) }
    var addingPhotos by remember { mutableStateOf(false) }
    var withSound by remember { mutableStateOf(true) }
    var colours by remember { mutableStateOf(emptyList<Int>()) }
    var fonts by remember { mutableStateOf(listOf<Pair<LyricFont, FontFamily?>>(LyricFont.AUTO to null)) }
    // Keyed by the video's id, so each look and choice has its own still and file.
    val previews = remember { mutableStateMapOf<String, Bitmap>() }
    val made = remember { mutableStateMapOf<String, Boolean>() }
    val renders = remember { HashMap<String, LyricRender>() }
    // Its own scope, so a look that fails never takes the screen's other work down with it.
    val renderScope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Default) }

    fun specOf(l: LyricVideoLook) =
        when (l) {
            LyricVideoLook.CUSTOM -> LyricSpec(l, ed.text, ed.photos)
            LyricVideoLook.PHOTOS -> LyricSpec(l, photoText(ed.simple, ed.text), ed.photos)
            else -> LyricSpec(l)
        }
    val spec = specOf(look)

    fun stillTime(d: LyricVideoData): Float {
        val first = d.lines.firstOrNull() ?: return d.seconds / 2f
        return (first.start + (first.end - first.start) * .6f).coerceIn(0f, d.seconds)
    }

    fun stillOf(
        d: LyricVideoData,
        sp: LyricSpec,
    ) = maker.scene(d, sp).still(stillTime(d), 432, sp.frameH)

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
                val have = ed.photos
                val all = (have.uris + picked).distinct().take(MAX_PHOTOS)
                val set = runCatching { maker.photos(all, have) }.onFailure { Timber.tag("LyricVideo").e(it) }.getOrDefault(have)
                ed.change(photos = set)
                addingPhotos = false
                if (look != LyricVideoLook.PHOTOS) look = LyricVideoLook.CUSTOM
                tool = LyricTool.PHOTOS
            }
        }

    // The style kept from last time, and the fonts this phone has.
    LaunchedEffect(Unit) {
        val prefs = runCatching { context.dataStore.data.first() }.getOrNull()
        ed.restore(
            TextLook.decode(prefs?.get(LyricStyleKey)),
            prefs?.get(LyricSimpleKey)?.let { n -> SIMPLE_STYLES.firstOrNull { it.name == n } },
        )
        prefs?.get(LyricLookKey)?.let { n -> LyricVideoLook.entries.firstOrNull { it.name == n } }?.let { look = it }
        fonts =
            withContext(Dispatchers.Default) {
                LyricFont.entries.mapNotNull { f ->
                    if (f == LyricFont.AUTO) {
                        f to null
                    } else {
                        LyricFonts.typeface(f, maker.fonts)?.let { tf -> f to FontFamily(androidx.compose.ui.text.font.Typeface(tf)) }
                    }
                }
            }
    }
    // The video's data, again whenever its length, timing or words change. The sound and its
    // beats are fetched only when the stretch of the song changes.
    LaunchedEffect(ed.edits) {
        val old = data
        if (old != null) delay(350)
        val d = runCatching { maker.load(request, ed.edits) }.onFailure { Timber.tag("LyricVideo").e(it) }.getOrNull()
        if (d == null) {
            if (old == null) step = if (LyricClip.synced(request.entries)) Step.Failed else Step.NoTiming
            return@LaunchedEffect
        }
        val moved = old == null || old.songStartMs != d.songStartMs || old.songEndMs != d.songEndMs
        renders.values.forEach { it.result.cancel() }
        renders.clear()
        made.clear()
        previews.clear()
        if (moved) beatsReady = false
        data = d
        if (step == Step.Loading) step = Step.Pick
        // Each preview is a real frame, partway through the first line.
        val specs = LyricVideoLook.entries.map { specOf(it) }
        withContext(Dispatchers.Default) { specs.forEach { sp -> previews[sp.id] = stillOf(d, sp) } }
        withContext(Dispatchers.IO) { specs.filter { maker.ready(d, it) != null } }.forEach { made[it.id] = true }
        if (moved) {
            runCatching { maker.prepare(d) }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it else Timber.tag("LyricVideo").w(it, "No beats") }
            previews.keys.filter { it.startsWith("custom") || it.startsWith("photos") }.forEach { previews.remove(it) }
            beatsReady = true
        }
    }
    // Your style's and Photos' stills follow every choice.
    LaunchedEffect(data, specOf(LyricVideoLook.CUSTOM).id, specOf(LyricVideoLook.PHOTOS).id, beatsReady) {
        val d = data ?: return@LaunchedEffect
        delay(250)
        for (sp in listOf(specOf(LyricVideoLook.CUSTOM), specOf(LyricVideoLook.PHOTOS))) {
            if (previews[sp.id] == null) previews[sp.id] = withContext(Dispatchers.Default) { stillOf(d, sp) }
            if (made[sp.id] == null) made[sp.id] = withContext(Dispatchers.IO) { maker.ready(d, sp) != null }
        }
    }
    LaunchedEffect(data?.cover, ed.photos.key) {
        val d = data ?: return@LaunchedEffect
        colours = runCatching { maker.colours(d, ed.photos) }.getOrDefault(emptyList())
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
        val chosen = look
        val text = ed.text
        val simple = ed.simple
        scope.launch(Dispatchers.IO) {
            runCatching {
                context.dataStore.edit {
                    it[LyricLookKey] = chosen.name
                    if (chosen == LyricVideoLook.CUSTOM) it[LyricStyleKey] = text.encode()
                    if (chosen == LyricVideoLook.PHOTOS) it[LyricSimpleKey] = simple.name
                }
            }
        }
        view.keepScreenOn = true
        val r = render(d, sp)
        step = Step.Making(r, sp.frameH)
        scope.launch {
            step =
                try {
                    val file = r.result.await()
                    made[sp.id] = true
                    Step.Done(if (withSound) file else maker.withoutSound(file), sp.frameH)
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
        val cs = MaterialTheme.colorScheme
        // The bar icons dark on a light screen, light on a dark one.
        val lightScreen = cs.surface.luminance() > .5f
        val dialogView = LocalView.current
        LaunchedEffect(lightScreen) {
            (dialogView.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.let { w ->
                androidx.core.view.WindowCompat.getInsetsController(w, w.decorView).apply {
                    isAppearanceLightStatusBars = lightScreen
                    isAppearanceLightNavigationBars = lightScreen
                }
            }
        }
        Box(Modifier.fillMaxSize().background(cs.surface).safeDrawingPadding()) {
            Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    Text(
                        stringResource(R.string.lyric_video_title),
                        color = cs.onSurface,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (step is Step.Pick && ed.history.isNotEmpty()) {
                        IconButton(onClick = { ed.undo() }) {
                            Icon(painterResource(R.drawable.lyric_undo), stringResource(R.string.undo), tint = cs.onSurface)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(painterResource(R.drawable.close), stringResource(R.string.close), tint = cs.onSurface)
                    }
                }
                AnimatedContent(
                    targetState = step::class,
                    transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(160)) },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    label = "step",
                ) { _ ->
                    when (val s = step) {
                        Step.Loading -> Centered { CircularProgressIndicator(color = cs.primary) }
                        Step.NoTiming -> Centered { Message(stringResource(R.string.lyric_video_no_timing)) }
                        Step.Failed ->
                            Centered {
                                Message(stringResource(R.string.year_video_failed))
                                Spacer(Modifier.height(20.dp))
                                Button(onClick = { if (data != null) step = Step.Pick else onDismiss() }) {
                                    Text(stringResource(R.string.year_video_try_again), fontWeight = FontWeight.Bold)
                                }
                            }
                        Step.Pick -> {
                            val d = data
                            if (d == null) {
                                Centered { CircularProgressIndicator(color = cs.primary) }
                            } else {
                                Pick(
                                    request = request,
                                    data = d,
                                    maker = maker,
                                    look = look,
                                    onLook = {
                                        look = it
                                        // Photos with none yet: straight to choosing them.
                                        if (it == LyricVideoLook.PHOTOS && ed.photos.uris.isEmpty() && !addingPhotos) {
                                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        }
                                    },
                                    ed = ed,
                                    tool = tool,
                                    onTool = { tool = it },
                                    specOf = ::specOf,
                                    previews = previews,
                                    made = made,
                                    renders = renders,
                                    withSound = withSound,
                                    onSound = { withSound = it },
                                    beatsReady = beatsReady,
                                    addingPhotos = addingPhotos,
                                    onAddPhotos = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                    colours = colours,
                                    fonts = fonts,
                                    onMake = { start() },
                                )
                            }
                        }
                        is Step.Making -> Making(s.render, data, s.frameH)
                        is Step.Done ->
                            Done(
                                file = s.file,
                                frameH = s.frameH,
                                startAt = if (withSound) null else data?.songStartMs,
                                onAnother = { step = Step.Pick },
                            )
                    }
                }
            }
        }
    }
}

/** The biggest frame of this shape that fits [w] by [h]. */
private fun fit(
    w: Dp,
    h: Dp,
    frameH: Float,
): Pair<Dp, Dp> {
    val ratio = frameH / Timeline.W
    val height = min(h, w * ratio)
    return height / ratio to height
}

@Composable
private fun Pick(
    request: LyricVideoRequest,
    data: LyricVideoData,
    maker: LyricVideoMaker,
    look: LyricVideoLook,
    onLook: (LyricVideoLook) -> Unit,
    ed: LyricEditorState,
    tool: LyricTool,
    onTool: (LyricTool) -> Unit,
    specOf: (LyricVideoLook) -> LyricSpec,
    previews: Map<String, Bitmap>,
    made: Map<String, Boolean>,
    renders: Map<String, LyricRender>,
    withSound: Boolean,
    onSound: (Boolean) -> Unit,
    beatsReady: Boolean,
    addingPhotos: Boolean,
    onAddPhotos: () -> Unit,
    colours: List<Int>,
    fonts: List<Pair<LyricFont, FontFamily?>>,
    onMake: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val custom = look == LyricVideoLook.CUSTOM
    val photo = look == LyricVideoLook.PHOTOS
    val styled = custom || photo
    val tools = LyricTool.of(look)
    // Your style's own tools only show for it; the others fall back to Length.
    val shown = if (tool in tools) tool else LyricTool.LENGTH
    val spec = specOf(look)

    @Composable
    fun Cards(cardW: Dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            LyricVideoLook.entries.forEach { l ->
                val sp = specOf(l)
                LookCard(l, previews[sp.id], l == look, made[sp.id] == true, renders[sp.id], Modifier.width(cardW)) { onLook(l) }
            }
        }
    }

    @Composable
    fun Preview(modifier: Modifier) {
        if (styled) {
            LivePreview(data, maker, spec, previews[spec.id], beatsReady, spec.text.place, { if (custom) ed.change(text = ed.text.copy(place = it)) }, modifier, movable = custom)
        } else {
            Box(modifier.clip(RoundedCornerShape(16.dp)).background(cs.surfaceVariant), contentAlignment = Alignment.Center) {
                val b = previews[spec.id]
                if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) else CircularProgressIndicator(color = cs.primary)
            }
        }
    }

    @Composable
    fun ColumnScope.Tools() {
        ToolBar(tools, shown, onTool)
        Spacer(Modifier.height(14.dp))
        ToolPanel(shown, photo, ed, request, data, maker, fonts, colours, addingPhotos, onAddPhotos)
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { onSound(!withSound) }) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.lyric_video_sound), color = cs.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    stringResource(if (withSound) R.string.lyric_video_sound_on else R.string.lyric_video_sound_off),
                    color = cs.onSurfaceVariant,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = withSound, onCheckedChange = onSound)
        }
        Spacer(Modifier.height(14.dp))
    }

    @Composable
    fun ColumnScope.MakeBar() {
        Text(stringResource(R.string.lyric_video_personal), color = cs.onSurfaceVariant.copy(alpha = .7f), fontSize = 11.sp, lineHeight = 15.sp)
        Spacer(Modifier.height(8.dp))
        Button(onClick = onMake, shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth().height(54.dp).padding(bottom = 0.dp)) {
            Text(stringResource(R.string.year_video_create), fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        Spacer(Modifier.height(12.dp))
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight && maxWidth >= 560.dp
        if (wide) {
            // Side by side: the video and Make on the left, as big as the height allows; the looks
            // and tools on the right, with the whole height to scroll in.
            val paneW = maxWidth * .42f
            val (pw, ph) = fit(paneW - 8.dp, maxHeight - (if (custom) 64.dp else 16.dp) - 104.dp, spec.frameH)
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.width(paneW).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Preview(Modifier.size(pw, ph))
                        if (custom) SizeRow(ed)
                    }
                    MakeBar()
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                    Spacer(Modifier.height(4.dp))
                    Cards(60.dp)
                    Spacer(Modifier.height(16.dp))
                    Tools()
                }
            }
        } else {
            val scroll = rememberScrollState()
            val gap = with(LocalDensity.current) { 8.dp.roundToPx() }
            var previewTop by remember { mutableIntStateOf(0) }
            // Picking Your style or Photos scrolls its preview up into view, whole.
            LaunchedEffect(look) {
                if (styled) {
                    delay(80)
                    scroll.animateScrollTo((previewTop - gap).coerceIn(0, scroll.maxValue))
                }
            }
            // Four and a half cards across, so the last one peeking says the row scrolls.
            val cardW = ((maxWidth - 32.dp) / 4.5f).coerceAtMost(110.dp)
            val (pw, ph) = fit(maxWidth, min(maxHeight * .58f, 520.dp), spec.frameH)
            Column(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f).verticalScroll(scroll)) {
                    Text(
                        stringResource(R.string.lyric_video_meta, request.title, Math.round(data.seconds)),
                        color = cs.onSurfaceVariant,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(12.dp))
                    Cards(cardW)
                    if (styled) {
                        Spacer(Modifier.height(16.dp).onGloballyPositioned { previewTop = it.positionInParent().y.toInt() + it.size.height })
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Preview(Modifier.size(pw, ph))
                            if (custom) SizeRow(ed)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Tools()
                }
                MakeBar()
            }
        }
    }
}

/** Text size by tap, for those who would rather not pinch, and Reset for size and place. */
@Composable
private fun SizeRow(ed: LyricEditorState) {
    val cs = MaterialTheme.colorScheme
    val place = ed.text.place
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { ed.change(text = ed.text.copy(place = place.copy(scale = sized(place.scale - .1f)))) }) {
                val label = stringResource(R.string.lyric_video_smaller)
                Text("A−", fontWeight = FontWeight.Bold, modifier = Modifier.semantics { contentDescription = label })
            }
            OutlinedButton(onClick = { ed.change(text = ed.text.copy(place = place.copy(scale = sized(place.scale + .1f)))) }) {
                val label = stringResource(R.string.lyric_video_bigger)
                Text("A+", fontWeight = FontWeight.Bold, modifier = Modifier.semantics { contentDescription = label })
            }
            if (place != TextPlace()) {
                TextButton(onClick = { ed.change(text = ed.text.copy(place = TextPlace())) }) { Text(stringResource(R.string.lyric_video_reset)) }
            }
        }
        Text(stringResource(R.string.lyric_video_text_hint), color = cs.onSurfaceVariant, fontSize = 12.sp, lineHeight = 16.sp, textAlign = TextAlign.Center)
    }
}

/** Sizes in steps of 0.05 between the smallest and biggest allowed, so each makes one video. */
private fun sized(x: Float) = (Math.round(x * 20f) / 20f).coerceIn(TextPlace.MIN_SCALE, TextPlace.MAX_SCALE)

/**
 * The video playing in small, drawn as it plays so a change shows at once; drag the words to
 * move them and pinch to size them. Frames go straight to the draw step (no recomposition),
 * about 25 a second; a move only shifts the words, anything else makes the scene again. Phones
 * that keep motion down get the still, and can still move the words.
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
    movable: Boolean = true,
) {
    val cs = MaterialTheme.colorScheme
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
    val frameH = spec.frameH

    // The scene, made again only when what is baked into it changes.
    LaunchedEffect(spec.look, spec.text.bakedKey, spec.photos.key, beatsReady, calm, data) {
        if (calm) return@LaunchedEffect
        sceneRef[0] = withContext(Dispatchers.Default) { maker.scene(data, spec) }
    }
    LaunchedEffect(calm, frameH, data) {
        holder[0] = null
        if (calm) return@LaunchedEffect
        val first = data.lines.firstOrNull() ?: return@LaunchedEffect
        val from = (first.start - .4f).coerceAtLeast(0f)
        val to = minOf(data.seconds, (data.lines.getOrNull(2)?.end ?: data.lines.getOrNull(1)?.end ?: first.end) + .4f, from + 9f)
        if (to - from < .5f) return@LaunchedEffect
        val w = 270
        val h = (w * frameH / Timeline.W).toInt()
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
                    c.scale(w / Timeline.W, h / frameH)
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
            .clip(RoundedCornerShape(16.dp))
            .background(cs.surfaceVariant)
            .pointerInput(movable) {
                if (!movable) return@pointerInput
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
private fun LookCard(
    look: LyricVideoLook,
    preview: Bitmap?,
    selected: Boolean,
    ready: Boolean,
    render: LyricRender?,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val name =
        stringResource(
            when (look) {
                LyricVideoLook.COVER -> R.string.lyric_video_look_cover
                LyricVideoLook.POSTER -> R.string.lyric_video_look_poster
                LyricVideoLook.PAPER -> R.string.year_video_theme_paper
                LyricVideoLook.CUSTOM -> R.string.lyric_video_look_custom
                LyricVideoLook.PHOTOS -> R.string.lyric_video_look_photos
            },
        )
    Column(modifier.clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(9f / 16f)
                .clip(RoundedCornerShape(14.dp))
                .background(cs.surfaceVariant)
                .border(if (selected) 2.5.dp else 1.dp, if (selected) cs.primary else cs.outlineVariant, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (preview != null) {
                Image(preview.asImageBitmap(), name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            } else {
                CircularProgressIndicator(color = cs.primary, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
            }
            if (ready) {
                Text(
                    stringResource(R.string.year_video_ready),
                    color = cs.onPrimary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(cs.primary)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(name, color = if (selected) cs.primary else cs.onSurface, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth(.7f).height(4.dp)) {
            if (render != null && !ready && render.result.isActive) {
                val p by render.progress.collectAsState()
                LinearProgressIndicator(
                    progress = { p },
                    color = cs.primary,
                    trackColor = cs.surfaceVariant,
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
    frameH: Float,
) {
    val cs = MaterialTheme.colorScheme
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
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight && maxWidth >= 560.dp
        val (fw, fh) = fit(if (wide) maxWidth * .4f else maxWidth, if (wide) maxHeight - 16.dp else min(maxHeight * .5f, 320.dp), frameH)

        @Composable
        fun Picture() {
            Box(Modifier.size(fw, fh).clip(RoundedCornerShape(18.dp)).background(cs.surfaceVariant)) {
                frame?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            }
        }

        @Composable
        fun Status() {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(GLYPHS[tick % GLYPHS.size], color = cs.primary, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(28.dp))
                    Text("${verbs[(tick / 12) % verbs.size]}…", color = cs.onSurface, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(10.dp))
                    Text("${(progress * 100).toInt()}%", color = cs.primary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
                Text(step, color = cs.onSurfaceVariant, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(14.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    color = cs.primary,
                    trackColor = cs.surfaceVariant,
                    modifier = Modifier.width(240.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
                )
                Spacer(Modifier.height(10.dp))
                Message(stringResource(R.string.year_video_keep_open))
            }
        }
        if (wide) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly) {
                Picture()
                Status()
            }
        } else {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Picture()
                Spacer(Modifier.height(24.dp))
                Status()
            }
        }
    }
}

@Composable
private fun Done(
    file: File,
    frameH: Float,
    startAt: Long?,
    onAnother: () -> Unit,
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme

    @Composable
    fun Video(modifier: Modifier) {
        Box(modifier.clip(RoundedCornerShape(20.dp)).background(Color.Black)) {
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
    }

    @Composable
    fun Actions() {
        // Without sound: where to start the song in the app it is posted to, so the words land.
        if (startAt != null) {
            val s = startAt / 1000
            Message(stringResource(R.string.lyric_video_start_at, "%d:%02d".format(s / 60, s % 60)))
            Spacer(Modifier.height(12.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = { shareVideo(context, file) }, shape = RoundedCornerShape(28.dp), modifier = Modifier.weight(1f).height(52.dp)) {
                Text(stringResource(R.string.year_video_share), fontWeight = FontWeight.Bold)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                OutlinedButton(
                    onClick = {
                        val ok = runCatching { saveVideo(context, file) }.isSuccess
                        Toast.makeText(context, if (ok) R.string.year_video_saved else R.string.year_video_failed, Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.weight(1f).height(52.dp),
                ) { Text(stringResource(R.string.year_video_save), fontWeight = FontWeight.Bold) }
            }
        }
        Spacer(Modifier.height(4.dp))
        TextButton(onClick = onAnother) { Text(stringResource(R.string.year_video_another), color = cs.onSurfaceVariant) }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight && maxWidth >= 560.dp
        if (wide) {
            val (vw, vh) = fit(maxWidth * .45f, maxHeight - 16.dp, frameH)
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Video(Modifier.size(vw, vh))
                Spacer(Modifier.width(20.dp))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Actions() }
            }
        } else {
            val (vw, vh) = fit(maxWidth, maxHeight - 150.dp, frameH)
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(8.dp))
                Video(Modifier.size(vw, vh))
                Spacer(Modifier.height(14.dp))
                Actions()
            }
        }
    }
}

@Composable
private fun Message(text: String) {
    Text(
        text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = 12.dp),
    )
}

@Composable
private fun Centered(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally, content = content)
}
