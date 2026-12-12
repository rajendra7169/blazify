/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.lyricvideo

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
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
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.key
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
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import kotlin.math.abs
import kotlin.math.hypot

/** The last Your style made, so the next video starts from it, and the last look picked. */
private val LyricStyleKey = stringPreferencesKey("lyricVideoStyle")
private val LyricLookKey = stringPreferencesKey("lyricVideoLook")
private val LyricSimpleKey = stringPreferencesKey("lyricVideoSimple")
private val LyricPhotoPlaceKey = stringPreferencesKey("lyricVideoPhotoPlace")

internal sealed interface Step {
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

    // The finished file, once there is one.
    @Volatile var file: File? = null
}

/**
 * One open lyric video editor and everything in it. Kept outside the screen, which turning the
 * phone builds afresh: the editor comes back as it was, the video being made carries on, and the
 * work already done is not done again.
 */
internal class LyricVideoSession(
    val request: LyricVideoRequest,
    context: Context,
) {
    val app: Context = context.applicationContext
    val maker = LyricVideoMaker(app)

    // Opened straight from the lyrics screen: start on choosing the part of the song.
    val ed =
        LyricEditorState().apply {
            if (request.direct) {
                LyricClip.of(request.entries, request.selected, request.durationMs)?.let { c ->
                    start(ClipEdits(length = ClipLength.CUSTOM, fromMs = c.startMs, toMs = c.endMs))
                }
            }
        }
    var step by mutableStateOf<Step>(Step.Loading)
    var data by mutableStateOf<LyricVideoData?>(null)
    var look by mutableStateOf(LyricVideoLook.COVER)

    // The tool open over the bar at the foot; none open gives the preview all the room.
    var tool by mutableStateOf<LyricTool?>(if (request.direct) LyricTool.LENGTH else LyricTool.LOOK)

    // True once the song's sound is in and its beats found: previews then change on the beat.
    var beatsReady by mutableStateOf(false)
    var addingPhotos by mutableStateOf(false)
    var withSound by mutableStateOf(true)
    var colours by mutableStateOf(emptyList<Int>())
    var fonts by mutableStateOf(listOf<Pair<LyricFont, FontFamily?>>(LyricFont.AUTO to null))

    // Keyed by the video's id, so each look and choice has its own still and file.
    val previews = mutableStateMapOf<String, Bitmap>()
    val made = mutableStateMapOf<String, Boolean>()
    val renders = HashMap<String, LyricRender>()

    // Its own scope, so a look that fails never takes the editor's other work down with it.
    val renderScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // Work that has to outlive the screen, such as waiting for the video being made.
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    // The saved style is read once; the video's data is loaded once for each set of edits.
    var restored = false
    var loadedEdits: Any? = null

    private var closed = false

    fun close() {
        if (closed) return
        closed = true
        renderScope.cancel()
        scope.cancel()
        maker.cleanUp()
    }
}

/** The lyric video editor open now, shown by [LyricVideoHost] at the top of the app. */
object LyricVideoSessions {
    internal var current by mutableStateOf<LyricVideoSession?>(null)
        private set

    fun open(
        context: Context,
        request: LyricVideoRequest,
    ) {
        current?.close()
        current = LyricVideoSession(request, context)
    }

    internal fun close(session: LyricVideoSession) {
        if (current === session) current = null
        session.close()
    }
}

/** Shows the lyric video editor while one is open. Sits at the top of the app, so the editor stays when the phone turns. */
@Composable
fun LyricVideoHost() {
    val s = LyricVideoSessions.current ?: return
    key(s) { LyricVideoDialog(s, onDismiss = { LyricVideoSessions.close(s) }) }
}

/**
 * The lyric video: the lines picked on the lyrics screen, sung word by word over the song's own
 * sound, in a look of the person's choosing. Pick a look, change what you like, share or save.
 * Follows the app's light or dark theme, and sits side by side when the screen is wide.
 */
