/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped.share

import com.blazify.music.BuildConfig
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Mutex
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.RectF
import androidx.core.graphics.createBitmap
import androidx.media3.common.util.UnstableApi
import androidx.palette.graphics.Palette
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import com.blazify.music.R
import com.blazify.music.db.DatabaseDao
import com.blazify.music.db.entities.LyricsEntity
import com.blazify.music.lyrics.LyricsEntry
import com.blazify.music.lyrics.LyricsHelper
import com.blazify.music.lyrics.LyricsUtils
import com.blazify.music.models.toMediaMetadata
import com.blazify.music.playback.DownloadUtil
import com.blazify.music.ui.screens.wrapped.WrappedState
import com.blazify.music.ui.utils.resize
import com.blazify.music.utils.loadedBitmap
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.io.File

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface YearVideoEntryPoint {
    fun databaseDao(): DatabaseDao

    fun lyricsHelper(): LyricsHelper

    fun downloadUtil(): DownloadUtil
}

/**
 * Gathers what the video needs from the Wrapped data (covers, artist photos, colours, the chorus
 * of each song from its synced lyrics) and makes the file.
 */
@UnstableApi
internal class YearVideoMaker(
    context: Context,
) {
    private val context = context.applicationContext
    private val ep = EntryPointAccessors.fromApplication(this.context, YearVideoEntryPoint::class.java)
    private val dir = File(this.context.cacheDir, "yearvideo")
    val fonts by lazy { VideoFonts(this.context) }

    enum class Phase { FETCHING, DRAWING }

    /** Null when there are fewer than five songs to show. */
    suspend fun load(
        state: WrappedState,
        year: Int,
    ): YearVideoData? =
        withContext(Dispatchers.IO) {
            val top = state.topSongs.take(5)
            if (top.size < 5) return@withContext null
            val songs =
                coroutineScope {
                    top.mapIndexed { i, s ->
                        async {
                            // The video counts down: index 0 is #5.
                            val k = 4 - i
                            val song = ep.databaseDao().getSongById(s.id)
                            val durationMs = ((song?.song?.duration ?: -1).coerceAtLeast(0) * 1000L)
                            val cover = image(s.thumbnailUrl.resize(800, 800), 800) ?: placeholderCover()
                            val photoUrl = s.artists.firstOrNull()?.thumbnailUrl
                            val photo = image(photoUrl?.resize(500, 500), 500)
                            val color = Palette.from(cover).maximumColorCount(16).generate().let { p ->
                                p.getVibrantColor(p.getDominantColor(0xffffa726.toInt()))
                            }
                            val entries = lyrics(s.id, song)
                            val chorus = entries?.let { pickChorus(it, durationMs) }
                            val chorusMs = chorus?.let { entries[it].time } ?: (if (durationMs > 0) (durationMs * .4).toLong() else 45_000L)
                            val lines = if (chorus != null) linesFrom(entries, chorus, k) else emptyList()
                            k to VideoSong(
                                id = s.id,
                                rank = "0${i + 1}",
                                title = s.title,
                                artist = s.artistName ?: s.artists.joinToString { it.name },
                                cover = cover,
                                photo = photo,
                                color = color,
                                plays = s.songCountListened,
                                lines = lines,
                                chorusMs = chorusMs,
                                durationMs = durationMs,
                            )
                        }
                    }.awaitAll().sortedBy { it.first }.map { it.second }
                }
            val name = state.accountInfo?.name?.trim()?.split(" ")?.firstOrNull()?.takeIf { it.isNotBlank() }
            val minutes = state.totalMinutes
            val r = context.resources
            val strings =
                VideoStrings(
                    introYour = r.getString(R.string.yv_your_year, year),
                    introInMusic = r.getString(R.string.yv_in_music),
                    minutesLabel = r.getString(R.string.yv_minutes_label),
                    days =
                        when {
                            minutes >= 1440 -> (minutes / 1440).toInt().let { r.getQuantityString(R.plurals.yv_days, it, it) }
                            minutes >= 60 -> (minutes / 60).toInt().let { r.getQuantityString(R.plurals.yv_hours, it, it) }
                            else -> ""
                        },
                    songsPlayed = r.getString(R.string.yv_songs_played),
                    artists = r.getString(R.string.yv_artists),
                    topSong = r.getString(R.string.yv_top_song),
                    plays = { r.getQuantityString(R.plurals.yv_plays, it, it) },
                    playsShort = { r.getQuantityString(R.plurals.yv_plays_short, it, it) },
                    artistOfYear = r.getString(R.string.yv_artist_of_year),
                    artistOfYearLine = { r.getString(R.string.yv_artist_of_year_line, it) },
                    title = if (name != null) r.getString(R.string.yv_name_year, name, year) else r.getString(R.string.yv_your_year, year),
                    folio = r.getString(R.string.yv_folio),
                    numbers = r.getString(R.string.yv_numbers),
                    contents = r.getString(R.string.yv_contents),
                    number = { r.getString(R.string.yv_number, it) },
                    inThisIssue = r.getString(R.string.yv_in_this_issue),
                    issueFor = r.getString(R.string.yv_issue_for),
                    noLyrics = { r.getQuantityString(R.plurals.yv_no_lyrics, it, it) },
                    recap = r.getString(R.string.yv_recap, fmt(minutes), fmt(state.uniqueSongCount.toLong()), fmt(state.uniqueArtistCount.toLong())),
                )
            YearVideoData(
                year = year,
                minutes = minutes,
                songsPlayed = state.uniqueSongCount,
                artistCount = state.uniqueArtistCount,
                topArtist = state.topArtists.firstOrNull()?.artist?.name,
                songs = songs,
                strings = strings,
                logo = BitmapFactory.decodeResource(r, R.drawable.blaze_logo),
                logoWhite = BitmapFactory.decodeResource(r, R.drawable.blaze_logo_white),
            )
        }

    fun scene(
        data: YearVideoData,
        theme: YearVideoTheme,
    ): YearScene = sceneFor(theme, data, fonts)

    /**
     * Makes the MP4, or hands back the one already made from the same year, songs, words and
     * look. Returns the file and how many songs had to stay silent.
     */
    suspend fun make(
        data: YearVideoData,
        theme: YearVideoTheme,
        progress: (Phase, Float) -> Unit,
        preview: (Bitmap) -> Unit = {},
    ): Pair<File, Int> =
        // One video at a time: the phone has one video encoder to share, and a render that was
        // just cancelled finishes letting go of it before the next one starts.
        encoding.withLock {
            ready(data, theme)?.let { return@withLock it }
            dir.mkdirs()
            val (pcm, silent) = soundtrack(data) { progress(Phase.FETCHING, it) }
            if (silent >= TOO_MANY_SILENT) error("Too many songs could not be fetched")
            val out = file(data, theme)
            val part = File(dir, out.name + ".part")
            withContext(Dispatchers.Default) {
                YearVideoEncoder(part).encode(
                    newScene = { scene(data, theme) },
                    pcm = pcm,
                    workers = workers(),
                    height = height,
                    progress = { progress(Phase.DRAWING, it) },
                    onFrame = preview,
                )
            }
            // Only a finished video gets its name and its key, so a cut-off one is never reused.
            if (!part.renameTo(out)) error("Could not keep the video")
            keyFile(out).writeText("${key(data, theme)}\n$silent")
            out to silent
        }

    /** The video of [theme] for this data if it is already made, else null. */
    fun ready(
        data: YearVideoData,
        theme: YearVideoTheme,
    ): Pair<File, Int>? {
        val out = file(data, theme)
        val lines = runCatching { keyFile(out).readLines() }.getOrNull() ?: return null
        if (!out.exists() || out.length() == 0L || lines.firstOrNull() != key(data, theme)) return null
        return out to (lines.getOrNull(1)?.toIntOrNull() ?: 0)
    }

    private fun file(
        data: YearVideoData,
        theme: YearVideoTheme,
    ) = File(dir, "Blazify-${data.year}-${theme.name.lowercase()}.mp4")

    private fun keyFile(out: File) = File(dir, out.name + ".key")

    /** Everything a video shows: when any of it changes, the old video no longer fits. */
    private fun key(
        data: YearVideoData,
        theme: YearVideoTheme,
    ): String {
        val text =
            buildString {
                // The 2 is the file's own version: raised when the way a video is made changes.
                append(2).append('|').append(theme).append('|').append(height).append('|').append(data.year).append('|').append(data.minutes).append('|')
                append(data.songsPlayed).append('|').append(data.artistCount).append('|').append(data.topArtist).append('|')
                append(BuildConfig.VERSION_CODE).append('|').append(java.util.Locale.getDefault().toLanguageTag()).append('|')
                append(data.strings.recap).append('|')
                data.songs.forEach { sg ->
                    append(sg.id).append(',').append(sg.title).append(',').append(sg.artist).append(',').append(sg.plays).append(',')
                    append(sg.chorusMs).append(',').append(sg.photo != null).append(',').append(sg.cover.width).append(',')
                    sg.lines.forEach { l -> append(l.text).append('@').append(l.start).append(';') }
                    append('|')
                }
            }
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    /** The five choruses, fetched and mixed once and shared by every look made after. */
    private suspend fun soundtrack(
        data: YearVideoData,
        progress: (Float) -> Unit,
    ): Pair<ShortArray, Int> {
        val songs = data.songs.joinToString { "${it.id}@${it.chorusMs}" }
        mixed?.takeIf { it.first == songs }?.let {
            progress(1f)
            return it.second to it.third
        }
        val (pcm, silent) = YearVideoAudio(ep.downloadUtil().songReader(), File(dir, "audio")).build(data.songs, progress)
        // A mix that failed is not kept, so Try again after reconnecting fetches the songs anew.
        if (silent < TOO_MANY_SILENT) mixed = Triple(songs, pcm, silent)
        return pcm to silent
    }

    private val height: Int get() = VideoDevice.height(context)

    private fun workers(): Int = VideoDevice.workers(context)

    /** Drops the fetched songs and the mixed soundtrack; the finished videos stay until the cache is cleared. */
    fun cleanUp() {
        mixed = null
        YearVideoEncoder.forgetAudio()
        File(dir, "audio").deleteRecursively()
    }

    internal companion object {
        /** One video at a time, year or lyric: the phone has one encoder to share. */
        val encoding = Mutex()

        @Volatile private var mixed: Triple<String, ShortArray, Int>? = null

        /** This many silent songs and the video is not made. */
        private const val TOO_MANY_SILENT = 3
    }

    private suspend fun image(
        url: String?,
        size: Int,
    ): Bitmap? {
        if (url.isNullOrBlank()) return null
        val req = ImageRequest.Builder(context).data(url).size(size).allowHardware(false).build()
        val b = runCatching { context.imageLoader.execute(req).loadedBitmap() }.getOrNull() ?: return null
        return if (b.config == Bitmap.Config.HARDWARE) b.copy(Bitmap.Config.ARGB_8888, false) else b
    }

    private fun placeholderCover(): Bitmap {
        val b = createBitmap(800, 800)
        val c = Canvas(b)
        c.drawColor(0xff2a1a0c.toInt())
        BitmapFactory.decodeResource(context.resources, R.drawable.blaze_logo)?.let { c.drawBitmap(it, null, RectF(250f, 250f, 550f, 550f), null) }
        return b
    }

    /** Synced lyrics: the ones already saved for the song, else a fresh look-up (8 s at most). */
    /**
     * Where a song's chorus starts, in ms: the line sung most often, from its synced lyrics, or 40 %
     * of the way in when it has none. Wrapped's soundtrack starts each song here.
     */
    suspend fun chorusMs(id: String): Long =
        withContext(Dispatchers.IO) {
            val song = runCatching { ep.databaseDao().getSongById(id) }.getOrNull()
            val durationMs = ((song?.song?.duration ?: -1).coerceAtLeast(0) * 1000L)
            val entries = lyrics(id, song)
            val chorus = entries?.let { pickChorus(it, durationMs) }
            chorus?.let { entries[it].time } ?: (if (durationMs > 0) (durationMs * .4).toLong() else 45_000L)
        }

    private suspend fun lyrics(
        id: String,
        song: com.blazify.music.db.entities.Song?,
    ): List<LyricsEntry>? {
        var text = runCatching { ep.databaseDao().lyrics(id).first()?.lyrics }.getOrNull()
        if ((text.isNullOrBlank() || text == LyricsEntity.LYRICS_NOT_FOUND) && song != null) {
            text = withTimeoutOrNull(8_000) { runCatching { ep.lyricsHelper().getLyrics(song.toMediaMetadata()).lyrics }.getOrNull() }
        }
        if (text.isNullOrBlank() || text == LyricsEntity.LYRICS_NOT_FOUND) return null
        val entries = runCatching { LyricsUtils.parseLyrics(text) }.getOrNull() ?: return null
        // Plain lyrics parse to lines without times; those cannot be put on the beat.
        return entries.takeIf { list -> list.count { it.time > 0 } >= 4 }
    }

    private fun usable(e: LyricsEntry) = e.text.any { it.isLetterOrDigit() }

    private fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() || it == ' ' }.replace(Regex("\\s+"), " ").trim()

    /**
     * The chorus: the line sung most often in the body of the song (20–85 % in), first heard
     * there. Without a repeated line, the line closest to 35 % of the way in.
     */
    internal fun pickChorus(
        entries: List<LyricsEntry>,
        durationMs: Long,
    ): Int? {
        val idx = entries.indices.filter { usable(entries[it]) }
        if (idx.size < 4) return null
        val dur = if (durationMs > 0) durationMs else entries[idx.last()].time + 10_000
        val lo = (dur * .2).toLong()
        val hi = (dur * .85).toLong()
        val groups = idx.groupBy { norm(entries[it].text) }.filter { it.key.length >= 6 && it.value.size >= 2 }
        val best =
            groups.values
                .mapNotNull { g -> g.firstOrNull { entries[it].time in lo..hi }?.let { first -> first to g.size } }
                .maxWithOrNull(compareBy<Pair<Int, Int>> { it.second }.thenBy { -entries[it.first].time })
        if (best != null) return best.first
        return idx.filter { entries[it].time in lo..hi }.minByOrNull { kotlin.math.abs(entries[it].time - dur * .35) }
    }

    /** The lines heard during the song's scene, on the video's clock, with each word's timing. */
    private fun linesFrom(
        entries: List<LyricsEntry>,
        chorus: Int,
        k: Int,
    ): List<VideoLine> {
        val sceneLen = Timeline.songEnd(k) - Timeline.SONG[k]
        val base = entries[chorus].time
        val picked = (chorus until entries.size).filter { usable(entries[it]) && (entries[it].time - base) / 1000f < sceneLen - .6f }.take(3)
        return picked.mapIndexed { n, i ->
            val e = entries[i]
            val start = Timeline.SONG[k] + (e.time - base) / 1000f
            val nextTime = entries.getOrNull(i + 1)?.time
            val end = minOf(if (nextTime != null) Timeline.SONG[k] + (nextTime - base) / 1000f else start + 3f, Timeline.songEnd(k))
            val text = e.text.trim()
            VideoLine(text, start, end, words(text, e, start, end, base, k))
        }.let { lines -> if (lines.isEmpty()) emptyList() else lines }
    }

    private fun words(
        text: String,
        e: LyricsEntry,
        start: Float,
        end: Float,
        base: Long,
        k: Int,
    ): List<VideoWord> {
        val timed = e.words
        if (!timed.isNullOrEmpty()) {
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
                val ws = Timeline.SONG[k] + ((w.startTime * 1000).toLong() - base) / 1000f
                val we = Timeline.SONG[k] + ((w.endTime * 1000).toLong() - base) / 1000f
                out += VideoWord(at, at + word.length, ws, maxOf(we, ws + .05f))
                cursor = at + word.length
            }
            if (out.isNotEmpty()) return out
        }
        // No word timings: spread the line's time over its words by length.
        val spans = Regex("\\S+").findAll(text).map { it.range }.toList()
        val total = spans.sumOf { it.last - it.first + 2 }.coerceAtLeast(1)
        val len = (end - start).coerceAtLeast(.4f)
        var acc = 0
        return spans.map { r ->
            val a = start + len * acc / total
            acc += r.last - r.first + 2
            VideoWord(r.first, r.last + 1, a, start + len * acc / total)
        }
    }
}

