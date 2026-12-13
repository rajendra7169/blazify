/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.lyricvideo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import androidx.core.graphics.createBitmap
import androidx.media3.common.util.UnstableApi
import androidx.palette.graphics.Palette
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import com.blazify.music.BuildConfig
import com.blazify.music.R
import com.blazify.music.lyrics.LyricsEntry
import com.blazify.music.ui.screens.wrapped.share.VideoDevice
import com.blazify.music.ui.screens.wrapped.share.VideoFonts
import com.blazify.music.ui.screens.wrapped.share.VideoLine
import com.blazify.music.ui.screens.wrapped.share.VideoWord
import com.blazify.music.ui.screens.wrapped.share.YearScene
import com.blazify.music.ui.screens.wrapped.share.YearVideoAudio
import com.blazify.music.ui.screens.wrapped.share.YearVideoEncoder
import com.blazify.music.ui.screens.wrapped.share.YearVideoEntryPoint
import com.blazify.music.ui.screens.wrapped.share.YearVideoMaker
import com.blazify.music.ui.screens.wrapped.share.YearVideoTimes
import com.blazify.music.ui.screens.wrapped.share.scaledCrop
import com.blazify.music.ui.screens.wrapped.share.softBlur
import com.blazify.music.utils.loadedBitmap
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** What the lyrics screen hands over: the song, its lyrics and the lines picked. */
class LyricVideoRequest(
    val id: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String?,
    val durationMs: Long,
    val entries: List<LyricsEntry>,
    val selected: List<Int>,
    /** Opened straight from the lyrics screen: starts on choosing the part of the song. */
    val direct: Boolean = false,
    /** The lyrics came without times, and [entries] carry times spread over the song by [LyricClip.estimated]. */
    val estimated: Boolean = false,
)

/** The stretch of the song a lyric video covers and the lines it shows. */
internal data class LyricClip(
    val startMs: Long,
    val endMs: Long,
    val lines: List<Int>,
) {
    val seconds get() = (endMs - startMs) / 1000f

    companion object {
        /** The video starts this long before the first line, so it lands on a moving picture. */
        const val LEAD_MS = 700L
        const val TAIL_MS = 700L
        const val MIN_MS = 6_000L
        const val MAX_MS = 30_000L

        /** A line counts as still being sung this long at most: past it is music before the next. */
        const val SUNG_MAX_MS = 8_000L

        fun usable(e: LyricsEntry) = e.text.any { it.isLetterOrDigit() }

        /** True when the lyrics carry times, so a video can follow them. */
        fun synced(entries: List<LyricsEntry>) = entries.count { it.time > 0 } >= 4

        /**
         * Plain lyrics (most Nepali and Hindi songs have only these) carry no times, so each line
         * gets the time the lyrics screen already shows it at: the lines spread over the sung
         * part of the song (past a ~10% intro, capped at 12 s, and before a ~7% outro), a little
         * after the estimate so a line never shows before it is sung. The words follow the song
         * roughly rather than to the beat, and the person can move the part until they match.
         * Null for a song too short or with too few lines to spread.
         */
        fun estimated(
            entries: List<LyricsEntry>,
            durationMs: Long,
            lagMs: Long = 900L,
        ): List<LyricsEntry>? {
            if (durationMs < 30_000) return null
            if (entries.count { usable(it) } < 4) return null
            val introMs = (durationMs * 0.10f).toLong().coerceAtMost(12_000L)
            val outroMs = (durationMs * 0.07f).toLong()
            val span = (durationMs - introMs - outroMs).coerceAtLeast(1L)
            return entries.mapIndexed { i, e ->
                e.copy(time = introMs + lagMs + span * i / entries.size, words = null)
            }
        }

        /**
         * From the first picked line to the end of the last, with the lines in between, kept to
         * 6–30 s: a longer pick loses lines from the end, a shorter one runs on into the music.
         * Null when the lyrics have no times or nothing usable was picked.
         */
        fun of(
            entries: List<LyricsEntry>,
            selected: List<Int>,
            durationMs: Long,
            lengthMs: Long = 0,
        ): LyricClip? {
            if (!synced(entries)) return null
            val picked = selected.filter { it in entries.indices }.sorted()
            if (picked.isEmpty()) return null
            val first = picked.first()
            val last = picked.last()
            var lines = (first..last).filter { usable(entries[it]) }
            if (lines.isEmpty()) return null
            // A line timed past the song's end is not a real time (plain lyrics get stand-ins).
            if (durationMs > 0 && entries[lines.first()].time >= durationMs) return null
            val start = (entries[lines.first()].time - LEAD_MS).coerceAtLeast(0)
            // A set length: from the first picked line on, with every line that starts in it.
            if (lengthMs > 0) {
                var end = start + lengthMs
                if (durationMs > 0) end = minOf(end, durationMs)
                val firstTime = entries[lines.first()].time
                val all = entries.indices.filter { i -> i >= lines.first() && usable(entries[i]) && entries[i].time >= firstTime && entries[i].time < end - 1_000 }
                if (all.isEmpty() || end - start < 2_000) return null
                return LyricClip(start, end, all)
            }
            fun endOf(i: Int): Long {
                val next = entries.drop(i + 1).firstOrNull { it.time > entries[i].time }?.time
                return (next ?: (entries[i].time + 4_000)) + TAIL_MS
            }
            var end = endOf(lines.last())
            if (end - start > MAX_MS) {
                lines = lines.filter { entries[it].time < start + MAX_MS - 1_500 }
                if (lines.isEmpty()) return null
                end = minOf(endOf(lines.last()), start + MAX_MS)
            }
            if (end - start < MIN_MS) end = start + MIN_MS
            if (durationMs > 0 && end > durationMs) end = maxOf(durationMs, entries[lines.last()].time + 1_000)
            return LyricClip(start, end, lines)
        }

        /** When line [i] stops being sung: the next line's start, or 4 s on for the last. */
        fun lineEnd(
            entries: List<LyricsEntry>,
            i: Int,
        ): Long = entries.drop(i + 1).firstOrNull { it.time > entries[i].time }?.time ?: (entries[i].time + 4_000)

        /**
         * A part of the song the person marked by time, with every line sung in it: a line
         * already going at the start counts when it goes on for a second or more (the one that
         * only ends in the moment before the first line, [LEAD_MS], would just flash), one
         * starting in the last second does not. Null when no words fall in it.
         */
        fun range(
            entries: List<LyricsEntry>,
            fromMs: Long,
            toMs: Long,
            durationMs: Long,
        ): LyricClip? {
            if (!synced(entries)) return null
            val start = fromMs.coerceAtLeast(0)
            val end = if (durationMs > 0) minOf(toMs, durationMs) else toMs
            if (end - start < 2_000) return null
            val lines =
                entries.indices.filter { i ->
                    val e = entries[i]
                    usable(e) && (durationMs <= 0 || e.time < durationMs) && e.time < end - 1_000 && minOf(lineEnd(entries, i), e.time + SUNG_MAX_MS) > start + 1_000
                }
            if (lines.isEmpty()) return null
            return LyricClip(start, end, lines)
        }
    }
}

