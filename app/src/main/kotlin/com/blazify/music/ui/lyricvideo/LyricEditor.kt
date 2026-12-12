/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.lyricvideo

import android.net.Uri
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import com.blazify.music.R
import com.blazify.music.ui.theme.BlazeThemeColor
import kotlin.math.roundToInt

/**
 * The tools in the bar at the foot, CapCut style, kept few so nothing scrolls: Looks first, then
 * Text, Photos and Shape (Your style; Photos has Text and Photos), then the ones every look has.
 */
internal enum class LyricTool(val icon: Int, val label: Int, val custom: Boolean, val photo: Boolean = false) {
    LOOK(R.drawable.grid_view, R.string.lyric_tool_look, false),
    TEXT(R.drawable.lyric_font, R.string.lyric_tool_text, true, photo = true),
    PHOTOS(R.drawable.insert_photo, R.string.lyric_tool_photos, true, photo = true),
    SHAPE(R.drawable.crop, R.string.lyric_tool_shape, true),
    LENGTH(R.drawable.timer, R.string.lyric_tool_length, false),
    FIX(R.drawable.edit, R.string.lyric_tool_fix, false),
    SOUND(R.drawable.volume_up, R.string.lyric_tool_sound, false),
    ;

    companion object {
        /** The tools a look has. */
        fun of(look: LyricVideoLook) =
            entries.filter {
                when (look) {
                    LyricVideoLook.CUSTOM -> true
                    LyricVideoLook.PHOTOS -> !it.custom || it.photo
                    else -> !it.custom
                }
            }
    }
}

/** What a panel shows; Text has the first four as tabs, Fix lyrics the last two one above the other. */
private enum class Part(val label: Int) {
    ANIMATION(R.string.lyric_tool_animation),
    FONT(R.string.lyric_tool_font),
    COLOUR(R.string.lyric_tool_colour),
    EFFECT(R.string.lyric_tool_effect),
    PHOTOS(R.string.lyric_tool_photos),
    SHAPE(R.string.lyric_tool_shape),
    LENGTH(R.string.lyric_tool_length),
    TIMING(R.string.lyric_tool_timing),
    WORDS(R.string.lyric_tool_words),
}

private val TEXT_TABS = listOf(Part.ANIMATION, Part.FONT, Part.COLOUR, Part.EFFECT)

/** The few plain text animations Photos offers. */
internal val SIMPLE_STYLES = listOf(LyricTextStyle.KARAOKE, LyricTextStyle.BLUR, LyricTextStyle.RISE, LyricTextStyle.TYPEWRITER)

/**
 * Photos' words: plain white with a soft shadow so they read on any picture, in the middle, a
 * little smaller than Your style's; the photo filter, dark edges and grain are shared with it.
 * The sung words light up in Your style's highlight when one was picked, else Blazify's amber:
 * the cover's own colour (the automatic choice) vanished on photos of the same colour.
 */
internal fun photoText(
    style: LyricTextStyle,
    base: TextLook,
    place: TextPlace = PHOTO_PLACE,
) = TextLook(
    style = style,
    highlight = base.highlight.takeIf { it != AUTO_COLOR } ?: BlazeThemeColor.toArgb(),
    effect = TextEffect.SHADOW,
    place = place,
    filter = base.filter,
    vignette = base.vignette,
    grain = base.grain,
)

/** Where Photos' words start: the middle, a little smaller than Your style's. */
internal val PHOTO_PLACE = TextPlace(y = .5f, scale = .85f)

/**
 * What the person has chosen, with Undo: each change keeps the one before, except changes that
 * come quickly one after another (a drag, a pinch) count as one.
 */
@Stable
internal class LyricEditorState {
    data class Snap(
        val text: TextLook,
        val edits: ClipEdits,
        val photos: PhotoSet,
        val simple: LyricTextStyle,
        val photoPlace: TextPlace,
    )

    var text by mutableStateOf(TextLook())
        private set
    var edits by mutableStateOf(ClipEdits())
        private set
    var photos by mutableStateOf(PhotoSet.NONE)
        private set

    /** The text animation for Photos. */
    var simple by mutableStateOf(LyricTextStyle.KARAOKE)
        private set

    /** Where Photos' words sit and how big, moved and sized on the preview. */
    var photoPlace by mutableStateOf(PHOTO_PLACE)
        private set
    val history = mutableStateListOf<Snap>()
    private var lastChange = 0L