/** What this phone can make: shared by the year video and the lyric video. */
internal object VideoDevice {
    /**
     * How tall the video is, from the phone's hardware alone (never battery saver or the like, so
     * the same phone always makes the same file): 1080p where Android rates the phone as fast
     * for media, 540p on small phones, 720p otherwise. Status and chat apps shrink a video to
     * about 720p anyway, and every step down draws in roughly half the time.
     */
    fun height(context: Context): Int = cached ?: run {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        val mem = android.app.ActivityManager.MemoryInfo().also { am?.getMemoryInfo(it) }
        val small = am == null || am.isLowRamDevice || mem.totalMem < 3L * 1024 * 1024 * 1024 ||
            Runtime.getRuntime().availableProcessors() <= 4
        val fast = android.os.Build.VERSION.SDK_INT >= 31 &&
            android.os.Build.VERSION.MEDIA_PERFORMANCE_CLASS >= android.os.Build.VERSION_CODES.S
        when {
            small -> 960
            fast -> 1920
            else -> 1280
        }.also { cached = it }
    }

    @Volatile private var cached: Int? = null

    /**
     * How many frames are drawn at once: up to four, leaving two cores for the screen and the
     * encoder; one on a phone Android calls low on memory. The workers share workers + 2 canvases
     * (3.7 MB each at 720p, 8 MB at 1080p).
     */
    fun workers(context: Context): Int {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        if (am == null || am.isLowRamDevice) return 1
        val byCores = (Runtime.getRuntime().availableProcessors() - 2).coerceIn(1, 4)
        val byMemory = if (am.memoryClass >= 192) 4 else 2
        return minOf(byCores, byMemory)
    }
}
