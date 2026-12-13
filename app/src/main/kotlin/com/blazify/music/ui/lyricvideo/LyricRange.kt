/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.lyricvideo

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import com.blazify.music.LocalPlayerConnection
import com.blazify.music.R
import com.blazify.music.ui.screens.wrapped.share.YearVideoAudio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import timber.log.Timber
import kotlin.math.abs

/** "1:32" */
internal fun clock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

/**
 * Choosing the part of the song: a bar over the whole song with a tick where each line starts.
 * Drag either end, or the middle to slide the whole part; tap to bring the nearer end there.
 * The ends stick to where lines begin when they come close, and ±1 s nudges them exactly.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun RangePanel(
    request: LyricVideoRequest,
    ed: LyricEditorState,
    data: LyricVideoData,
    maker: LyricVideoMaker,
) {
    val cs = MaterialTheme.colorScheme
    val entries = request.entries
    val songMs =
        remember(request) {
            val lastLine = entries.filter { LyricClip.usable(it) }.maxOfOrNull { it.time } ?: 0L
            maxOf(request.durationMs, lastLine + 5_000, ClipEdits.RANGE_MIN)
        }
    val ticks = remember(request) { entries.filter { LyricClip.usable(it) && it.time < songMs }.map { it.time } }
    val edits = ed.edits
    val kept = edits.range ?: (data.songStartMs to data.songEndMs)
    // The part being moved; it becomes the video's when the finger lifts.
    var from by remember(kept) { mutableLongStateOf(kept.first) }
    var to by remember(kept) { mutableLongStateOf(kept.second) }
    val lines = remember(from, to) { LyricClip.range(entries, from, to, request.durationMs)?.lines?.size ?: 0 }

    fun commit(
        f: Long,
        t: Long,
    ) {
        from = f
        to = t
        if (LyricClip.range(entries, f, t, request.durationMs) != null) {
            ed.change(edits = ed.edits.copy(length = ClipLength.CUSTOM, fromMs = f, toMs = t))
        }
    }

    // Keeps the part 5–60 s long and inside the song; moving one end past the limit pulls the other.
    fun setStart(v: Long) {
        val f = v.coerceIn(0, songMs - ClipEdits.RANGE_MIN)
        from = f
        to = to.coerceIn(f + ClipEdits.RANGE_MIN, minOf(songMs, f + ClipEdits.RANGE_MAX))
    }

    fun setEnd(v: Long) {
        val t = v.coerceIn(ClipEdits.RANGE_MIN, songMs)
        to = t
        from = from.coerceIn(maxOf(0, t - ClipEdits.RANGE_MAX), t - ClipEdits.RANGE_MIN)
    }

    fun slide(by: Long) {
        val len = to - from
        // A kept part longer than the song as known here (its length unknown) would make the
        // upper bound fall below 0, and coerceIn would throw.
        val f = (from + by).coerceIn(0, (songMs - len).coerceAtLeast(0))
        from = f
        to = f + len
    }

    // Line starts the ends stick to, when within 1.5 s: the start a moment before a line, the end
    // a moment after the next one begins.
    fun snapStart(v: Long) = ticks.map { it - LyricClip.LEAD_MS }.filter { it >= 0 }.minByOrNull { abs(it - v) }?.takeIf { abs(it - v) < 1_500 } ?: v

    fun snapEnd(v: Long) = ticks.map { it + LyricClip.TAIL_MS }.filter { it <= songMs }.minByOrNull { abs(it - v) }?.takeIf { abs(it - v) < 1_500 } ?: v

    // Listen: the chosen part on its own, from the sound the video will use.
    var playing by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var head by remember { mutableLongStateOf(-1L) }
    val player = LocalPlayerConnection.current
    val clip by rememberUpdatedState(data)
    // A new part stops what is playing; Listen again plays the new one.
    LaunchedEffect(data.songStartMs, data.songEndMs) { playing = false }
    LaunchedEffect(playing) {
        head = -1L
        if (!playing) return@LaunchedEffect
        val d = clip
        loading = true
        val pcm =
            try {
                maker.listen(d)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                Timber.tag("LyricVideo").w(e, "No sound to listen to")
                null
            } finally {
                loading = false
            }
        if (pcm == null || pcm.isEmpty()) {
            playing = false
            return@LaunchedEffect
        }
        player?.player?.pause()
        play(pcm) { head = d.songStartMs + it }
        head = -1L
        playing = false
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // First, where it can't be missed: plain lyrics only follow the song roughly.
        if (request.estimated) {
            Text(
                stringResource(R.string.lyric_range_estimated),
                color = cs.onSecondaryContainer,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(cs.secondaryContainer)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text(
                    clock(from) + " – " + clock(to),
                    color = cs.onSurface,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    if (lines == 0) {
                        stringResource(R.string.lyric_range_no_words)
                    } else {
                        stringResource(R.string.lyric_video_meta, pluralStringResource(R.plurals.lyric_range_lines, lines, lines), ((to - from + 500) / 1000).toInt())
                    },
                    color = if (lines == 0) cs.error else cs.onSurfaceVariant,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                )
            }
            FilledTonalButton(onClick = { playing = !playing }) {
                if (loading) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = cs.onSecondaryContainer)
                } else {
                    Icon(painterResource(if (playing) R.drawable.lyric_stop else R.drawable.play), null, Modifier.size(18.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text(stringResource(if (playing) R.string.lyric_range_stop else R.string.lyric_range_listen))
            }
        }
        RangeBar(
            songMs = songMs,
            ticks = ticks,
            from = from,
            to = to,
            head = head,
            onStart = ::setStart,
            onEnd = ::setEnd,
            onSlide = ::slide,
            onJump = { ms -> slide(ms - from) },
            onDone = { which ->
                when (which) {
                    Grab.START -> commit(snapStart(from).coerceIn(to - ClipEdits.RANGE_MAX, to - ClipEdits.RANGE_MIN), to)
                    Grab.END -> {
                        // Never a bound below the lowest, even for a start near the song's known end.
                        val lo = from + ClipEdits.RANGE_MIN
                        commit(from, snapEnd(to).coerceIn(lo, maxOf(lo, minOf(songMs, from + ClipEdits.RANGE_MAX))))
                    }
                    Grab.BOTH -> commit(from, to)
                }
            },
        )
        Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
            Nudge(stringResource(R.string.lyric_range_start), Modifier.weight(1f)) { d ->
                setStart(from + d)
                commit(from, to)
            }
            Spacer(Modifier.width(12.dp))
            Nudge(stringResource(R.string.lyric_range_end), Modifier.weight(1f)) { d ->
                setEnd(to + d)
                commit(from, to)
            }
        }
        Hint(stringResource(R.string.lyric_range_hint))
    }
}

private enum class Grab { START, END, BOTH }

@Composable
private fun Nudge(
    label: String,
    modifier: Modifier,
    onNudge: (Long) -> Unit,
) {
    val less = stringResource(R.string.lyric_range_earlier, label)
    val more = stringResource(R.string.lyric_range_later, label)
    // The label on its own line above its two buttons: beside them it was squeezed until the
    // word broke ("Sta/rt") on a phone with a larger text size.
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, maxLines = 1)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Choice("−1 s", false, Modifier.semantics { contentDescription = less }) { onNudge(-1_000) }
            Choice("+1 s", false, Modifier.semantics { contentDescription = more }) { onNudge(1_000) }
        }
    }
}

/** The bar: the whole song, the chosen part filled, line ticks above, a handle at each end. */
@Composable
private fun RangeBar(
    songMs: Long,
    ticks: List<Long>,
    from: Long,
    to: Long,
    head: Long,
    onStart: (Long) -> Unit,
    onEnd: (Long) -> Unit,
    onSlide: (Long) -> Unit,
    onJump: (Long) -> Unit,
    onDone: (Grab) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val inset = with(density) { 16.dp.toPx() }
    val reach = with(density) { 28.dp.toPx() }
    val cur by rememberUpdatedState(from to to)
    val calls by rememberUpdatedState(listOf(onStart, onEnd, onSlide, onJump))
    val done by rememberUpdatedState(onDone)
    val start = stringResource(R.string.lyric_range_start)
    val label = start + " " + clock(from) + ", " + stringResource(R.string.lyric_range_end) + " " + clock(to)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .semantics { contentDescription = label }
            .pointerInput(songMs) {
                fun msAt(x: Float) = ((x - inset) / (size.width - 2 * inset) * songMs).toLong().coerceIn(0, songMs)
                fun xAt(ms: Long) = inset + (size.width - 2 * inset) * ms / songMs
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val (f, t) = cur
                    val df = abs(down.position.x - xAt(f))
                    val dt = abs(down.position.x - xAt(t))
                    // The nearer end when the finger lands on one; otherwise the whole part.
                    val grab =
                        when {
                            df <= reach && df < dt -> Grab.START
                            dt <= reach -> Grab.END
                            df <= reach -> Grab.START
                            else -> Grab.BOTH
                        }
                    var last = msAt(down.position.x)
                    val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                    if (drag == null) {
                        // No drag: a tap moves the part to start there (an end tapped stays put).
                        val up = currentEvent.changes.firstOrNull { it.id == down.id }
                        if (up != null && !up.pressed && grab == Grab.BOTH) {
                            calls[3](last)
                            done(Grab.BOTH)
                        }
                        return@awaitEachGesture
                    }
                    fun move(x: Float) {
                        val ms = msAt(x)
                        when (grab) {
                            Grab.START -> calls[0](ms)
                            Grab.END -> calls[1](ms)
                            Grab.BOTH -> calls[2](ms - last)
                        }
                        last = ms
                    }
                    move(drag.position.x)
                    horizontalDrag(drag.id) { change ->
                        change.consume()
                        move(change.position.x)
                    }
                    done(grab)
                }
            },
    ) {
        val w = size.width - 2 * inset
        fun x(ms: Long) = inset + w * ms / songMs
        val trackY = size.height * .68f
        val trackH = 8.dp.toPx()
        val r = CornerRadius(trackH / 2)
        drawRoundRect(cs.surfaceVariant, Offset(inset, trackY - trackH / 2), Size(w, trackH), r)
        drawRoundRect(cs.primary, Offset(x(from), trackY - trackH / 2), Size(x(to) - x(from), trackH), r)
        // A tick where each line starts: the lines in the part stand out.
        val tickTop = 6.dp.toPx()
        val tickBottom = trackY - 18.dp.toPx()
        ticks.forEach { t ->
            val on = t in from until to
            drawLine(
                if (on) cs.primary else cs.onSurfaceVariant.copy(alpha = .35f),
                Offset(x(t), if (on) tickTop else tickTop + 6.dp.toPx()),
                Offset(x(t), tickBottom),
                strokeWidth = 2.dp.toPx(),
            )
        }
        if (head in from..to) {
            drawLine(cs.onSurface, Offset(x(head), trackY - 12.dp.toPx()), Offset(x(head), trackY + 12.dp.toPx()), strokeWidth = 3.dp.toPx())
        }
        // Slim upright handles, so the two ends of a short part never cover each other.
        val hw = 6.dp.toPx()
        val hh = 28.dp.toPx()
        listOf(from, to).forEach { ms ->
            drawRoundRect(cs.onPrimary, Offset(x(ms) - hw / 2 - 2.dp.toPx(), trackY - hh / 2 - 2.dp.toPx()), Size(hw + 4.dp.toPx(), hh + 4.dp.toPx()), CornerRadius(hw))
            drawRoundRect(cs.primary, Offset(x(ms) - hw / 2, trackY - hh / 2), Size(hw, hh), CornerRadius(hw / 2))
        }
    }
}

/** Plays 48 kHz stereo sound, telling where it is in ms, until it ends or is stopped. */
private suspend fun play(
    pcm: ShortArray,
    onHead: (Long) -> Unit,
) = withContext(Dispatchers.IO) {
    val rate = YearVideoAudio.RATE
    val min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
    val track =
        AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setBufferSizeInBytes(maxOf(min, rate / 5 * 4))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    try {
        track.play()
        val frames = pcm.size / 2
        var i = 0
        // A tenth of a second at a time, so Stop is quick.
        while (i < pcm.size && isActive) {
            val n = track.write(pcm, i, minOf(rate / 10 * 2, pcm.size - i))
            if (n <= 0) break
            i += n
            onHead(track.playbackHeadPosition * 1000L / rate)
        }
        while (isActive && track.playbackHeadPosition < frames && track.playState == AudioTrack.PLAYSTATE_PLAYING) {
            onHead(track.playbackHeadPosition * 1000L / rate)
            delay(50)
        }
    } finally {
        runCatching { track.pause() }
        runCatching { track.flush() }
        track.release()
    }
}