    fun change(
        text: TextLook = this.text,
        edits: ClipEdits = this.edits,
        photos: PhotoSet = this.photos,
        simple: LyricTextStyle = this.simple,
        photoPlace: TextPlace = this.photoPlace,
    ) {
        if (text == this.text && edits == this.edits && photos === this.photos && simple == this.simple && photoPlace == this.photoPlace) return
        val now = SystemClock.uptimeMillis()
        if (now - lastChange > 700) {
            history += Snap(this.text, this.edits, this.photos, this.simple, this.photoPlace)
            if (history.size > 40) history.removeAt(0)
        }
        lastChange = now
        this.text = text
        this.edits = edits
        this.photos = photos
        this.simple = simple
        this.photoPlace = photoPlace
    }

    /** Starts from a kept style, without anything to undo. */
    fun restore(
        text: TextLook?,
        simple: LyricTextStyle?,
        photoPlace: TextPlace?,
    ) {
        if (text != null) this.text = text
        if (simple != null) this.simple = simple
        if (photoPlace != null) this.photoPlace = photoPlace
    }

    /** Starts on a part of the song, without anything to undo. */
    fun start(edits: ClipEdits) {
        this.edits = edits
    }

    fun undo() {
        val s = history.removeLastOrNull() ?: return
        lastChange = 0
        text = s.text
        edits = s.edits
        photos = s.photos
        simple = s.simple
        photoPlace = s.photoPlace
    }
}

/**
 * The bar at the foot: each tool an icon over its name, the one open lit. They share the width
 * when they fit, and scroll sideways when they do not.
 */
