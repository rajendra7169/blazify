/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped.share

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * The soundtrack: each top song's real chorus, cut so the line starts exactly on its scene's cut,
 * levelled to the same loudness and crossfaded (equal power, 300 ms) into the next. 48 kHz stereo.
 */
@UnstableApi
internal class YearVideoAudio(
    private val reader: DataSource.Factory,
    private val dir: File,
) {
    companion object {
        const val RATE = 48_000
        private const val MAX_BYTES = 60L * 1024 * 1024
        private const val FADE = .15f // half of the 300 ms crossfade
    }

    /** Returns the mixed PCM (interleaved stereo) and how many songs could not be fetched. */
    suspend fun build(
        songs: List<VideoSong>,
        progress: (Float) -> Unit,
    ): Pair<ShortArray, Int> =
        withContext(Dispatchers.IO) {
            dir.mkdirs()
            var done = 0
            val clips =
                coroutineScope {
                    songs.mapIndexed { k, song ->
                        async {
                            val pcm = runCatching { clip(song, k) }.onFailure { Timber.tag("YearVideo").w(it, "No sound for ${song.id}") }.getOrNull()
                            synchronized(this@YearVideoAudio) { done++ }
                            progress(done / songs.size.toFloat())
                            pcm
                        }
                    }.awaitAll()
                }
            mix(clips) to clips.count { it == null }
        }

    /** The song's bytes: the downloaded or cached copy when there is one, else fetched once. */
    private suspend fun fetch(id: String): File {
        val f = File(dir, "${id.hashCode()}.audio")
        if (f.length() > 0) return f
        val tmp = File(dir, "${id.hashCode()}.part")
        val src = reader.createDataSource()
        try {
            src.open(DataSpec.Builder().setUri(id).setKey(id).build())
            tmp.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    coroutineContext.ensureActive()
                    val n = src.read(buf, 0, buf.size)
                    if (n == C.RESULT_END_OF_INPUT) break
                    out.write(buf, 0, n)
                    total += n
                    check(total < MAX_BYTES) { "Too big" }
                }
            }
        } finally {
            runCatching { src.close() }
        }
        tmp.renameTo(f)
        return f
    }

    /** Decodes the part of the song heard in the video, resampled to 48 kHz stereo floats. */
    private suspend fun clip(
        song: VideoSong,
        k: Int,
    ): FloatArray {
        val file = fetch(song.id)
        val a = Timeline.audioStart(k) - if (k == 0) 0f else FADE
        val b = Timeline.audioEnd(k) + if (k < 4) FADE else 0f
        // Song position at video time T: the chorus line sits exactly on the scene's cut.
        val startUs = (song.chorusMs * 1000 + ((a - Timeline.SONG[k]) * 1_000_000).toLong())
        val endUs = (song.chorusMs * 1000 + ((b - Timeline.SONG[k]) * 1_000_000).toLong())
        val frames = ((b - a) * RATE).toInt()
        val out = FloatArray(frames * 2)

        val ex = MediaExtractor()
        ex.setDataSource(file.absolutePath)
        val track = (0 until ex.trackCount).first { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
        ex.selectTrack(track)
        val format = ex.getTrackFormat(track)
        ex.seekTo(startUs.coerceAtLeast(0), MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(format, null, null, 0)
        codec.start()
        var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var ch = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val info = MediaCodec.BufferInfo()
        var inDone = false
        try {
            loop@ while (true) {
                coroutineContext.ensureActive()
                if (!inDone) {
                    val i = codec.dequeueInputBuffer(5_000)
                    if (i >= 0) {
                        val n = ex.readSampleData(codec.getInputBuffer(i)!!, 0)
                        if (n < 0 || ex.sampleTime > endUs + 200_000) {
                            codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inDone = true
                        } else {
                            codec.queueInputBuffer(i, 0, n, ex.sampleTime, 0)
                            ex.advance()
                        }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 5_000)
                when {
                    o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        rate = codec.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        ch = codec.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                    o >= 0 -> {
                        if (info.size > 0) {
                            val sb = codec.getOutputBuffer(o)!!.order(ByteOrder.LITTLE_ENDIAN)
                            sb.position(info.offset)
                            sb.limit(info.offset + info.size)
                            val shorts = sb.asShortBuffer()
                            val n = shorts.remaining() / ch
                            // Each decoded frame lands where it belongs on the clip's 48 kHz grid.
                            for (j in 0 until n) {
                                val us = info.presentationTimeUs + j * 1_000_000L / rate
                                val idx = ((us - startUs) * RATE / 1_000_000L).toInt()
                                if (idx < 0) continue
                                if (idx >= frames) break
                                val l = shorts.get(j * ch) / 32768f
                                val r = if (ch > 1) shorts.get(j * ch + 1) / 32768f else l
                                // Fill up to the next frame's slot (upsampling) without gaps.
                                val next = (((us + 1_000_000L / rate) - startUs) * RATE / 1_000_000L).toInt().coerceAtMost(frames)
                                for (q in idx until maxOf(idx + 1, next)) {
                                    out[q * 2] = l
                                    out[q * 2 + 1] = r
                                }
                            }
                        }
                        codec.releaseOutputBuffer(o, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break@loop
                    }
                }
            }
        } finally {
            runCatching { codec.stop() }
            codec.release()
            ex.release()
        }
        level(out)
        return out
    }

    /** Brings every clip to about the same loudness, so a quiet ballad does not vanish after a loud one. */
    private fun level(x: FloatArray) {
        var sum = 0.0
        for (v in x) sum += v * v
        val rms = sqrt(sum / x.size.coerceAtLeast(1)).toFloat()
        if (rms < 1e-4f) return
        val g = (0.16f / rms).coerceIn(.5f, 2.5f)
        for (i in x.indices) x[i] *= g
    }

    private fun mix(clips: List<FloatArray?>): ShortArray {
        val total = (Timeline.TOTAL * RATE).toInt()
        val mix = FloatArray(total * 2)
        clips.forEachIndexed { k, c ->
            if (c == null) return@forEachIndexed
            val a = Timeline.audioStart(k) - if (k == 0) 0f else FADE
            val b = Timeline.audioEnd(k) + if (k < 4) FADE else 0f
            val first = (a * RATE).toInt()
            val n = c.size / 2
            for (j in 0 until n) {
                val i = first + j
                if (i !in 0 until total) continue
                val t = i / RATE.toFloat()
                var g = 1f
                // Equal-power fades: in over the first 300 ms, out over the last 300 ms.
                if (k == 0) g *= sin(PI / 2 * seg(t, 0f, .2f)).toFloat()
                else g *= sin(PI / 2 * seg(t, a, a + 2 * FADE)).toFloat()
                if (k < 4) g *= cos(PI / 2 * seg(t, b - 2 * FADE, b)).toFloat()
                mix[i * 2] += c[j * 2] * g
                mix[i * 2 + 1] += c[j * 2 + 1] * g
            }
        }
        val out = ShortArray(total * 2)
        for (i in 0 until total) {
            val t = i / RATE.toFloat()
            // Dip 6 dB under the finale, fade out over the last 0.9 s.
            val g = lerp(1f, .5f, seg(t, Timeline.COLLECT, Timeline.COLLECT + .5f)) * (1f - seg(t, 29.1f, Timeline.TOTAL))
            for (c in 0..1) {
                val v = tanh((mix[i * 2 + c] * g).toDouble()).toFloat() // gentle limiter
                out[i * 2 + c] = (v * 32767f).toInt().toShort()
            }
        }
        return out
    }
}