@OptIn(UnstableApi::class)
@Composable
private fun LyricVideoDialog(
    s: LyricVideoSession,
    onDismiss: () -> Unit,
) {
    val context = s.app
    val view = LocalView.current
    val activity = LocalContext.current.findActivity()
    val scope = s.scope
    val request = s.request
    val maker = s.maker
    val ed = s.ed
    var step by s::step
    var data by s::data
    var look by s::look
    var tool by s::tool
    var beatsReady by s::beatsReady
    var addingPhotos by s::addingPhotos
    var withSound by s::withSound
    var colours by s::colours
    var fonts by s::fonts
    val previews = s.previews
    val made = s.made
    val renders = s.renders
    val renderScope = s.renderScope

    fun specOf(l: LyricVideoLook) =
        when (l) {
            LyricVideoLook.CUSTOM -> LyricSpec(l, ed.text, ed.photos)
            LyricVideoLook.PHOTOS -> LyricSpec(l, photoText(ed.simple, ed.text, ed.photoPlace), ed.photos)
            else -> LyricSpec(l)
        }
    val spec = specOf(look)

    // Partway through the first line that stays a while, and never before it (and the song's
    // name and the mark) have fully come in.
    fun stillTime(d: LyricVideoData): Float {
        val j = leadLine(d.lines, d.seconds)
        if (j < 0) return d.seconds / 2f
        val first = d.lines[j]
        return (first.start + (first.end - first.start) * .6f).coerceAtLeast(inAt(d.lines, j) + .5f).coerceIn(0f, d.seconds)
    }

    fun stillOf(
        d: LyricVideoData,
        sp: LyricSpec,
    ) = maker.scene(d, sp).still(stillTime(d), 432, sp.frameH)

    fun render(
        d: LyricVideoData,
        sp: LyricSpec,
    ): LyricRender {
        // A finished one is kept only while its file is: tidying after a newer video may have deleted it.
        renders[sp.id]?.takeIf { it.result.isActive || it.file?.exists() == true }?.let { return it }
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
                ).also { r.file = it }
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
        if (!s.restored) {
            val prefs = runCatching { context.dataStore.data.first() }.getOrNull()
            ed.restore(
                TextLook.decode(prefs?.get(LyricStyleKey)),
                prefs?.get(LyricSimpleKey)?.let { n -> SIMPLE_STYLES.firstOrNull { it.name == n } },
                TextPlace.decode(prefs?.get(LyricPhotoPlaceKey)),
            )
            prefs?.get(LyricLookKey)?.let { n -> LyricVideoLook.entries.firstOrNull { it.name == n } }?.let { look = it }
            s.restored = true
        }
        if (fonts.size > 1) return@LaunchedEffect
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
    // The words' style, place and size are kept as they change, so the next video starts from
    // them, whether or not this one was made.
    LaunchedEffect(ed.text, ed.simple, ed.photoPlace) {
        if (!s.restored) return@LaunchedEffect
        delay(600)
        val text = ed.text
        val simple = ed.simple
        val place = ed.photoPlace
        withContext(Dispatchers.IO) {
            runCatching {
                context.dataStore.edit {
                    it[LyricStyleKey] = text.encode()
                    it[LyricSimpleKey] = simple.name
                    it[LyricPhotoPlaceKey] = place.encode()
                }
            }
        }
    }
    // The video's data, again whenever its length, timing or words change. The sound and its
    // beats are fetched only when the stretch of the song changes.
    LaunchedEffect(ed.edits) {
        // Back after the phone turned, with these edits already loaded: only finish what was left.
        if (data == null || s.loadedEdits != ed.edits) {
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
            s.loadedEdits = ed.edits
            if (step == Step.Loading) step = Step.Pick
        }
        val d = data ?: return@LaunchedEffect
        // Each preview is a real frame, partway through the first line.
        val specs = LyricVideoLook.entries.map { specOf(it) }
        withContext(Dispatchers.Default) { specs.filter { previews[it.id] == null }.forEach { sp -> previews[sp.id] = stillOf(d, sp) } }
        withContext(Dispatchers.IO) { specs.filter { made[it.id] == null && maker.ready(d, it) != null } }.forEach { made[it.id] = true }
        if (!beatsReady) {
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
        if (step !is Step.Pick) return@LaunchedEffect
        delay(1200)
        // Also when the look picked is already made, so one left behind never holds the encoder.
        renders.values.filter { it.spec.id != sp.id && it.result.isActive && it.progress.value < .6f }.forEach {
            it.result.cancel()
            renders.remove(it.spec.id)
        }
        if (made[sp.id] == true) return@LaunchedEffect
        val r = render(d, sp)
        try {
            r.result.await()
            made[sp.id] = true
        } catch (e: CancellationException) {
            // Only this wait stopped (Make, the phone turning, another look): the video goes on
            // and stays listed, so Make reuses it or the next pick stops it, never a lost copy.
            if (r.result.isCancelled && renders[sp.id] === r) renders.remove(sp.id)
            throw e
        } catch (e: Exception) {
            if (renders[sp.id] === r) renders.remove(sp.id)
        }
    }
    // The screen stays on while the video is being made, again after the phone turns.
    LaunchedEffect(step is Step.Making) { view.keepScreenOn = step is Step.Making }
    DisposableEffect(Unit) {
        onDispose {
            view.keepScreenOn = false
            // Closed, or the app itself is going: let the editor go. Turning the phone keeps it.
            if (LyricVideoSessions.current !== s || activity?.isChangingConfigurations != true && activity?.isFinishing == true) {
                LyricVideoSessions.close(s)
            }
        }
    }

    fun start() {
        val d = data ?: return
        val sp = spec
        val chosen = look
        scope.launch(Dispatchers.IO) {
            runCatching {
                context.dataStore.edit {
                    it[LyricLookKey] = chosen.name
                }
            }
        }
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
            Column(Modifier.fillMaxSize()) {
                // Close on the left, Make video on the right, where CapCut keeps Export.
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(56.dp).padding(start = 4.dp, end = 12.dp)) {
                    IconButton(onClick = onDismiss) {
                        Icon(painterResource(R.drawable.close), stringResource(R.string.close), tint = cs.onSurface)
                    }
                    Text(
                        stringResource(R.string.lyric_video_title),
                        color = cs.onSurface,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 4.dp),
                    )
                    if (step is Step.Pick && data != null) {
                        Button(
                            onClick = { start() },
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            modifier = Modifier.height(40.dp),
                        ) {
                            Text(stringResource(R.string.year_video_create), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }
                AnimatedContent(
                    targetState = step::class,
                    transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(160)) },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    label = "step",
                ) { _ ->
                    val padded = Modifier.fillMaxSize().padding(horizontal = 20.dp)
                    when (val s = step) {
                        Step.Loading -> Centered { CircularProgressIndicator(color = cs.primary) }
                        Step.NoTiming -> Centered { Message(stringResource(R.string.lyric_video_no_timing)) }
                        Step.Failed ->
                            Centered(padded) {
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
                                    withSound = withSound,
                                    onSound = { withSound = it },
                                    beatsReady = beatsReady,
                                    addingPhotos = addingPhotos,
                                    onAddPhotos = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                    colours = colours,
                                    fonts = fonts,
                                )
                            }
                        }
                        is Step.Making -> Box(padded) { Making(s.render, data, s.frameH) }
                        is Step.Done ->
                            Done(
                                modifier = padded,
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

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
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

/**
 * The editor, CapCut style: the video big on top, the tools in a bar at the foot, and the one
 * open in a panel just above the bar; tapping it again, or the tick, closes it. Wide screens keep
 * the video on the left and the panel and bar on the right.
 */
@Composable
private fun Pick(
    request: LyricVideoRequest,
    data: LyricVideoData,
    maker: LyricVideoMaker,
    look: LyricVideoLook,
    onLook: (LyricVideoLook) -> Unit,
    ed: LyricEditorState,
    tool: LyricTool?,
    onTool: (LyricTool?) -> Unit,
    specOf: (LyricVideoLook) -> LyricSpec,
    previews: Map<String, Bitmap>,
    withSound: Boolean,
    onSound: (Boolean) -> Unit,
    beatsReady: Boolean,
    addingPhotos: Boolean,
    onAddPhotos: () -> Unit,
    colours: List<Int>,
    fonts: List<Pair<LyricFont, FontFamily?>>,
) {
    val cs = MaterialTheme.colorScheme
    val custom = look == LyricVideoLook.CUSTOM
    val photo = look == LyricVideoLook.PHOTOS
    val tools = LyricTool.of(look)
    // A tool the new look does not have closes.
    val shown = tool?.takeIf { it in tools }
    val spec = specOf(look)

    @Composable
    fun Cards(cardW: Dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            LyricVideoLook.entries.forEach { l ->
                val sp = specOf(l)
                LookCard(l, previews[sp.id], l == look, Modifier.width(cardW)) { onLook(l) }
            }
        }
    }

    @Composable
    fun Sound() {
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
        Text(stringResource(R.string.lyric_video_personal), color = cs.onSurfaceVariant.copy(alpha = .75f), fontSize = 12.sp, lineHeight = 16.sp)
    }

    /**
     * The open tool: its name and a tick to close it, then its choices. As tall as they need, up
     * to [maxH], then they scroll.
     */
    @Composable
    fun Panel(
        t: LyricTool,
        modifier: Modifier,
        closable: Boolean,
        maxH: Dp,
    ) {
        Column(modifier.background(cs.surfaceContainerLow)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(44.dp).padding(start = 20.dp, end = 8.dp)) {
                Text(stringResource(t.label), color = cs.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (closable) {
                    IconButton(onClick = { onTool(null) }) {
                        Icon(painterResource(R.drawable.check), stringResource(R.string.lyric_tool_close), tint = cs.primary)
                    }
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                // Looks: cards as tall as the panel allows, four and a half across at most.
                val cardW = min((maxH - 44.dp - 64.dp) * (9f / 16f), (maxWidth - 40.dp) / 4.5f).coerceIn(56.dp, 110.dp)
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
                    when (t) {
                        LyricTool.LOOK -> Cards(cardW)
                        LyricTool.SOUND -> Sound()
                        else -> ToolPanel(t, photo, ed, request, data, maker, fonts, colours, addingPhotos, onAddPhotos)
                    }
                }
            }
        }
    }

    /** The video playing, as big as [w] by [h] allows, with its length and Undo under it. */
    @Composable
    fun Stage(
        w: Dp,
        h: Dp,
    ) {
        val (pw, ph) = fit(w, h - 44.dp, spec.frameH)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            LivePreview(
                data,
                maker,
                spec,
                previews[spec.id],
                beatsReady,
                spec.text.place,
                { p -> if (custom) ed.change(text = ed.text.copy(place = p)) else if (photo) ed.change(photoPlace = p) },
                Modifier.size(pw, ph),
                movable = custom || photo,
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.width(w).height(44.dp).padding(start = 8.dp)) {
                // Where the words can be moved, say how; otherwise the song and the length.
                Text(
                    if (custom || photo) stringResource(R.string.lyric_video_text_tap) else stringResource(R.string.lyric_video_meta, request.title, Math.round(data.seconds)),
                    color = cs.onSurfaceVariant,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { ed.undo() }, enabled = ed.history.isNotEmpty()) {
                    Icon(
                        painterResource(R.drawable.lyric_undo),
                        stringResource(R.string.undo),
                        tint = if (ed.history.isNotEmpty()) cs.onSurface else cs.onSurface.copy(alpha = .3f),
                    )
                }
            }
        }
    }

    val pick: (LyricTool) -> Unit = { t -> onTool(if (t == shown) null else t) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight && maxWidth >= 560.dp
        if (wide) {
            // The right side always has a tool open, Looks if none.
            val open = shown ?: LyricTool.LOOK
            val paneW = maxWidth * .42f
            val fullH = maxHeight
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.width(paneW).fillMaxHeight().padding(8.dp), contentAlignment = Alignment.Center) {
                    Stage(paneW - 16.dp, fullH - 16.dp)
                }
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Panel(open, Modifier.weight(1f).fillMaxWidth(), closable = false, maxH = fullH - 70.dp)
                    ToolBar(tools, open, { t -> onTool(t) })
                }
            }
        } else {
            val panelH = (maxHeight * .42f).coerceIn(210.dp, 340.dp)
            Column(Modifier.fillMaxSize()) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
                    Stage(maxWidth, maxHeight)
                }
                if (shown != null) Panel(shown, Modifier.fillMaxWidth().heightIn(max = panelH).animateContentSize(tween(220)), closable = true, maxH = panelH)
                ToolBar(tools, shown, pick)
            }
        }
    }
}