@Composable
internal fun ToolBar(
    tools: List<LyricTool>,
    tool: LyricTool?,
    onTool: (LyricTool) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    BoxWithConstraints(modifier.fillMaxWidth().background(cs.surfaceContainer)) {
        // Seven or fewer always share the width, so the bar never hides one; more than that
        // scroll, with half of one peeking out at the edge.
        val fits = tools.size <= 7 || ITEM_W * tools.size <= maxWidth
        val w = if (fits) maxWidth / tools.size else maxWidth / (kotlin.math.floor(maxWidth / ITEM_W) - .5f)
        // Narrow slots (small phones, big text) get smaller names.
        val labelSize = if (w < 56.dp) 10.sp else 11.sp
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (fits) Modifier else Modifier.horizontalScroll(rememberScrollState()))
                .padding(vertical = 6.dp),
        ) {
            tools.forEach { t ->
                val on = t == tool
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier =
                        Modifier
                            .width(w)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onTool(t) }
                            .padding(vertical = 4.dp),
                ) {
                    Box(
                        Modifier
                            .size(width = 48.dp, height = 30.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (on) cs.primaryContainer else Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(painterResource(t.icon), null, tint = if (on) cs.onPrimaryContainer else cs.onSurfaceVariant, modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        stringResource(t.label),
                        color = if (on) cs.primary else cs.onSurfaceVariant,
                        fontSize = labelSize,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private val ITEM_W = 58.dp

/** A choice: a rounded chip, filled when picked. */
@Composable
internal fun Choice(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    family: FontFamily? = null,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Text(
        label,
        color = if (selected) cs.onPrimary else cs.onSurface,
        fontSize = 14.sp,
        fontFamily = family,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier =
            modifier
                .clip(RoundedCornerShape(50))
                .background(if (selected) cs.primary else cs.surfaceVariant)
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 9.dp),
    )
}

@Composable
internal fun Label(text: String) {
    Text(
        text.uppercase(),
        color = MaterialTheme.colorScheme.primary,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.5.sp,
    )
}

@Composable
internal fun Hint(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, lineHeight = 18.sp)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        content()
    }
}

/**
 * The open tool's choices. Text keeps its four parts in tabs (Photos has only Animation, so no
 * tabs); Fix lyrics has the timing above the lines.
 */
@Composable
internal fun ToolPanel(
    tool: LyricTool,
    photo: Boolean,
    ed: LyricEditorState,
    request: LyricVideoRequest,
    data: LyricVideoData,
    maker: LyricVideoMaker,
    fonts: List<Pair<LyricFont, FontFamily?>>,
    colours: List<Int>,
    addingPhotos: Boolean,
    onAddPhotos: () -> Unit,
) {
    @Composable
    fun Show(part: Part) = PartPanel(part, photo, ed, request, data, maker, fonts, colours, addingPhotos, onAddPhotos)
    var tab by rememberSaveable { mutableStateOf(Part.ANIMATION) }
    when (tool) {
        LyricTool.TEXT ->
            if (photo) {
                Show(Part.ANIMATION)
            } else {
                Column {
                    Tabs(TEXT_TABS, tab) { tab = it }
                    Spacer(Modifier.height(14.dp))
                    Show(tab)
                }
            }
        LyricTool.PHOTOS -> Show(Part.PHOTOS)
        LyricTool.SHAPE -> Show(Part.SHAPE)
        LyricTool.LENGTH -> Show(Part.LENGTH)
        LyricTool.FIX ->
            Column {
                Label(stringResource(R.string.lyric_tool_timing))
                Spacer(Modifier.height(10.dp))
                Show(Part.TIMING)
                Spacer(Modifier.height(18.dp))
                Label(stringResource(R.string.lyric_tool_words))
                Spacer(Modifier.height(10.dp))
                Show(Part.WORDS)
            }
        // Looks and Sound are laid out by the screen.
        LyricTool.LOOK, LyricTool.SOUND -> Unit
    }
}

/** Tabs across the panel: the open one in the theme colour with a bar under it. */
@Composable
private fun Tabs(
    tabs: List<Part>,
    on: Part,
    onTab: (Part) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth()) {
        tabs.forEach { p ->
            val sel = p == on
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { onTab(p) }.padding(top = 6.dp),
            ) {
                Text(
                    stringResource(p.label),
                    color = if (sel) cs.primary else cs.onSurfaceVariant,
                    fontSize = 14.sp,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Box(Modifier.width(28.dp).height(3.dp).clip(RoundedCornerShape(50)).background(if (sel) cs.primary else Color.Transparent))
            }
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun PartPanel(
    tool: Part,
    photo: Boolean,
    ed: LyricEditorState,
    request: LyricVideoRequest,
    data: LyricVideoData,
    maker: LyricVideoMaker,
    fonts: List<Pair<LyricFont, FontFamily?>>,
    colours: List<Int>,
    addingPhotos: Boolean,
    onAddPhotos: () -> Unit,
) {
    val text = ed.text
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when (tool) {
            Part.ANIMATION ->
                if (photo) {
                    Chips {
                        SIMPLE_STYLES.forEach { s ->
                            Choice(stringResource(styleName(s)), s == ed.simple) { ed.change(simple = s) }
                        }
                    }
                } else {
                Chips {
                    LyricTextStyle.entries.forEach { s ->
                        Choice(stringResource(styleName(s)), s == text.style) { ed.change(text = text.copy(style = s)) }
                    }
                }
                Label(stringResource(R.string.lyric_speed))
                Chips {
                    TextPace.entries.forEach { p ->
                        val name =
                            when (p) {
                                TextPace.SLOW -> R.string.lyric_speed_slow
                                TextPace.NORMAL -> R.string.lyric_speed_normal
                                TextPace.FAST -> R.string.lyric_speed_fast
                            }
                        Choice(stringResource(name), p == text.pace) { ed.change(text = text.copy(pace = p)) }
                    }
                }
                }
            Part.FONT -> {
                // Each font shows the song's own words, so the choice is what the video will say.
                val sample = data.lines.firstOrNull()?.text?.take(18)?.trim()?.ifEmpty { null } ?: "Blazify"
                Label(stringResource(R.string.lyric_tool_size))
                SizeRow(ed)
                Hint(stringResource(R.string.lyric_video_text_hint))
                Label(stringResource(R.string.lyric_tool_font))
                Chips {
                    fonts.forEach { (f, family) ->
                        Choice(if (f == LyricFont.AUTO) stringResource(R.string.lyric_font_auto) else sample, f == text.font, family = family) {
                            ed.change(text = text.copy(font = f))
                        }
                    }
                }
                Hint(stringResource(R.string.lyric_font_hint))
            }
            Part.COLOUR -> {
                Label(stringResource(R.string.lyric_colour_words))
                Dots(listOf(0xffffffff.toInt(), 0xff111111.toInt()) + colours + 0xffffa726.toInt(), text.color) { ed.change(text = text.copy(color = it)) }
                Label(stringResource(R.string.lyric_colour_highlight))
                Dots(listOf(AUTO_COLOR) + colours + listOf(0xffffffff.toInt(), 0xffffa726.toInt(), 0xffff5c93.toInt()), text.highlight, auto = data.color) {
                    ed.change(text = text.copy(highlight = it))
                }
            }
            Part.EFFECT -> {
                Chips {
                    TextEffect.entries.forEach { e ->
                        val name =
                            when (e) {
                                TextEffect.NONE -> R.string.lyric_effect_none
                                TextEffect.OUTLINE -> R.string.lyric_effect_outline
                                TextEffect.BOX -> R.string.lyric_effect_box
                                TextEffect.SHADOW -> R.string.lyric_effect_shadow
                                TextEffect.GLOW -> R.string.lyric_effect_glow
                            }
                        Choice(stringResource(name), e == text.effect) { ed.change(text = text.copy(effect = e)) }
                    }
                }
                Hint(stringResource(R.string.lyric_effect_hint))
            }
            Part.PHOTOS -> {
                Hint(if (photo) stringResource(R.string.lyric_photos_even_hint, MAX_PHOTOS) else stringResource(R.string.lyric_video_photos_hint, MAX_PHOTOS))
                PhotoStrip(ed.photos, addingPhotos, onAddPhotos, onChange = { ed.change(photos = it) })
                if (ed.photos.uris.size > 1) Hint(stringResource(R.string.lyric_photos_order))
                Label(stringResource(R.string.lyric_filter))
                Chips {
                    PhotoFilter.entries.forEach { f ->
                        val name =
                            when (f) {
                                PhotoFilter.NONE -> R.string.lyric_filter_none
                                PhotoFilter.WARM -> R.string.lyric_filter_warm
                                PhotoFilter.COOL -> R.string.lyric_filter_cool
                                PhotoFilter.MONO -> R.string.lyric_filter_mono
                                PhotoFilter.FADED -> R.string.lyric_filter_faded
                                PhotoFilter.VIVID -> R.string.lyric_filter_vivid
                            }
                        Choice(stringResource(name), f == text.filter) { ed.change(text = text.copy(filter = f)) }
                    }
                }
                Chips {
                    Choice(stringResource(R.string.lyric_vignette), text.vignette) { ed.change(text = text.copy(vignette = !text.vignette)) }
                    Choice(stringResource(R.string.lyric_grain), text.grain) { ed.change(text = text.copy(grain = !text.grain)) }
                }
            }
            Part.SHAPE -> {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    VideoShape.entries.forEach { s ->
                        ShapeCard(s, s == text.shape, Modifier.weight(1f)) { ed.change(text = text.copy(shape = s)) }
                    }
                }
            }
            Part.LENGTH -> {
                Chips {
                    // Opened from the lyrics screen's button there are no picked lines to offer.
                    ClipLength.entries.filter { !(request.direct && it == ClipLength.PICKED) }.forEach { l ->
                        val name =
                            when (l) {
                                ClipLength.PICKED -> stringResource(R.string.lyric_length_picked)
                                ClipLength.CUSTOM -> stringResource(R.string.lyric_length_custom)
                                else -> stringResource(R.string.lyric_length_seconds, (l.ms / 1000).toInt())
                            }
                        Choice(name, l == ed.edits.length) {
                            // Choose part starts from the part the video has now.
                            val e = ed.edits
                            ed.change(
                                edits =
                                    if (l == ClipLength.CUSTOM && e.toMs <= e.fromMs) {
                                        e.copy(length = l, fromMs = data.songStartMs, toMs = data.songEndMs)
                                    } else {
                                        e.copy(length = l)
                                    },
                            )
                        }
                    }
                }
                if (ed.edits.length == ClipLength.CUSTOM) {
                    RangePanel(request, ed, data, maker)
                } else {
                    Hint(stringResource(R.string.lyric_length_hint))
                }
            }
            Part.TIMING -> {
                val shift = ed.edits.shiftMs
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { ed.change(edits = ed.edits.copy(shiftMs = (shift + ClipEdits.SHIFT_STEP).coerceAtMost(ClipEdits.SHIFT_MAX))) }) {
                        Text("− " + stringResource(R.string.lyric_timing_earlier))
                    }
                    Text(
                        stringResource(R.string.lyric_timing_value, String.format(java.util.Locale.getDefault(), "%+.1f", -shift / 1000f)),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    OutlinedButton(onClick = { ed.change(edits = ed.edits.copy(shiftMs = (shift - ClipEdits.SHIFT_STEP).coerceAtLeast(-ClipEdits.SHIFT_MAX))) }) {
                        Text(stringResource(R.string.lyric_timing_later) + " +")
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Hint(stringResource(R.string.lyric_timing_hint)) }
                    if (shift != 0) {
                        TextButton(onClick = { ed.change(edits = ed.edits.copy(shiftMs = 0)) }) { Text(stringResource(R.string.lyric_video_reset)) }
                    }
                }
            }
            Part.WORDS -> WordsPanel(ed, data)
        }
    }
}

