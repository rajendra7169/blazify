/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped.share

import android.media.AudioFormat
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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sign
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

        /**
         * Writes [frames] stereo frames at 48 kHz into [out], reading [src] (stereo, [count] frames
         * at [rate]) from source frame [from] on. Same rate: a straight copy from the nearest frame.
         * Other rates: Catmull-Rom interpolation, smooth enough not to add the grit that repeating
         * samples does.
         */
        fun place(
            src: FloatArray,
            count: Int,
            rate: Int,
            from: Double,
            out: FloatArray,
            frames: Int,
        ) {
            fun at(i: Int, c: Int) = if (i in 0 until count) src[i * 2 + c] else 0f
            if (rate == RATE) {
                val o = Math.round(from).toInt()
                for (q in 0 until frames) {
                    out[q * 2] = at(o + q, 0)
                    out[q * 2 + 1] = at(o + q, 1)
                }
                return
            }
            val step = rate.toDouble() / RATE
            for (q in 0 until frames) {
                val p = from + q * step
                val i = floor(p).toInt()
                val t = (p - i).toFloat()
                for (c in 0..1) {
                    val p0 = at(i - 1, c)
                    val p1 = at(i, c)
                    val p2 = at(i + 1, c)
                    val p3 = at(i + 2, c)
                    out[q * 2 + c] = .5f * (2 * p1 + (p2 - p0) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t * t + (3 * p1 - p0 - 3 * p2 + p3) * t * t * t)
                }
            }
        }

        /** Leaves everything below 0.8 untouched and rounds off only the peaks above it. */
        fun limit(x: Float): Float {
            val a = abs(x)
            if (a <= .8f) return x
            return sign(x) * (.8f + .2f * tanh((a - .8f) / .2f))
        }
    }

    /** Returns the mixed PCM (interleaved stereo) and how many songs could not be fetched. */
    suspend fun build(
        songs: List<VideoSong>,
        progress: (Float) -> Unit,
    ): Pair<ShortArray, Int> =
        withContext(Dispatchers.IO) {
            dir.mkdirs()
            val started = System.nanoTime()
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
            val mixed = mix(clips)
            YearVideoTimes.note("soundtrack ${YearVideoTimes.ms(started)} ms for ${songs.size} songs")
            mixed to clips.count { it == null }
        }

    /** The song's bytes: the downloaded or cached copy when there is one, else fetched once. */
    private suspend fun fetch(id: String): File {
        val f = File(dir, "${id.hashCode()}.audio")
        if (f.length() > 0) return f
        val tmp = File(dir, "${id.hashCode()}.part")
        try {
            copy(id, tmp, fresh = false)
        } catch (e: java.io.IOException) {
            // The player's copy had a hole and nothing to fill it from: once more, with the
            // song's address looked up first.
            Timber.tag("YearVideo").w(e, "Song read failed, asking for its address")
            tmp.delete()
            copy(id, tmp, fresh = true)
        }
        tmp.renameTo(f)
        return f
    }

    private suspend fun copy(
        id: String,
        tmp: File,
        fresh: Boolean,
    ) {
        val src = reader.createDataSource()
        try {
            src.open(
                DataSpec.Builder().setUri(id).setKey(id).apply {
                    if (fresh) setCustomData(com.blazify.music.playback.DownloadUtil.FRESH_ADDRESS)
                }.build(),
            )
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
    }

    /** Decodes the part of the song heard in the video, resampled to 48 kHz stereo floats. */
    private suspend fun clip(
        song: VideoSong,
        k: Int,
    ): FloatArray {
        val fetchStart = System.nanoTime()
        val file = fetch(song.id)
        YearVideoTimes.note("song ${k + 1} fetched in ${YearVideoTimes.ms(fetchStart)} ms (${file.length() / 1024} KB)")
        val a = Timeline.audioStart(k) - if (k == 0) 0f else FADE
        val b = Timeline.audioEnd(k) + if (k < 4) FADE else 0f
        // Song position at video time T: the chorus line sits exactly on the scene's cut.
        val startUs = (song.chorusMs * 1000 + ((a - Timeline.SONG[k]) * 1_000_000).toLong())
        val endUs = (song.chorusMs * 1000 + ((b - Timeline.SONG[k]) * 1_000_000).toLong())
        val out = decode(file, startUs, endUs, ((b - a) * RATE).toInt())
        level(out)
        return out
    }

    /**
     * One stretch of one song, [startMs] to [endMs], as 48 kHz stereo: faded in over 120 ms and
     * out over 600 ms, levelled, ready to encode. For the lyric video.
     */
    suspend fun range(
        id: String,
        startMs: Long,
        endMs: Long,
    ): ShortArray =
        withContext(Dispatchers.IO) {
            dir.mkdirs()
            val file = fetch(id)
            val frames = ((endMs - startMs) * RATE / 1000).toInt()
            val x = decode(file, startMs * 1000, endMs * 1000, frames)
            YearVideoTimes.note("lyric sound: ${file.length() / 1024} KB file, peak ${x.maxOfOrNull { kotlin.math.abs(it) } ?: 0f}")
            level(x)
            val fadeIn = RATE * 12 / 100
            val fadeOut = RATE * 6 / 10
            ShortArray(x.size) { i ->
                val q = i / 2
                val g = minOf(1f, q / fadeIn.toFloat(), (frames - q) / fadeOut.toFloat()).coerceAtLeast(0f)
                (limit(x[i] * g) * 32767f).toInt().toShort()
            }
        }

    /** Decodes [startUs] to [endUs] of [file], resampled to [frames] stereo frames at 48 kHz. */
    private suspend fun decode(
        file: File,
        startUs: Long,
        endUs: Long,
        frames: Int,
    ): FloatArray {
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
        var isFloat = false
        val info = MediaCodec.BufferInfo()
        var inDone = false
        // Decoded audio, counted sample by sample from the first buffer's time. Working out each
        // sample's slot from rounded timestamps instead dropped and doubled samples thousands of
        // times a second, which sounded like hiss over the songs.
        var anchorUs = -1L
        var pcm = FloatArray(RATE * 2 * 8)
        var count = 0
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
                        val f = codec.outputFormat
                        rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        isFloat = f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                            f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                    }
                    o >= 0 -> {
                        if (info.size > 0) {
                            if (anchorUs < 0) anchorUs = info.presentationTimeUs
                            val bb = codec.getOutputBuffer(o)!!.order(ByteOrder.LITTLE_ENDIAN)
                            bb.position(info.offset)
                            bb.limit(info.offset + info.size)
                            val n = if (isFloat) bb.remaining() / 4 / ch else bb.remaining() / 2 / ch
                            if ((count + n) * 2 > pcm.size) pcm = pcm.copyOf(maxOf(pcm.size * 2, (count + n) * 2))
                            if (isFloat) {
                                val fb = bb.asFloatBuffer()
                                for (j in 0 until n) {
                                    val l = fb.get(j * ch)
                                    pcm[(count + j) * 2] = l
                                    pcm[(count + j) * 2 + 1] = if (ch > 1) fb.get(j * ch + 1) else l
                                }
                            } else {
                                val sb = bb.asShortBuffer()
                                for (j in 0 until n) {
                                    val l = sb.get(j * ch) / 32768f
                                    pcm[(count + j) * 2] = l
                                    pcm[(count + j) * 2 + 1] = if (ch > 1) sb.get(j * ch + 1) / 32768f else l
                                }
                            }
                            count += n
                        }
                        codec.releaseOutputBuffer(o, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break@loop
                        // Enough decoded past the end of the clip.
                        if (anchorUs >= 0 && anchorUs + count * 1_000_000L / rate > endUs + 50_000) break@loop
                    }
                }
            }
        } finally {
            runCatching { codec.stop() }
            codec.release()
            ex.release()
        }
        if (anchorUs >= 0) place(pcm, count, rate, (startUs - anchorUs) * rate / 1_000_000.0, out, frames)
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
                out[i * 2 + c] = (limit(mix[i * 2 + c] * g) * 32767f).toInt().toShort()
            }
        }
        return out
    }
}