/** Text size by tap, for those who would rather not pinch, and Reset for size and place. */
@Composable
internal fun SizeRow(ed: LyricEditorState) {
    val place = ed.text.place
    Column {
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
    }
}

/** Sizes in steps of 0.05 between the smallest and biggest allowed, so each makes one video. */
private fun sized(x: Float) = (Math.round(x * 20f) / 20f).coerceIn(TextPlace.MIN_SCALE, TextPlace.MAX_SCALE)

/**
 * The video playing in small, drawn as it plays so a change shows at once. Frames go straight to
 * the draw step (no recomposition), about 25 a second; a move only shifts the words, anything
 * else makes the scene again. Phones that keep motion down get the still.
 *
 * When [movable], the words work as in CapCut: tap them and a box comes up round them; drag
 * inside it to move them, drag the round handle at its corner to size them, or pinch anywhere.
 * Tapping off the words puts the box away.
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
    // The words' box in the frame's units, and the text size the scene drew it at.
    val boxRef = remember { arrayOfNulls<RectF>(1) }
    val boxScale = remember { floatArrayOf(1f) }
    val tick = remember { mutableIntStateOf(0) }
    val paint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }
    val current by rememberUpdatedState(place)
    val latestOnPlace by rememberUpdatedState(onPlace)
    var selected by remember { mutableStateOf(false) }
    // Sizes add up here, so many small steps still reach the next size.
    val rawScale = remember { mutableFloatStateOf(place.scale) }
    LaunchedEffect(place.scale) { if (sized(rawScale.floatValue) != place.scale) rawScale.floatValue = place.scale }
    LaunchedEffect(movable) { if (!movable) selected = false }
    val frameH = spec.frameH
    val density = LocalDensity.current
    val handleR = with(density) { 8.dp.toPx() }
    val reach = with(density) { 28.dp.toPx() }
    val slack = with(density) { 14.dp.toPx() }
    val stroke = with(density) { 1.5.dp.toPx() }
    val btnR = with(density) { 17.dp.toPx() }
    val btnGap = with(density) { 22.dp.toPx() }
    val btnOff = with(density) { 30.dp.toPx() }
    val boxColor = androidx.compose.ui.graphics.Color.White
    val guideColor = cs.primary
    // The middle lines show while the words sit exactly in the middle of a drag.
    val guides = remember { booleanArrayOf(false, false) }

    // The scene, made again only when what is baked into it changes. A new look drops the old
    // one at once, so it never plays on under the new look's still.
    val lastLook = remember { arrayOfNulls<LyricVideoLook>(1) }
    LaunchedEffect(spec.look, spec.text.bakedKey, spec.photos.key, beatsReady, calm, data) {
        if (lastLook[0] != spec.look) {
            lastLook[0] = spec.look
            sceneRef[0] = null
            holder[0] = null
            boxRef[0] = null
            tick.intValue++
        }
        sceneRef[0] = withContext(Dispatchers.Default) { maker.scene(data, spec) }
        // A still phone draws no frames, so the box comes from the still's moment.
        if (calm) {
            (sceneRef[0] as? StyleLyricScene)?.let { sc ->
                sc.textArea()?.let { boxRef[0] = it }
                boxScale[0] = sc.textScale
            }
            tick.intValue++
        }
    }
    // A still phone draws no frames, so its box follows each move here.
    LaunchedEffect(place, calm) {
        if (!calm) return@LaunchedEffect
        (sceneRef[0] as? StyleLyricScene)?.let { sc ->
            sc.place = place
            sc.textArea()?.let { boxRef[0] = it }
            tick.intValue++
        }
    }
    LaunchedEffect(calm, frameH, data) {
        holder[0] = null
        if (calm) return@LaunchedEffect
        // From the first line that stays a while, as the stills (one already being sung when a
        // chosen part starts is gone in a moment).
        val lead = leadLine(data.lines, data.seconds)
        if (lead < 0) return@LaunchedEffect
        val first = data.lines[lead]
        val from = (first.start - .4f).coerceAtLeast(0f)
        val to = minOf(data.seconds, (data.lines.getOrNull(lead + 2)?.end ?: data.lines.getOrNull(lead + 1)?.end ?: first.end) + .4f, from + 9f)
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
                    val t = from + ((began - t0) / 1e9f) % (to - from)
                    (scene as? StyleLyricScene)?.let { sc ->
                        sc.place = current
                        sc.textArea()?.let { boxRef[0] = it }
                        boxScale[0] = sc.textScale
                    }
                    val b = bufs[i % 3]
                    // Wiped first: a fade between photos draws see-through, and must not show
                    // what this buffer held three frames ago.
                    b.eraseColor(android.graphics.Color.BLACK)
                    val c = Canvas(b)
                    c.scale(w / Timeline.W, h / frameH)
                    scene.draw(c, t)
                    holder[0] = b
                    tick.intValue++
                    i++
                }
                delay((40 - (System.nanoTime() - began) / 1_000_000).coerceAtLeast(8))
            }
        }
    }

    /** The box on screen: the scene's, grown or shrunk at once to the size being dragged to. */
    fun screenBox(
        width: Float,
        height: Float,
    ): RectF? {
        val b = boxRef[0] ?: return null
        val k = (rawScale.floatValue / boxScale[0]).coerceIn(.3f, 3f)
        val sx = width / Timeline.W
        val sy = height / frameH
        val cx = b.centerX() * sx
        val cy = b.centerY() * sy
        val hw = b.width() / 2f * sx * k + slack
        val hh = b.height() / 2f * sy * k + slack
        return RectF(cx - hw, cy - hh, cx + hw, cy + hh)
    }

    /** The four corner handles, each kept whole inside the preview. */
    fun cornersOf(
        box: RectF,
        width: Float,
        height: Float,
    ): List<androidx.compose.ui.geometry.Offset> {
        val m = handleR + stroke * 2
        val l = box.left.coerceAtLeast(m)
        val r = box.right.coerceAtMost(width - m)
        val t = box.top.coerceAtLeast(m)
        val b = box.bottom.coerceAtMost(height - m)
        return listOf(
            androidx.compose.ui.geometry.Offset(l, t),
            androidx.compose.ui.geometry.Offset(r, t),
            androidx.compose.ui.geometry.Offset(l, b),
            androidx.compose.ui.geometry.Offset(r, b),
        )
    }

    /** The smaller and bigger buttons' middles: under the box, or over it when there is no room. */
    fun buttonsOf(
        box: RectF,
        width: Float,
        height: Float,
    ): Pair<androidx.compose.ui.geometry.Offset, androidx.compose.ui.geometry.Offset> {
        val y = if (box.bottom + btnOff + btnR <= height) box.bottom + btnOff else (box.top - btnOff).coerceAtLeast(btnR)
        // A preview narrower than both buttons (split screen) just centres them; coerceIn would throw.
        val lo = btnGap + btnR
        val cx = if (width > 2 * lo) box.centerX().coerceIn(lo, width - lo) else width / 2f
        return androidx.compose.ui.geometry.Offset(cx - btnGap, y) to androidx.compose.ui.geometry.Offset(cx + btnGap, y)
    }

    /** A drag's place, pulled to the exact middle when near it, lighting that middle's line. */
    fun snapped(
        x: Float,
        y: Float,
    ): Pair<Float, Float> {
        val sx = abs(x - .5f) < SNAP
        val sy = abs(y - .5f) < SNAP
        guides[0] = sx
        guides[1] = sy
        return (if (sx) .5f else x.coerceIn(0f, 1f)) to (if (sy) .5f else y.coerceIn(0f, 1f))
    }

    Box(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(cs.surfaceVariant)
            .pointerInput(movable) {
                if (!movable) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    val box = screenBox(w, h)
                    val at = down.position
                    fun near(o: androidx.compose.ui.geometry.Offset, r: Float) = hypot(at.x - o.x, at.y - o.y) < r
                    val shown = selected && box != null
                    val buttons = if (shown) buttonsOf(box!!, w, h) else null
                    val onSmaller = buttons != null && near(buttons.first, btnR * 1.4f)
                    val onBigger = buttons != null && near(buttons.second, btnR * 1.4f)
                    val onCorner = shown && !onSmaller && !onBigger && cornersOf(box!!, w, h).any { near(it, reach) }
                    val onWords = box != null && box.contains(at.x, at.y)
                    // Resizing pulls away from or towards the words' middle.
                    val cx = box?.centerX() ?: (w / 2f)
                    val cy = box?.centerY() ?: (h / 2f)
                    val startDist = hypot(at.x - cx, at.y - cy).coerceAtLeast(1f)
                    val startScale = rawScale.floatValue
                    // Where the drag would put the words without the pull to the middle.
                    var rawX = current.x
                    var rawY = current.y
                    var moved = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        val p = current
                        if (pressed.size >= 2) {
                            // Two fingers: pinch to size and move, wherever they are.
                            selected = true
                            moved = true
                            val pan = event.calculatePan()
                            rawScale.floatValue = (rawScale.floatValue * event.calculateZoom()).coerceIn(TextPlace.MIN_SCALE, TextPlace.MAX_SCALE)
                            rawX += pan.x / w
                            rawY += pan.y / h
                            val (x, y) = snapped(rawX, rawY)
                            latestOnPlace(p.copy(x = x, y = y, scale = sized(rawScale.floatValue)))
                        } else if (onCorner) {
                            moved = true
                            val now = pressed[0].position
                            val k = hypot(now.x - cx, now.y - cy) / startDist
                            rawScale.floatValue = (startScale * k).coerceIn(TextPlace.MIN_SCALE, TextPlace.MAX_SCALE)
                            latestOnPlace(p.copy(scale = sized(rawScale.floatValue)))
                        } else if (onWords && !onSmaller && !onBigger) {
                            val d = pressed[0].positionChange()
                            if (d.x != 0f || d.y != 0f) {
                                moved = true
                                selected = true
                                rawX += d.x / w
                                rawY += d.y / h
                                val (x, y) = snapped(rawX, rawY)
                                latestOnPlace(p.copy(x = x, y = y))
                            }
                        }
                        event.changes.forEach { it.consume() }
                        tick.intValue++
                    }
                    guides[0] = false
                    guides[1] = false
                    if (!moved) {
                        when {
                            onSmaller || onBigger -> {
                                rawScale.floatValue = sized(rawScale.floatValue + if (onBigger) .1f else -.1f)
                                latestOnPlace(current.copy(scale = rawScale.floatValue))
                            }
                            // A tap: on the words brings the box up, anywhere else puts it away.
                            else -> selected = onWords || onCorner
                        }
                    }
                    tick.intValue++
                }
            }.drawBehind {
                tick.intValue
                val b = holder[0] ?: still ?: return@drawBehind
                drawIntoCanvas { it.nativeCanvas.drawBitmap(b, null, RectF(0f, 0f, size.width, size.height), paint) }
                if (!movable) return@drawBehind
                // The middle lines, across the whole frame, while the words are snapped there.
                if (guides[0]) drawLine(guideColor, androidx.compose.ui.geometry.Offset(size.width / 2f, 0f), androidx.compose.ui.geometry.Offset(size.width / 2f, size.height), stroke)
                if (guides[1]) drawLine(guideColor, androidx.compose.ui.geometry.Offset(0f, size.height / 2f), androidx.compose.ui.geometry.Offset(size.width, size.height / 2f), stroke)
                if (!selected) return@drawBehind
                val r = screenBox(size.width, size.height) ?: return@drawBehind
                val corner = androidx.compose.ui.geometry.CornerRadius(stroke * 4)
                drawRoundRect(
                    androidx.compose.ui.graphics.Color.Black.copy(alpha = .3f),
                    topLeft = androidx.compose.ui.geometry.Offset(r.left + stroke, r.top + stroke),
                    size = androidx.compose.ui.geometry.Size(r.width(), r.height()),
                    cornerRadius = corner,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(stroke),
                )
                drawRoundRect(
                    boxColor,
                    topLeft = androidx.compose.ui.geometry.Offset(r.left, r.top),
                    size = androidx.compose.ui.geometry.Size(r.width(), r.height()),
                    cornerRadius = corner,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(stroke),
                )
                // A handle on each corner: drag any of them to size the words.
                cornersOf(r, size.width, size.height).forEach { c ->
                    drawCircle(androidx.compose.ui.graphics.Color.Black.copy(alpha = .3f), handleR + stroke, c.copy(y = c.y + stroke))
                    drawCircle(boxColor, handleR, c)
                    drawCircle(guideColor, handleR * .45f, c)
                }
                // Smaller and bigger, to tap.
                val (minus, plus) = buttonsOf(r, size.width, size.height)
                drawRoundRect(
                    androidx.compose.ui.graphics.Color.Black.copy(alpha = .6f),
                    topLeft = androidx.compose.ui.geometry.Offset(minus.x - btnR, minus.y - btnR),
                    size = androidx.compose.ui.geometry.Size(plus.x - minus.x + btnR * 2, btnR * 2),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(btnR),
                )
                drawLine(boxColor, androidx.compose.ui.geometry.Offset(plus.x - (plus.x - minus.x) / 2f, minus.y - btnR * .5f), androidx.compose.ui.geometry.Offset(plus.x - (plus.x - minus.x) / 2f, minus.y + btnR * .5f), stroke * .7f)
                val arm = btnR * .42f
                drawLine(boxColor, minus.copy(x = minus.x - arm), minus.copy(x = minus.x + arm), stroke * 1.6f)
                drawLine(boxColor, plus.copy(x = plus.x - arm), plus.copy(x = plus.x + arm), stroke * 1.6f)
                drawLine(boxColor, plus.copy(y = plus.y - arm), plus.copy(y = plus.y + arm), stroke * 1.6f)
            },
    )
}

/** How near the middle (as a share of the frame) a drag is pulled to it. */
private const val SNAP = .02f

@Composable
private fun LookCard(
    look: LyricVideoLook,
    preview: Bitmap?,
    selected: Boolean,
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
        }
        Spacer(Modifier.height(6.dp))
        Text(name, color = if (selected) cs.primary else cs.onSurface, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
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
    modifier: Modifier,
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

    BoxWithConstraints(modifier) {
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
private fun Centered(
    modifier: Modifier = Modifier.fillMaxSize(),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier, verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally, content = content)
}