/** Colour dots; [AUTO_COLOR] shows as the song's own colour. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Dots(
    colors: List<Int>,
    selected: Int,
    auto: Int = 0,
    onPick: (Int) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val autoName = stringResource(R.string.lyric_colour_auto)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        colors.distinct().forEach { c ->
            val on = c == selected
            val shown = if (c == AUTO_COLOR) auto or 0xff000000.toInt() else c
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .border(if (on) 3.dp else 1.dp, if (on) cs.primary else cs.outlineVariant, CircleShape)
                    .padding(if (on) 5.dp else 3.dp)
                    .clip(CircleShape)
                    .background(Color(shown))
                    .clickable(onClickLabel = if (c == AUTO_COLOR) autoName else null) { onPick(c) },
                contentAlignment = Alignment.Center,
            ) {
                if (c == AUTO_COLOR) Text("A", color = if (isLight(shown)) Color.Black else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ShapeCard(
    s: VideoShape,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val (name, use) =
        when (s) {
            VideoShape.TALL -> R.string.lyric_shape_tall to R.string.lyric_shape_tall_for
            VideoShape.PORTRAIT -> R.string.lyric_shape_portrait to R.string.lyric_shape_portrait_for
            VideoShape.SQUARE -> R.string.lyric_shape_square to R.string.lyric_shape_square_for
        }
    val ratio =
        when (s) {
            VideoShape.TALL -> "9:16"
            VideoShape.PORTRAIT -> "4:5"
            VideoShape.SQUARE -> "1:1"
        }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
            modifier
                .clip(RoundedCornerShape(16.dp))
                .background(if (selected) cs.primaryContainer else cs.surfaceVariant)
                .clickable(onClick = onClick)
                .padding(10.dp),
    ) {
        Box(Modifier.height(44.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(width = 40.dp * (Timeline_W / s.h), height = 40.dp)
                    .border(2.dp, if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant, RoundedCornerShape(5.dp)),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text("${stringResource(name)} · $ratio", color = if (selected) cs.onPrimaryContainer else cs.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(stringResource(use), color = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 2)
    }
}

private const val Timeline_W = 1080f

/** The lines, each tappable to fix its words. */
@Composable
private fun WordsPanel(
    ed: LyricEditorState,
    data: LyricVideoData,
) {
    val cs = MaterialTheme.colorScheme
    var editing by remember { mutableStateOf<Int?>(null) }
    Hint(stringResource(R.string.lyric_words_hint))
    data.lines.forEachIndexed { j, line ->
        val entry = data.entryIndex.getOrNull(j) ?: return@forEachIndexed
        val fixed = ed.edits.texts.containsKey(entry)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(cs.surfaceVariant)
                    .clickable { editing = j }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Text(line.text, color = cs.onSurface, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Icon(painterResource(R.drawable.edit), stringResource(R.string.lyric_words_edit), tint = if (fixed) cs.primary else cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
    }
    val j = editing ?: return
    val entry = data.entryIndex.getOrNull(j) ?: return
    var value by remember(j) { mutableStateOf(data.lines[j].text) }
    AlertDialog(
        onDismissRequest = { editing = null },
        title = { Text(stringResource(R.string.lyric_words_edit)) },
        text = { OutlinedTextField(value = value, onValueChange = { value = it.replace('\n', ' ') }, singleLine = false, maxLines = 4, modifier = Modifier.fillMaxWidth()) },
        confirmButton = {
            TextButton(onClick = {
                val t = value.trim()
                if (t.isNotEmpty()) ed.change(edits = ed.edits.copy(texts = ed.edits.texts + (entry to t)))
                editing = null
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            Row {
                if (ed.edits.texts.containsKey(entry)) {
                    TextButton(onClick = {
                        ed.change(edits = ed.edits.copy(texts = ed.edits.texts - entry))
                        editing = null
                    }) { Text(stringResource(R.string.lyric_words_original)) }
                }
                TextButton(onClick = { editing = null }) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}

/**
 * The photos in the order they show, the add button first. Hold one and drag it sideways to
 * move it; the cross takes it out.
 */
@Composable
private fun PhotoStrip(
    photos: PhotoSet,
    adding: Boolean,
    onAdd: () -> Unit,
    onChange: (PhotoSet) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val current by rememberUpdatedState(photos)
    val change by rememberUpdatedState(onChange)
    val step = with(LocalDensity.current) { (64.dp + 8.dp).toPx() }
    var dragging by remember { mutableStateOf<Uri?>(null) }
    val dragX = remember { mutableFloatStateOf(0f) }

    fun move(
        from: Int,
        to: Int,
    ) {
        val p = current
        val u = p.uris.toMutableList().apply { add(to, removeAt(from)) }
        val b = p.bitmaps.toMutableList().apply { add(to, removeAt(from)) }
        change(PhotoSet(u, b))
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        if (photos.uris.size < MAX_PHOTOS) {
            Box(
                Modifier
                    .size(width = 64.dp, height = 96.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(cs.surfaceVariant)
                    .border(1.dp, cs.outlineVariant, RoundedCornerShape(12.dp))
                    .clickable(enabled = !adding, onClick = onAdd),
                contentAlignment = Alignment.Center,
            ) {
                if (adding) {
                    CircularProgressIndicator(color = cs.primary, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                } else {
                    Icon(painterResource(R.drawable.add), stringResource(R.string.lyric_video_photos_add), tint = cs.onSurfaceVariant)
                }
            }
        }
        photos.uris.forEach { u ->
            key(u) {
                val lifted = dragging == u
                Box(
                    Modifier
                        .zIndex(if (lifted) 1f else 0f)
                        .offset { IntOffset(if (lifted) dragX.floatValue.roundToInt() else 0, 0) }
                        .size(width = 64.dp, height = 96.dp)
                        .pointerInput(u) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    dragging = u
                                    dragX.floatValue = 0f
                                },
                                onDragEnd = {
                                    dragging = null
                                    dragX.floatValue = 0f
                                },
                                onDragCancel = {
                                    dragging = null
                                    dragX.floatValue = 0f
                                },
                                onDrag = { ch, amount ->
                                    ch.consume()
                                    dragX.floatValue += amount.x
                                    val i = current.uris.indexOf(u)
                                    if (dragX.floatValue > step / 2 && i in 0 until current.uris.lastIndex) {
                                        move(i, i + 1)
                                        dragX.floatValue -= step
                                    } else if (dragX.floatValue < -step / 2 && i > 0) {
                                        move(i, i - 1)
                                        dragX.floatValue += step
                                    }
                                },
                            )
                        },
                ) {
                    AsyncImage(
                        model = u,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(12.dp))
                                .then(if (lifted) Modifier.border(2.dp, cs.primary, RoundedCornerShape(12.dp)) else Modifier),
                    )
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = .6f))
                            .clickable {
                                val p = current
                                val i = p.uris.indexOf(u)
                                if (i >= 0) change(PhotoSet(p.uris.filterIndexed { k, _ -> k != i }, p.bitmaps.filterIndexed { k, _ -> k != i }))
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(painterResource(R.drawable.close), stringResource(R.string.lyric_video_photo_remove), tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
    }
}

internal fun styleName(s: LyricTextStyle) =
    when (s) {
        LyricTextStyle.KARAOKE -> R.string.lyric_style_karaoke
        LyricTextStyle.POP -> R.string.lyric_style_pop
        LyricTextStyle.TYPEWRITER -> R.string.lyric_style_typewriter
        LyricTextStyle.BLUR -> R.string.lyric_style_blur
        LyricTextStyle.RISE -> R.string.lyric_style_rise
        LyricTextStyle.NEON -> R.string.lyric_style_neon
        LyricTextStyle.ONE_WORD -> R.string.lyric_style_one_word
    }

internal const val MAX_PHOTOS = 10