/** Builds a lyric video: the song's real sound under the lines, drawn and encoded on the phone. */
@UnstableApi
internal class LyricVideoMaker(
    context: Context,
) {
    private val context = context.applicationContext
    private val ep = EntryPointAccessors.fromApplication(this.context, YearVideoEntryPoint::class.java)
    private val dir = File(this.context.cacheDir, "lyricvideo")
    val fonts by lazy { VideoFonts(this.context) }

    enum class Phase { SONG, DRAWING }

    /** The video's data for these edits; the cover and its colour are fetched once. */
    suspend fun load(
        r: LyricVideoRequest,
        edits: ClipEdits = ClipEdits(),
    ): LyricVideoData? =
        withContext(Dispatchers.IO) {
            val clip =
                edits.range.let { range ->
                    if (range != null) {
                        LyricClip.range(r.entries, range.first, range.second, r.durationMs)
                    } else {
                        LyricClip.of(r.entries, r.selected, r.durationMs, edits.length.ms)
                    }
                } ?: return@withContext null
            YearVideoTimes.note(
                "lyric clip ${clip.startMs}-${clip.endMs} ms of ${r.durationMs}, lines ${clip.lines} from picked ${r.selected}, " +
                    "times ${clip.lines.map { r.entries[it].time }}",
            )
            val art =
                this@LyricVideoMaker.art?.takeIf { it.id == r.id } ?: run {
                    val cover = image(r.thumbnailUrl) ?: placeholder()
                    val color =
                        Palette.from(cover).maximumColorCount(16).generate().let { p ->
                            p.getVibrantColor(p.getDominantColor(0xffffa726.toInt()))
                        }
                    Art(r.id, cover, cover.scaledCrop(540, 960).softBlur(18), color)
                }.also { this@LyricVideoMaker.art = it }
            val cover = art.cover
            val color = art.color
            val backdrop = art.backdrop
            LyricVideoData(
                id = r.id,
                title = r.title,
                artist = r.artist,
                cover = cover,
                backdrop = backdrop,
                color = color,
                lines = lines(r.entries, clip, edits),
                seconds = clip.seconds,
                songStartMs = clip.startMs,
                songEndMs = clip.endMs,
                songDurationMs = r.durationMs,
                logo = logos.first,
                logoWhite = logos.second,
                entryIndex = clip.lines,
            )
        }

    private class Art(
        val id: String,
        val cover: Bitmap,
        val backdrop: Bitmap,
        val color: Int,
    )

    @Volatile private var art: Art? = null

    private val logos by lazy {
        BitmapFactory.decodeResource(context.resources, R.drawable.blaze_logo) to
            BitmapFactory.decodeResource(context.resources, R.drawable.blaze_logo_white)
    }

    /** Colours that suit the photos, or the cover when there are none. */
    suspend fun colours(
        data: LyricVideoData,
        photos: PhotoSet,
    ): List<Int> = withContext(Dispatchers.Default) { swatches(photos.bitmaps.ifEmpty { listOf(data.cover) }) }

    fun scene(
        data: LyricVideoData,
        spec: LyricSpec,
    ): YearScene = lyricScene(spec, data, fonts, beats(data))

    /** The beats of this clip if its sound is in hand already, else none yet. */
    fun beats(data: LyricVideoData): List<Beat> = beatCache?.takeIf { it.first == clipKey(data) }?.second.orEmpty()

    /**
     * Gets the song's sound and finds its beats while the person is still choosing, so the
     * previews change photos on the beat and Make has the sound waiting.
     */
    suspend fun prepare(data: LyricVideoData): List<Beat> = YearVideoMaker.encoding.withLock { beatsOf(data, sound(data)) }

    private fun beatsOf(
        data: LyricVideoData,
        pcm: ShortArray,
    ): List<Beat> {
        val k = clipKey(data)
        beatCache?.takeIf { it.first == k }?.let { return it.second }
        val b = LyricBeats.find(pcm)
        YearVideoTimes.note("lyric beats: ${b.size} in ${data.seconds} s")
        beatCache = k to b
        return b
    }

    private fun clipKey(data: LyricVideoData) = "${data.id}@${data.songStartMs}-${data.songEndMs}"

    /**
     * The person's photos, each cropped to fill the video's frame at the size it is made, so a
     * frame never scales a 12-megapixel picture. Photos already baked are kept, not redone.
     */
    suspend fun photos(
        uris: List<android.net.Uri>,
        have: PhotoSet,
    ): PhotoSet =
        withContext(Dispatchers.IO) {
            val h = VideoDevice.height(context)
            val w = h * 9 / 16
            val keep = ArrayList<android.net.Uri>()
            val out = ArrayList<Bitmap>()
            uris.forEach { u ->
                val old = have.uris.indexOf(u)
                val b =
                    if (old >= 0) {
                        have.bitmaps[old]
                    } else {
                        runCatching {
                            val req =
                                ImageRequest.Builder(context)
                                    .data(u)
                                    .size(w, h)
                                    .scale(coil3.size.Scale.FILL)
                                    .memoryCachePolicy(coil3.request.CachePolicy.DISABLED)
                                    .allowHardware(false)
                                    .build()
                            context.imageLoader.execute(req).loadedBitmap()?.let { src ->
                                val soft = if (src.config == Bitmap.Config.HARDWARE) src.copy(Bitmap.Config.ARGB_8888, false) else src
                                soft.scaledCrop(w, h)
                            }
                        }.getOrNull()
                    }
                if (b != null) {
                    keep += u
                    out += b
                }
            }
            PhotoSet(keep, out)
        }

    /** Makes the MP4, or hands back the one already made from the same lines and look. */
    suspend fun make(
        data: LyricVideoData,
        spec: LyricSpec,
        progress: (Phase, Float) -> Unit,
        preview: (Bitmap) -> Unit = {},
    ): File =
        YearVideoMaker.encoding.withLock {
            ready(data, spec)?.let { return@withLock it }
            dir.mkdirs()
            progress(Phase.SONG, 0f)
            val started = System.nanoTime()
            val pcm = sound(data)
            YearVideoTimes.note("lyric video sound ${YearVideoTimes.ms(started)} ms")
            val beats = beatsOf(data, pcm)
            progress(Phase.SONG, 1f)
            val out = file(data, spec)
            val part = File(dir, out.name + ".part")
            withContext(Dispatchers.Default) {
                YearVideoEncoder(part).encode(
                    newScene = { lyricScene(spec, data, fonts, beats) },
                    pcm = pcm,
                    workers = VideoDevice.workers(context),
                    height = VideoDevice.height(context),
                    progress = { progress(Phase.DRAWING, it) },
                    onFrame = preview,
                    seconds = data.seconds,
                    frameH = spec.frameH,
                )
            }
            if (!part.renameTo(out)) error("Could not keep the video")
            keyFile(out).writeText(key(data, spec))
            tidy()
            out
        }

    fun ready(
        data: LyricVideoData,
        spec: LyricSpec,
    ): File? {
        val out = file(data, spec)
        val k = runCatching { keyFile(out).readText() }.getOrNull() ?: return null
        return out.takeIf { it.exists() && it.length() > 0 && k == key(data, spec) }
    }

    /** The clip's sound to listen to: the one in hand, or fetched like Make would. */
    suspend fun listen(data: LyricVideoData): ShortArray =
        // Not behind the video's lock: a look being made in the background must not keep
        // Listen silent for half a minute.
        last?.takeIf { it.first == clipKey(data) }?.second ?: withContext(Dispatchers.IO) { sound(data) }

    /** The song's sound for this clip, fetched once and kept for the other looks. */
    private suspend fun sound(data: LyricVideoData): ShortArray {
        val k = clipKey(data)
        last?.takeIf { it.first == k }?.let { return it.second }
        val pcm = YearVideoAudio(ep.downloadUtil().songReader(), File(dir, "audio")).range(data.id, data.songStartMs, data.songEndMs)
        last = k to pcm
        return pcm
    }

    private fun file(
        data: LyricVideoData,
        spec: LyricSpec,
    ): File {
        val safe = data.title.filter { it.isLetterOrDigit() || it == ' ' }.trim().replace(' ', '-').take(40).ifEmpty { "song" }
        return File(dir, "Blazify-$safe-${spec.id}.mp4")
    }

    private fun keyFile(out: File) = File(dir, out.name + ".key")

    private fun key(
        data: LyricVideoData,
        spec: LyricSpec,
    ): String =
        buildString {
            append(8).append('|').append(spec.id).append('|').append(VideoDevice.height(context)).append('|')
            append(BuildConfig.VERSION_CODE).append('|').append(data.id).append('|')
            append(data.songStartMs).append('-').append(data.songEndMs).append('|').append(data.title).append('|').append(data.artist).append('|')
            data.lines.forEach { l ->
                append(l.text).append('@').append(l.start).append(';')
                l.words.forEach { w -> append(w.start).append(',') }
            }
        }.let { text ->
            java.security.MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
        }

    /** Keeps the newest few videos and the fetched songs from growing without end. */
    private fun tidy() {
        val videos = dir.listFiles { f -> f.name.endsWith(".mp4") }?.sortedByDescending { it.lastModified() } ?: return
        videos.drop(9).forEach { v ->
            v.delete()
            keyFile(v).delete()
        }
        File(dir, "audio").listFiles()?.sortedByDescending { it.lastModified() }?.drop(3)?.forEach { it.delete() }
    }

    /**
     * The same video with no sound, for posting with the app's own copy of the song (it then
     * joins that song's page, and is never muted): only the picture is copied, nothing redrawn.
     */
    suspend fun withoutSound(video: File): File =
        withContext(Dispatchers.IO) {
            val out = File(dir, video.nameWithoutExtension + "-nosound.mp4")
            if (out.exists() && out.lastModified() >= video.lastModified()) return@withContext out
            val part = File(dir, out.name + ".part")
            val ex = android.media.MediaExtractor()
            val mux = android.media.MediaMuxer(part.absolutePath, android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var started = false
            try {
                ex.setDataSource(video.absolutePath)
                val track = (0 until ex.trackCount).first { ex.getTrackFormat(it).getString(android.media.MediaFormat.KEY_MIME)?.startsWith("video/") == true }
                ex.selectTrack(track)
                val t = mux.addTrack(ex.getTrackFormat(track))
                mux.start()
                started = true
                val buf = java.nio.ByteBuffer.allocate(4 * 1024 * 1024)
                val info = android.media.MediaCodec.BufferInfo()
                while (true) {
                    val n = ex.readSampleData(buf, 0)
                    if (n < 0) break
                    info.set(0, n, ex.sampleTime, if ((ex.sampleFlags and android.media.MediaExtractor.SAMPLE_FLAG_SYNC) != 0) android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                    mux.writeSampleData(t, buf, info)
                    ex.advance()
                }
            } finally {
                runCatching { if (started) mux.stop() }
                mux.release()
                ex.release()
            }
            if (!part.renameTo(out)) error("Could not keep the video")
            out
        }

    /** Drops the kept sound; the finished videos stay. */
    fun cleanUp() {
        last = null
        beatCache = null
        YearVideoEncoder.forgetAudio()
    }

    private suspend fun image(url: String?): Bitmap? {
        if (url.isNullOrBlank()) return null
        val big = url.replace(Regex("=w\\d+-h\\d+"), "=w800-h800").replace(Regex("=s\\d+"), "=s800")
        val req = ImageRequest.Builder(context).data(big).size(800).allowHardware(false).build()
        val b = runCatching { context.imageLoader.execute(req).loadedBitmap() }.getOrNull() ?: return null
        return if (b.config == Bitmap.Config.HARDWARE) b.copy(Bitmap.Config.ARGB_8888, false) else b
    }

    private fun placeholder(): Bitmap {
        val b = createBitmap(800, 800)
        Canvas(b).drawColor(0xff2a1a0c.toInt())
        return b
    }

    /** The lines on the video's clock, each word with its time (the lyrics' own, or spread by length). */
    private fun lines(
        entries: List<LyricsEntry>,
        clip: LyricClip,
        edits: ClipEdits,
    ): List<VideoLine> {
        // Lyrics moved earlier ([ClipEdits.shiftMs] above 0) come in sooner against the sound.
        val base = clip.startMs + edits.shiftMs
        val len = clip.seconds
        return clip.lines.map { i ->
            val e = entries[i]
            val start = (e.time - base) / 1000f
            val next = entries.drop(i + 1).firstOrNull { it.time > e.time }?.time
            val end = minOf(if (next != null) (next - base) / 1000f else start + 4f, len - .2f).coerceAtLeast(start + .4f)
            val own = e.text.trim()
            val text = edits.texts[i]?.trim()?.takeIf { it.isNotEmpty() } ?: own
            VideoLine(text, start, end, words(text, e, start, end, base, fixed = text != own))
        }
    }

    private fun words(
        text: String,
        e: LyricsEntry,
        start: Float,
        end: Float,
        base: Long,
        fixed: Boolean = false,
    ): List<VideoWord> {
        val timed = e.words
        // Fixed words: each keeps its sung time when the line still has as many words.
        if (fixed && !timed.isNullOrEmpty()) {
            val spans = Regex("\\S+").findAll(text).map { it.range }.toList()
            val sung = timed.filter { it.text.isNotBlank() }
            if (spans.size == sung.size) {
                return spans.zip(sung).map { (r, w) ->
                    val ws = ((w.startTime * 1000).toLong() - base) / 1000f
                    val we = ((w.endTime * 1000).toLong() - base) / 1000f
                    VideoWord(r.first, r.last + 1, ws, maxOf(we, ws + .05f))
                }
            }
        }
        if (!timed.isNullOrEmpty() && !fixed) {
            var cursor = 0
            val out = ArrayList<VideoWord>()
            for (w in timed) {
                val word = w.text.trim()
                if (word.isEmpty()) continue
                val at = text.indexOf(word, cursor)
                if (at < 0) {
                    out.clear()
                    break
                }
                val ws = ((w.startTime * 1000).toLong() - base) / 1000f
                val we = ((w.endTime * 1000).toLong() - base) / 1000f
                out += VideoWord(at, at + word.length, ws, maxOf(we, ws + .05f))
                cursor = at + word.length
            }
            if (out.isNotEmpty()) return out
        }
        // No word timings: the line's time spread over its words by length, sung in 85 % of it.
        val spans = Regex("\\S+").findAll(text).map { it.range }.toList()
        val total = spans.sumOf { it.last - it.first + 2 }.coerceAtLeast(1)
        val sung = ((end - start) * .85f).coerceIn(.4f, 6f)
        var acc = 0
        return spans.map { r ->
            val a = start + sung * acc / total
            acc += r.last - r.first + 2
            VideoWord(r.first, r.last + 1, a, start + sung * acc / total)
        }
    }

    private companion object {
        @Volatile var last: Pair<String, ShortArray>? = null

        @Volatile var beatCache: Pair<String, List<Beat>>? = null
    }
}
