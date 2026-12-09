/**
 * Blazify Project (C) 2026
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped

import android.content.Context
import android.net.ConnectivityManager
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.blazify.music.constants.AudioQuality
import com.blazify.music.ui.screens.wrapped.share.YearVideoMaker
import com.blazify.music.utils.YTPlayerUtils
import com.blazify.music.utils.dataStore
import com.blazify.music.utils.get
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Wrapped's soundtrack: the year's top songs, each from just before its chorus, flowing into one
 * another with no gap.
 *
 * Every song is looked up as soon as Wrapped knows them (two at a time, the first pages first), and
 * the song the next page will want waits on a second player, already buffered at its chorus. A
 * swipe then fades from one player to the other at once instead of cutting to silence while the
 * stream is fetched. A page that is lingered on moves on to the next top song after [CLIP_MS], so
 * the music never stops or loops one bit.
 *
 * All player calls happen on the main thread; lookups run on IO.
 */
class WrappedAudioService(
    context: Context,
) {
    private val context = context.applicationContext
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val connectivityManager = this.context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val chorusFinder by lazy { YearVideoMaker(this.context) }

    private class Clip(
        val uri: android.net.Uri,
        val startMs: Long,
    )

    private var order: List<String> = emptyList()

    private var active: ExoPlayer? = null
    private var standby: ExoPlayer? = null
    private var activeId: String? = null
    private var standbyId: String? = null
    private var activeClipEnd = Long.MAX_VALUE

    private var switchJob: Job? = null
    private var preloadJob: Job? = null
    private var fadeJob: Job? = null
    private var watchJob: Job? = null
    private var paused = false

    private val _isMuted = MutableStateFlow(false)
    val isMuted = _isMuted.asStateFlow()
    private val master get() = if (_isMuted.value) 0f else 1f

    // Each player's beat meter, and how much of what is heard comes from it (the fade's share,
    // not the mute: the pages keep moving with the music when the sound is off).
    private val meters = HashMap<ExoPlayer, BeatMeter>()
    private val weights = HashMap<ExoPlayer, Float>()

    private val _currentId = MutableStateFlow<String?>(null)

    /** The song being heard, for the pages' colours. */
    val currentId = _currentId.asStateFlow()

    /** The kick drum of what is heard, 0 to 1, for the pages to move with. Main thread. */
    fun pulse(): Float = meters.entries.sumOf { (p, m) -> (m.pulse() * (weights[p] ?: 0f)).toDouble() }.toFloat()

    /** How loud what is heard is, 0 to 1. Main thread. */
    fun level(): Float = meters.entries.sumOf { (p, m) -> (m.level() * (weights[p] ?: 0f)).toDouble() }.toFloat()

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun newPlayer(): ExoPlayer {
        var meter: BeatMeter? = null
        val renderers =
            object : androidx.media3.exoplayer.DefaultRenderersFactory(context) {
                override fun buildAudioSink(
                    context: Context,
                    enableFloatOutput: Boolean,
                    enableAudioTrackPlaybackParams: Boolean,
                ): androidx.media3.exoplayer.audio.AudioSink? =
                    super.buildAudioSink(context, enableFloatOutput, enableAudioTrackPlaybackParams)?.let { sink ->
                        BeatMeter(sink).also { meter = it }
                    }
            }
        return ExoPlayer.Builder(context, renderers).build().apply {
            meter?.let { meters[this] = it }
            weights[this] = 0f
            addListener(
                object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) {
                        Timber.tag(TAG).w(error, "Clip failed")
                        if (this@apply === active) advance()
                        if (this@apply === standby) standbyId = null
                    }

                    override fun onPlaybackStateChanged(state: Int) {
                        if (state == Player.STATE_ENDED && this@apply === active) advance()
                    }
                },
            )
        }
    }

    /**
     * The songs Wrapped will play, pages first, then the rest of the year's top songs that fill in
     * while a page is lingered on. Their streams and chorus points are found in this order.
     */
    fun prime(ids: List<String>) {
        order = ids.distinct()
        order.forEach { clip(it) }
    }

    /**
     * Looks up only the first songs, with no player and no audio: Home calls this while its card
     * shows, so opening Wrapped starts the music at once.
     */
    fun warm(ids: List<String>) {
        ids.distinct().forEach { clip(it) }
    }

    // Shared by every instance (Home's warm-up and the screen's own), kept for an hour, which is
    // well inside a stream address's life; a lookup that failed is tried again next time.
    private fun clip(id: String): Deferred<Clip?> =
        synchronized(cache) {
            val now = System.currentTimeMillis()
            cache[id]
                ?.takeIf { (at, job) -> now - at < CACHE_MS && !(job.isCompleted && job.getCompletedOrNull() == null) }
                ?.second
                ?: lookupScope.async { lookups.withPermit { resolve(id) } }.also { cache[id] = now to it }
        }

    private fun known(id: String): Deferred<Clip?>? = synchronized(cache) { cache[id]?.second }

    private suspend fun resolve(id: String): Clip? =
        runCatching {
            val quality =
                context.dataStore.get(com.blazify.music.constants.AudioQualityKey).let { value ->
                    if (value == "VERY_HIGH") AudioQuality.HIGH else AudioQuality.entries.find { it.name == value } ?: AudioQuality.AUTO
                }
            val url =
                YTPlayerUtils
                    .playerResponseForPlayback(videoId = id, audioQuality = quality, connectivityManager = connectivityManager)
                    .getOrNull()
                    ?.streamUrl
                    ?.takeIf { it.isNotBlank() } ?: return@runCatching null
            // Start a breath before the chorus line, so the fade-in has finished as it is sung.
            val chorus = withTimeoutOrNull(6_000) { chorusFinder.chorusMs(id) } ?: 45_000L
            Clip(url.toUri(), (chorus - LEAD_IN_MS).coerceAtLeast(0))
        }.onFailure { Timber.tag(TAG).w(it, "Could not look up $id") }.getOrNull()

    /** Plays the song a page asked for, fading over from whatever is playing. Null keeps the music going. */
    fun playTrack(songId: String?) {
        if (songId == null) {
            if (activeId == null) order.firstOrNull()?.let { switchTo(it) }
            return
        }
        if (songId == activeId && switchJob?.isActive != true) {
            if (!paused) active?.play()
            return
        }
        switchTo(songId)
    }

    /** Gets the next page's song ready on the spare player, so swiping to it is instant. */
    fun preload(songId: String?) {
        if (songId == null || songId == activeId || songId == standbyId) return
        if (switchJob?.isActive == true || fadeJob?.isActive == true) return
        preloadJob?.cancel()
        preloadJob = scope.launch { load(songId, interrupt = false) }
    }

    /**
     * Puts [id] on the spare player at its chorus. A switch may [interrupt] a fade that is still
     * using the spare player; a preload that finishes late never does, it just waits for next time.
     */
    private suspend fun load(
        id: String,
        interrupt: Boolean = true,
    ): Boolean {
        val clip = clip(id).await() ?: return false
        // Something else may have used the spare player while the lookup ran.
        if (standbyId == id) return true
        if (!interrupt && (fadeJob?.isActive == true || switchJob?.isActive == true)) return false
        // The spare player is still fading the last song out: finish that fade now.
        if (fadeJob?.isActive == true) {
            fadeJob?.cancel()
            standby?.pause()
            standby?.let { weights[it] = 0f }
            active?.volume = master
            active?.let { weights[it] = 1f }
        }
        val player = standby ?: newPlayer().also { standby = it }
        player.volume = 0f
        player.setMediaItem(MediaItem.Builder().setUri(clip.uri).setMediaId(id).build(), clip.startMs)
        player.prepare()
        standbyId = id
        return true
    }

    private fun switchTo(id: String) {
        preloadJob?.cancel()
        switchJob?.cancel()
        switchJob =
            scope.launch {
                if (!load(id)) {
                    // No stream for this song: keep the music going with the next one instead of silence.
                    if (activeId == null || active?.isPlaying != true) next(id)?.let { if (it != id) switchTo(it) }
                    return@launch
                }
                val clip = clip(id).await() ?: return@launch
                crossfade(clip)
            }
    }

    private fun crossfade(clip: Clip) {
        val incoming = standby ?: return
        val outgoing = active
        active = incoming
        activeId = standbyId
        _currentId.value = activeId
        activeClipEnd = clip.startMs + CLIP_MS
        standby = outgoing
        standbyId = null
        incoming.volume = 0f
        if (!paused) incoming.play()
        fadeJob?.cancel()
        fadeJob =
            scope.launch {
                val steps = FADE_MS / STEP_MS
                for (i in 1..steps) {
                    val t = i / steps.toFloat()
                    // Equal power, so the middle of the fade is not a dip in loudness.
                    val rise = sin(t * PI / 2).toFloat()
                    val fall = cos(t * PI / 2).toFloat()
                    incoming.volume = rise * master
                    weights[incoming] = rise
                    outgoing?.let {
                        it.volume = fall * master
                        weights[it] = fall
                    }
                    delay(STEP_MS.toLong())
                }
                incoming.volume = master
                weights[incoming] = 1f
                outgoing?.pause()
                outgoing?.volume = 0f
                outgoing?.let { weights[it] = 0f }
                // Only now is the spare player free for the song after this one.
                preloadNext()
            }
        watch()
    }

    /** Moves on to the next top song when the current one has played its share or ended. */
    private fun watch() {
        watchJob?.cancel()
        watchJob =
            scope.launch {
                while (isActive) {
                    delay(500)
                    val player = active ?: continue
                    if (player.isPlaying && player.currentPosition >= activeClipEnd) {
                        advance()
                        return@launch
                    }
                }
            }
    }

    private fun advance() {
        val current = activeId ?: return
        val following = next(current) ?: return
        if (following == current) return
        switchTo(following)
    }

    /** The next song in the soundtrack after [id], wrapping round; the page's own song is left out. */
    private fun next(id: String): String? {
        if (order.isEmpty()) return null
        val at = order.indexOf(id)
        for (step in 1..order.size) {
            val candidate = order[(at + step).mod(order.size)]
            if (candidate != id && known(candidate)?.let { it.isCompleted && it.getCompletedOrNull() == null } != true) return candidate
        }
        return null
    }

    private fun preloadNext() {
        val current = activeId ?: return
        next(current)?.let { preload(it) }
    }

    fun toggleMute() {
        _isMuted.value = !_isMuted.value
        if (fadeJob?.isActive != true) active?.volume = master
    }

    fun pause() {
        paused = true
        active?.pause()
        standby?.pause()
    }

    fun resume() {
        paused = false
        active?.let {
            it.volume = master
            it.play()
        }
    }

    fun release() {
        scope.cancel()
        active?.release()
        standby?.release()
        meters.clear()
        weights.clear()
        active = null
        standby = null
        Timber.tag(TAG).d("Players released.")
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun <T> Deferred<T>.getCompletedOrNull(): T? = runCatching { getCompleted() }.getOrNull()

    private companion object {
        val cache = HashMap<String, Pair<Long, Deferred<Clip?>>>()
        val lookupScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val lookups = Semaphore(2)
        const val CACHE_MS = 60 * 60_000L
        const val TAG = "WrappedAudio"
        const val CLIP_MS = 30_000L
        const val LEAD_IN_MS = 1_500L
        const val FADE_MS = 1_400
        const val STEP_MS = 35
    }
}
