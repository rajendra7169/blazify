/**
 * Blazify Project (C) 2026
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.utils

import android.net.ConnectivityManager
import android.net.Uri
import androidx.media3.common.PlaybackException
import com.blazify.innertube.NewPipeExtractor
import com.blazify.innertube.YouTube
import com.blazify.innertube.models.YouTubeClient
import com.blazify.innertube.models.YouTubeClient.Companion.ANDROID_VR_NO_AUTH
import com.blazify.innertube.models.YouTubeClient.Companion.IOS
import com.blazify.innertube.models.YouTubeClient.Companion.IOS_PRODUCER
import com.blazify.innertube.models.YouTubeClient.Companion.TVHTML5_SIMPLY
import com.blazify.innertube.models.YouTubeClient.Companion.VISIONOS
import com.blazify.innertube.models.YouTubeClient.Companion.WEB_CREATOR
import com.blazify.innertube.models.YouTubeClient.Companion.WEB_REMIX
import com.blazify.innertube.models.response.PlayerResponse
import com.blazify.music.constants.AudioQuality
import com.blazify.music.utils.YTPlayerUtils.MAIN_CLIENT
import com.blazify.music.utils.YTPlayerUtils.STREAM_FALLBACK_CLIENTS
import com.blazify.music.utils.YTPlayerUtils.validateStatus
import com.blazify.music.utils.cipher.CipherDeobfuscator
import com.blazify.music.utils.cipher.FunctionNameExtractor
import com.blazify.music.utils.cipher.PlayerJsFetcher
import com.blazify.music.utils.potoken.PoTokenGenerator
import com.blazify.music.utils.potoken.PoTokenResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import timber.log.Timber

object YTPlayerUtils {
    private const val logTag = "YTPlayerUtils"
    private const val TAG = "YTPlayerUtils"

    /**
     * One connection pool for the stream test and the player.
     *
     * The test opens a connection to the server that holds the song, and a moment later the
     * player asked the same server for the same file over a connection of its own — a second
     * set of handshakes between the tap and the first sound. Sharing the pool lets the player
     * take the connection the test left open. A connection is only shared when everything about
     * it matches, which is why both start from this one client, proxy sign-in included.
     */
    private val streamPool = okhttp3.ConnectionPool()

    private val proxySignIn = okhttp3.Authenticator { _, response ->
        YouTube.proxyAuth?.let { auth ->
            response.request.newBuilder().header("Proxy-Authorization", auth).build()
        } ?: response.request
    }

    /** The base for every client that fetches songs: the shared pool, the proxy and its sign-in. */
    fun streamClientBase(): OkHttpClient =
        OkHttpClient.Builder()
            .connectionPool(streamPool)
            .proxy(YouTube.proxy)
            .proxyAuthenticator(proxySignIn)
            .dns(com.blazify.innertube.NetworkRoute.dns)
            .build()

    /**
     * Deliberately impatient.
     *
     * This asks for two bytes to find out whether an address will serve a song
     * at all. With no timeouts set it inherited OkHttp's defaults and a client
     * that was never going to work took sixteen seconds to say so — measured on
     * a real phone, on every single track, because the first client tried needs
     * a cipher the app cannot currently extract and is refused every time.
     * Four seconds is longer than a working address has ever needed.
     */
    private val httpClient = streamClientBase().newBuilder()
        .connectTimeout(4, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(4, java.util.concurrent.TimeUnit.SECONDS)
        .callTimeout(6, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    // The 360p file's first read from the middle often takes YouTube several seconds (then 30 ms
    // on a repeat), so its test is given longer: at 4 s it failed seven times in thirteen.
    private val slowTestClient = httpClient.newBuilder()
        .readTimeout(12, java.util.concurrent.TimeUnit.SECONDS)
        .callTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    private val poTokenGenerator = PoTokenGenerator()

    /**
     * Whether a song has already asked for a token.
     *
     * The warm-up exists to pay the generator's cold cost before a song needs
     * it. Once a song has asked, that cost is already being paid on the path
     * that matters, and starting a second run for a throwaway video only takes
     * the processor away from it — which on a slow phone is the difference
     * between four seconds and eight.
     */
    @Volatile
    private var poTokenAskedForSong = false

    /**
     * When the main client last refused a stream.
     *
     * Kept in memory only. It is a hint to save a doomed round trip, not a
     * decision worth remembering across restarts: YouTube changes its player
     * often, and a client refusing us this afternoon may well work tomorrow.
     */
    @Volatile
    private var mainClientRefusedAt: Long = 0

    private const val MAIN_CLIENT_REST_MS = 5 * 60 * 1000L

    /**
     * Until when the main client's streams are played without testing them first.
     *
     * Testing an address costs a request of its own before the player makes the same request
     * again, and on a phone that is half a second to a second added to every new song — most of
     * the difference between tapping a song here and in apps that just play it. Once the main
     * client has passed a test its addresses keep working, so the test is only repeated when the
     * trust runs out or a stream is refused ([distrustMainClient]), which puts the check back for
     * the retry and lets a broken client fall through to the others as before.
     */
    @Volatile
    private var mainClientTrustedUntil: Long = 0

    private const val MAIN_CLIENT_TRUST_MS = 10 * 60 * 1000L

    /**
     * Where the trust is written down. Without it the first song after every launch paid for the
     * test again — the song people wait on most, since everything else is still starting too.
     */
    @Volatile
    private var streamHealth: android.content.SharedPreferences? = null

    private const val TRUSTED_UNTIL_KEY = "main_client_trusted_until"

    /**
     * The other client that last played a song, kept for a few hours and across restarts.
     *
     * When the main client is refused, every song used to walk the same list again — clients
     * that ask to prove we are not a bot, one that is no longer supported — before reaching the
     * one that works, a second or more each, every time. The one that worked is asked first now.
     * Kept as name and version, since two clients can share a name.
     */
    @Volatile
    private var preferredFallback: String? = null

    @Volatile
    private var preferredFallbackAt: Long = 0

    private const val PREFERRED_FALLBACK_KEY = "preferred_fallback"
    private const val PREFERRED_FALLBACK_AT_KEY = "preferred_fallback_at"
    private const val PREFERRED_FALLBACK_MS = 6 * 60 * 60 * 1000L

    private fun clientKey(client: YouTubeClient) = "${client.clientName}/${client.clientVersion}"

    private fun notePreferredFallback(client: YouTubeClient) {
        // The last resort stays last: a song it saved must not make it the first one asked.
        if (client.progressiveOnly) return
        val key = clientKey(client)
        val now = System.currentTimeMillis()
        if (key == preferredFallback && now - preferredFallbackAt < PREFERRED_FALLBACK_MS / 2) return
        preferredFallback = key
        preferredFallbackAt = now
        streamHealth?.edit()?.putString(PREFERRED_FALLBACK_KEY, key)?.putLong(PREFERRED_FALLBACK_AT_KEY, now)?.apply()
        Timber.tag(TAG).i("${client.clientName} ${client.clientVersion} played a song: it is asked first among the other clients for now")
    }

    /** The place in [STREAM_FALLBACK_CLIENTS] of the client that last worked, if still recent. */
    private fun preferredFallbackIndex(): Int? {
        val key = preferredFallback ?: return null
        if (System.currentTimeMillis() - preferredFallbackAt > PREFERRED_FALLBACK_MS) return null
        return STREAM_FALLBACK_CLIENTS.indexOfFirst { clientKey(it) == key }.takeIf { it >= 0 }
    }

    fun initialize(context: android.content.Context) {
        val prefs = context.getSharedPreferences("stream_health", android.content.Context.MODE_PRIVATE)
        streamHealth = prefs
        mainClientTrustedUntil = prefs.getLong(TRUSTED_UNTIL_KEY, 0L)
        preferredFallback = prefs.getString(PREFERRED_FALLBACK_KEY, null)
        preferredFallbackAt = prefs.getLong(PREFERRED_FALLBACK_AT_KEY, 0L)
    }

    private fun mainClientTrusted() = System.currentTimeMillis() < mainClientTrustedUntil

    private fun setMainClientTrustedUntil(until: Long) {
        mainClientTrustedUntil = until
        streamHealth?.edit()?.putLong(TRUSTED_UNTIL_KEY, until)?.apply()
    }

    private fun trustMainClient() {
        setMainClientTrustedUntil(System.currentTimeMillis() + MAIN_CLIENT_TRUST_MS)
    }

    /**
     * The error for a song YouTube itself refuses to play — removed, blocked in this country,
     * private. Every client has already been asked by the time it is raised, so trying again
     * only repeats the same answers; the player moves on instead.
     */
    const val ERROR_CODE_SONG_UNAVAILABLE = PlaybackException.CUSTOM_ERROR_CODE_BASE + 1

    /** Songs refused that way, and when, so the next request for one is answered at once. */
    private val unavailableSongs = java.util.concurrent.ConcurrentHashMap<String, Long>()

    private const val UNAVAILABLE_MEMORY_MS = 10 * 60 * 1000L

    fun isSongUnavailable(error: Throwable?): Boolean {
        var cause = error
        repeat(6) {
            if (cause is PlaybackException &&
                (cause as PlaybackException).errorCode == ERROR_CODE_SONG_UNAVAILABLE
            ) {
                return true
            }
            cause = cause?.cause ?: return false
        }
        return false
    }

    /** A stream was refused: test the main client's addresses again before playing them. */
    fun distrustMainClient() {
        if (mainClientTrustedUntil != 0L) {
            setMainClientTrustedUntil(0L)
            Timber.tag(logTag).d("Main client no longer trusted — its streams will be tested again")
        }
    }

    private fun noteMainClientRefused() {
        mainClientRefusedAt = System.currentTimeMillis()
        setMainClientTrustedUntil(0L)
        Timber.tag(logTag).d("Main client refused a stream — resting it for five minutes")
    }

    /** The name of the client whose streams [noteMainClientCutOff] is about. */
    val mainClientName: String get() = MAIN_CLIENT.clientName

    /**
     * Until when the main client is left out because one of its streams was refused part way
     * through a song.
     *
     * That is the token failing rather than a link growing old: the same thing happens to the
     * next song, and the one after. Five minutes' rest put the listener back on it for the
     * first song after, to stop thirty seconds in again, so it rests for half an hour.
     */
    @Volatile
    private var mainClientCutOffUntil: Long = 0

    private const val MAIN_CLIENT_CUT_OFF_MS = 30 * 60 * 1000L

    /** A stream from the main client was refused while it played: use the others for a while. */
    fun noteMainClientCutOff() {
        mainClientCutOffUntil = System.currentTimeMillis() + MAIN_CLIENT_CUT_OFF_MS
        setMainClientTrustedUntil(0L)
        Timber.tag(TAG).w("${MAIN_CLIENT.clientName} stream refused while playing: using the other clients for half an hour")
    }

    /**
     * When working out the signature last failed.
     *
     * The same answer for every song: YouTube's player changed shape and the
     * app cannot read it, which it discovers again from scratch each time at a
     * cost of two and a half seconds. NewPipe's own deobfuscation is what
     * actually produces the address, so once this has failed it is left alone
     * and that route is taken directly.
     */
    @Volatile
    private var cipherFailedAt: Long = 0

    private fun noteCipherFailed() {
        cipherFailedAt = System.currentTimeMillis()
    }

    private fun cipherResting(): Boolean =
        cipherFailedAt > 0 &&
            System.currentTimeMillis() - cipherFailedAt < MAIN_CLIENT_REST_MS

    private fun mainClientRefusing(): Boolean =
        System.currentTimeMillis() < mainClientCutOffUntil ||
            mainClientRefusedAt > 0 &&
            System.currentTimeMillis() - mainClientRefusedAt < MAIN_CLIENT_REST_MS

    // Fire-and-forget scope for the cipher config self-heal triggered when a cipher client fails
    // stream validation during resolution. Only WEB_REMIX skips HEAD validation (so its bad URL
    // 403s on ExoPlayer and hits MusicService's handler); WEB_CREATOR / TVHTML5 / WEB are validated
    // here and never reach ExoPlayer, so without this trigger a WEB_REMIX-disabled user would never
    // self-heal a stale/wrong cipher config. Kept off the resolution coroutine so the (network)
    // refresh never blocks falling through to the next client.
    private val cipherRefreshScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val MAIN_CLIENT: YouTubeClient = WEB_REMIX

    // In order:
    // - VISIONOS: whole songs at full quality with no token and no cipher, signed in or out.
    // - WEB_CREATOR: signed-in only, full quality, and it plays age-restricted songs. Skipped when
    //   signed out.
    // - TVHTML5_SIMPLY: signed out too, full quality, with both browser tokens. Not for explicit
    //   or age-restricted songs.
    // - IOS_PRODUCER: the last resort, a 360p file whose sound is lower quality, for when every
    //   other source has failed. It is never remembered as the preferred source, never cached
    //   in place of the full song and never downloaded.
    // Only sources that played whole songs when tried alone are listed (2026-12-11). Left out:
    // the older TVHTML5 (no usable sound any more); visionOS 1.02 (on a freshly installed app it
    // was refused part of the time: one song in eight stopped after half a minute and songs
    // fetched ahead were turned away); a Samsung TV version (not yet tried with an account).
    //
    // Taken out 2026-12-11 after each was tried alone on fresh songs (Android 17, signed out),
    // as every dead client cost a round trip on each song that reached it:
    // ANDROID_VR (1.43.32, 1.61.48 and no-auth) "Sign in to confirm you're not a bot";
    // TVHTML5_SIMPLY_EMBEDDED_PLAYER "YouTube is no longer supported in this application or
    // device"; WEB "The page needs to be reloaded"; MOBILE answered with no stream address;
    // IOS, IPADOS and ANDROID_CREATOR were already switched off for everyone. Metrolist's client
    // catalog marks the same ones broken.
    private val STREAM_FALLBACK_CLIENTS: Array<YouTubeClient> = arrayOf(
        VISIONOS,
        WEB_CREATOR,
        TVHTML5_SIMPLY,
        IOS_PRODUCER,
    )

    /** Client names disabled by the user in Settings → Stream sources. Updated reactively by MusicService. */
    @Volatile
    var disabledStreamClients: Set<String> = emptySet()

    // Settings → Player → Save data on mobile networks. Only changes Auto quality.
    @Volatile
    var saveDataOnMobile: Boolean = true

    /**
     * Told when the session identity has to be replaced, so it can be kept.
     *
     * Set by the application, which is the only thing here that can write to
     * disk. Without it a stale identity is mended for as long as the
     * application stays open and is stale again the moment it is reopened.
     */
    @Volatile
    var onIdentityRenewed: ((String) -> Unit)? = null

    /** When the identity was last replaced, so a bad night cannot become a storm. */
    @Volatile
    private var renewedAt = 0L

    /**
     * Mint a new session identity, at most once every few minutes.
     *
     * The identity that says who is asking is minted once and then kept, and
     * it does not last forever. When it goes stale the catalogue stops
     * answering — every client, every song, and the token generated against it
     * is refused with the rest — which reads as "Video unavailable" on a
     * library that played yesterday. Reinstalling fixed it because it threw
     * the old identity away; this does the same thing without the reinstall.
     *
     * Rate limited, because a machine that cannot reach the catalogue at all
     * would otherwise mint identities as fast as somebody presses play.
     */
    private suspend fun renewIdentity(): Boolean {
        val now = System.currentTimeMillis()
        if (now - renewedAt < 3 * 60 * 1000) return false
        renewedAt = now

        val fresh = YouTube.visitorData().getOrNull()?.takeIf { it.isNotBlank() } ?: return false
        Timber.tag(TAG).w("Session identity refused; minting a new one")
        YouTube.visitorData = fresh
        onIdentityRenewed?.invoke(fresh)
        return true
    }

    // A stable video id used only to warm the local BotGuard token generator; the token is
    // discarded. PoToken generation is a local WebView computation (no YouTube /player call), so
    // this triggers no network request to YouTube for the video itself.
    private const val POTOKEN_WARMUP_VIDEO_ID = "jNQXAC9IVRw"

    /**
     * Best-effort warm-up of the PoToken/BotGuard generator (BotGuard cold-start is ~2–5s) so the
     * first real playback skips it. Requires a session (visitorData); the caller should gate this on
     * visitorData being ready. The cipher WebView warm-up is separate (CipherDeobfuscator.prewarm)
     * since it needs no session. Failure is swallowed; playback falls back to lazy init unchanged.
     */
    suspend fun prewarmPoToken() {
        val sessionId = YouTube.visitorData ?: return
        if (!MAIN_CLIENT.useWebPoTokens) return
        if (poTokenAskedForSong) {
            Timber.tag(TAG).d("PoToken prewarm skipped — a song already asked for one")
            return
        }
        runCatching {
            withContext(Dispatchers.IO) {
                poTokenGenerator.getWebClientPoToken(POTOKEN_WARMUP_VIDEO_ID, sessionId)
            }
        }.onFailure { Timber.tag(TAG).w(it, "PoToken prewarm skipped: ${it.message}") }
    }

    data class PlaybackData(
        val audioConfig: PlayerResponse.PlayerConfig.AudioConfig?,
        val videoDetails: PlayerResponse.VideoDetails?,
        val playbackTracking: PlayerResponse.PlaybackTracking?,
        val format: PlayerResponse.StreamingData.Format,
        val streamUrl: String,
        val streamExpiresInSeconds: Int,
        val streamClient: String = "unknown",
        /** A broadcast that is on air: the stream URL is a playlist of segments, not a file. */
        val isLive: Boolean = false,
        /**
         * The last-resort progressive file (360p picture with lower-quality sound): played, but
         * never kept as the song's cached copy, download or stored format.
         */
        val isProgressive: Boolean = false,
    )

    /**
     * Makes a broadcast's playlist address one the content servers will answer.
     *
     * The address is a path of steps rather than a query, and every segment address the playlist
     * hands back is built from it. Two of those steps decide whether a single byte arrives: the
     * throttle challenge has to be solved, and the session's proof of origin has to be carried —
     * exactly as they are for an ordinary song. Left as they come, the playlist itself loads
     * and then every segment in it is refused, which is a broadcast that sits there playing
     * nothing.
     */
    private suspend fun liveManifestUrl(
        manifestUrl: String,
        streamingDataPoToken: String?,
    ): String {
        val solved = CipherDeobfuscator.transformNParamInPath(manifestUrl)
        if (streamingDataPoToken == null) return solved

        // The address ends in the name of the playlist to fetch; the proof goes before it.
        val suffix = Regex("/(?:file|playlist)/index\\.m3u8$").find(solved)?.value.orEmpty()
        val base = solved.removeSuffix(suffix).trimEnd('/')
        return "$base/pot/${Uri.encode(streamingDataPoToken)}$suffix"
    }

    /**
     * Stand-in for the format a live broadcast does not have.
     *
     * Everything downstream expects a format to describe what is playing — bitrate, length,
     * loudness. A broadcast has none of that: it is a playlist that keeps growing, with no end
     * and no size. This says exactly that instead of leaving the fields to guesswork.
     */
    private fun liveFormat(url: String) =
        PlayerResponse.StreamingData.Format(
            itag = 0,
            url = url,
            mimeType = "application/x-mpegURL",
            bitrate = 0,
            width = null,
            height = null,
            contentLength = null,
            quality = "live",
            fps = null,
            qualityLabel = null,
            averageBitrate = null,
            audioQuality = null,
            approxDurationMs = null,
            audioSampleRate = null,
            audioChannels = null,
            loudnessDb = null,
            lastModified = null,
            signatureCipher = null,
            cipher = null,
            audioTrack = null,
        )
    /**
     * Custom player response intended to use for playback.
     * Metadata like audioConfig and videoDetails are from [MAIN_CLIENT].
     * Format & stream can be from [MAIN_CLIENT] or [STREAM_FALLBACK_CLIENTS].
     */
    /**
     * A stream to play, and a second attempt on a fresh identity if the first
     * is refused outright.
     *
     * Every client failing together is not a broken song, it is a session the
     * catalogue has stopped recognising — one song failing that way means the
     * next one will too. So the identity is renewed and the whole thing tried
     * once more, which is the difference between a library that mends itself
     * and one somebody has to reinstall.
     */
    /**
     * A picture-only stream of a video, for showing behind the player while the song plays.
     *
     * Kept apart from [playerResponseForPlayback] on purpose: the song's own sound goes through
     * that path untouched, and nothing here can slow it down or make it fail. Only clients that
     * hand out finished addresses are asked — no signature to work out, no token to attach — so a
     * video that cannot be had that way simply is not shown.
     *
     * Kept to [maxHeight] lines, since it plays muted in the background: sharp enough for a
     * phone screen, without the data of a full-size stream.
     */
    suspend fun videoStreamUrl(
        videoId: String,
        maxHeight: Int = 720,
    ): String? =
        withContext(Dispatchers.IO) {
            for (client in arrayOf(VISIONOS, ANDROID_VR_NO_AUTH, IOS)) {
                val response =
                    YouTube.player(videoId, null, client, null, null)
                        .onFailure { Timber.tag(logTag).d("video: ${client.clientName} refused: ${it.message}") }
                        .getOrNull()
                        ?: continue
                if (response.playabilityStatus.status != "OK") continue

                // H.264 in MP4: every phone that runs this app can decode it in hardware.
                val format =
                    response.streamingData
                        ?.adaptiveFormats
                        ?.filter { format ->
                            !format.isAudio &&
                                format.mimeType.startsWith("video/mp4") &&
                                "avc1" in format.mimeType &&
                                (format.height ?: 0) in 1..maxHeight
                        }?.maxByOrNull { it.height ?: 0 }
                        ?: continue
                val url = format.url?.takeIf { it.isNotBlank() } ?: continue
                Timber.tag(logTag).d("video: ${format.height}p from ${client.clientName}")
                return@withContext url
            }
            null
        }

    suspend fun playerResponseForPlayback(
        videoId: String,
        playlistId: String? = null,
        audioQuality: AudioQuality,
        connectivityManager: ConnectivityManager,
    ): Result<PlaybackData> {
        // Refused a moment ago: every client would only say so again, two seconds later.
        unavailableSongs[videoId]?.let { refusedAt ->
            if (System.currentTimeMillis() - refusedAt < UNAVAILABLE_MEMORY_MS) {
                Timber.tag(logTag).d("$videoId was refused by YouTube moments ago — not asking again")
                return Result.failure(
                    PlaybackException("Video unavailable", null, ERROR_CODE_SONG_UNAVAILABLE),
                )
            }
            unavailableSongs.remove(videoId)
        }

        val first = resolveWithHeadStart(videoId, playlistId, audioQuality, connectivityManager)
        if (first.isSuccess) return first
        // A fresh identity does not change what YouTube will play in this country.
        if (isSongUnavailable(first.exceptionOrNull())) return first

        if (!renewIdentity()) return first
        return resolveForPlayback(videoId, playlistId, audioQuality, connectivityManager)
    }

    /** How long the usual way gets before a client that needs no token is asked as well. */
    private const val HEAD_START_MS = 1_200L

    /**
     * The usual way, with a second one started beside it when the first is slow.
     *
     * A song with the app already running resolves in well under a second. Started from cold —
     * a shared link, the notification, a car — the main client first waits for its token, which
     * is seconds of browser work, and measured on a phone the first sound came seven to fourteen
     * seconds after the tap. So when the usual way has not answered within [HEAD_START_MS], one
     * client that needs no token is asked too, and whichever brings a stream that passes its test
     * first is played. The usual way is never skipped and, on a warm start, never joined.
     */
    private suspend fun resolveWithHeadStart(
        videoId: String,
        playlistId: String?,
        audioQuality: AudioQuality,
        connectivityManager: ConnectivityManager,
    ): Result<PlaybackData> = coroutineScope {
        val usual = async(Dispatchers.IO) { resolveForPlayback(videoId, playlistId, audioQuality, connectivityManager) }
        val quickClient = quickClient() ?: return@coroutineScope usual.await()
        withTimeoutOrNull(HEAD_START_MS) { usual.await() }?.let { return@coroutineScope it }

        Timber.tag(TAG).i("$videoId is slow to resolve: asking ${quickClient.clientName} ${quickClient.clientVersion} as well")
        val quick = async(Dispatchers.IO) { resolveQuick(videoId, playlistId, quickClient, audioQuality, connectivityManager) }
        val firstDone = select<Pair<String, Result<PlaybackData>>> {
            usual.onAwait { "usual" to it }
            quick.onAwait { "quick" to it }
        }
        val result =
            if (firstDone.second.isSuccess) {
                firstDone
            } else if (firstDone.first == "usual") {
                "quick" to quick.await().let { if (it.isSuccess) it else firstDone.second }
            } else {
                "usual" to usual.await()
            }
        // The other is no longer wanted. The usual way may be inside the token's browser work,
        // which finishes on its own and leaves the token warm for the next song.
        if (result.first == "quick") usual.cancel() else quick.cancel()
        if (result.first == "quick" && result.second.isSuccess) {
            Timber.tag(TAG).i("Playback: client=${quickClient.clientName} (asked beside the usual way), videoId=$videoId")
            notePreferredFallback(quickClient)
        }
        result.second
    }

    /**
     * The client asked beside the usual way: the one that last worked, or else the first in the
     * list, as long as it needs no token, no sign-in and no deciphering, and is switched on.
     */
    private fun quickClient(): YouTubeClient? {
        fun usable(c: YouTubeClient) =
            !c.useWebPoTokens && !c.loginRequired && !c.useSignatureTimestamp && !c.progressiveOnly &&
                c.clientName !in disabledStreamClients &&
                c.clientName !in listOf("WEB", "WEB_REMIX", "WEB_CREATOR", "TVHTML5")
        preferredFallbackIndex()?.let { STREAM_FALLBACK_CLIENTS[it] }?.takeIf(::usable)?.let { return it }
        return STREAM_FALLBACK_CLIENTS.firstOrNull(::usable)
    }

    /** One client, its stream tested before it is handed over; anything unusual is left to the usual way. */
    private suspend fun resolveQuick(
        videoId: String,
        playlistId: String?,
        client: YouTubeClient,
        audioQuality: AudioQuality,
        connectivityManager: ConnectivityManager,
    ): Result<PlaybackData> = runCatching {
        val response = YouTube.player(videoId, playlistId, client, null, null).getOrThrow()
        check(response.playabilityStatus.status == "OK") { "${client.clientName}: ${response.playabilityStatus.reason}" }
        check(response.videoDetails?.isLive != true) { "a live broadcast" }
        val format = checkNotNull(findFormat(response, audioQuality, connectivityManager)) { "no format" }
        val url = checkNotNull(format.url) { "no direct address" }
        check(validateStatus(url, format.contentLength)) { "stream refused" }
        PlaybackData(
            audioConfig = response.playerConfig?.audioConfig,
            videoDetails = response.videoDetails,
            playbackTracking = response.playbackTracking,
            format = format,
            streamUrl = url,
            streamExpiresInSeconds = checkNotNull(response.streamingData?.expiresInSeconds) { "no expiry" },
            streamClient = client.clientName,
        )
    }.onFailure { Timber.tag(logTag).d("Quick ${client.clientName}: ${it.message}") }

    private suspend fun resolveForPlayback(
        videoId: String,
        playlistId: String? = null,
        audioQuality: AudioQuality,
        connectivityManager: ConnectivityManager,
    ): Result<PlaybackData> = runCatching { coroutineScope {
        Timber.tag(TAG).d("=== PLAYER RESPONSE FOR PLAYBACK ===")
        Timber.tag(TAG).d("videoId: $videoId")
        Timber.tag(TAG).d("playlistId: $playlistId")
        Timber.tag(TAG).d("audioQuality: $audioQuality")

        // Check if this is an uploaded/privately owned track
        val isUploadedTrack = playlistId == "MLPT" || playlistId?.contains("MLPT") == true
        Timber.tag(TAG).d("Content type detection (preliminary):")
        Timber.tag(TAG).d("  isUploadedTrack (from playlistId): $isUploadedTrack")

        val isLoggedIn = YouTube.cookie != null
        Timber.tag(TAG).d("Authentication status: ${if (isLoggedIn) "LOGGED_IN" else "ANONYMOUS"}")

        // The signature timestamp and the token need nothing from each other, and on a cold start
        // the token alone is seconds of browser work: they are fetched side by side, not in turn.
        val sessionId = YouTube.visitorData
        val tokenJob =
            if (MAIN_CLIENT.useWebPoTokens && sessionId != null) {
                Timber.tag(logTag).d("Generating PoToken for WEB_REMIX with sessionId")
                poTokenAskedForSong = true
                async(Dispatchers.IO) {
                    try {
                        poTokenGenerator.getWebClientPoToken(videoId, sessionId)?.also {
                            Timber.tag(logTag).d("PoToken generated successfully")
                        }
                    } catch (e: Exception) {
                        Timber.tag(logTag).e(e, "PoToken generation failed: ${e.message}")
                        null
                    }
                }
            } else {
                null
            }
        val signatureTimestamp = getSignatureTimestampOrNull(videoId)
        Timber.tag(logTag).d("Signature timestamp: ${signatureTimestamp.timestamp}")
        var poToken: PoTokenResult? = tokenJob?.await()

        // Try WEB_REMIX with signature timestamp and poToken (same as before)
        Timber.tag(logTag).d("Attempting to get player response using MAIN_CLIENT: ${MAIN_CLIENT.clientName}")
        val mainResult = YouTube.player(videoId, playlistId, MAIN_CLIENT, signatureTimestamp.timestamp, poToken?.playerRequestPoToken)

        // Answers already fetched from the other clients, so the search for a stream below does
        // not ask the same one twice.
        val prefetched = mutableMapOf<String, PlayerResponse>()

        // The main client's request can itself be turned away: a sign-in that has expired is
        // answered with 401 "missing authentication credential" (issue 72, a Pixel on Android 17
        // where every song failed). Ending the song there meant the other clients, three of which
        // never send the sign-in, were never asked. Now the first of them that answers stands in
        // for the main client's answer, and the main client rests as when its stream is refused.
        var mainPlayerResponse = mainResult.getOrNull() ?: run {
            val error = mainResult.exceptionOrNull() ?: IllegalStateException("no answer")
            // Cancelled is not refused: the quick path answered first and this search is no
            // longer wanted. Resting the main client for that would send every song for the next
            // five minutes round it.
            if (error is CancellationException) throw error
            Timber.tag(TAG).w(error, "${MAIN_CLIENT.clientName} request failed for $videoId: asking the other clients")
            noteMainClientRefused()
            for (client in STREAM_FALLBACK_CLIENTS) {
                currentCoroutineContext().ensureActive()
                if (client.clientName in disabledStreamClients) continue
                if (client.loginRequired && YouTube.cookie == null) continue
                if (client.playerTokenFromSession && poToken?.streamingDataPoToken == null) continue
                val clientPoToken =
                    when {
                        !client.useWebPoTokens -> null
                        client.playerTokenFromSession -> poToken?.streamingDataPoToken
                        else -> poToken?.playerRequestPoToken
                    }
                val response =
                    YouTube.player(videoId, playlistId, client, signatureTimestamp.timestamp, clientPoToken)
                        .onFailure { Timber.tag(logTag).e(it, "player() request FAILED for %s", client.clientName) }
                        .getOrNull() ?: continue
                prefetched[client.clientName] = response
                if (response.playabilityStatus.status == "OK") return@run response
            }
            prefetched.values.firstOrNull() ?: throw error
        }

        // Debug uploaded track response
        if (isUploadedTrack || playlistId?.contains("MLPT") == true) {
            println("[PLAYBACK_DEBUG] Main player response status: ${mainPlayerResponse.playabilityStatus.status}")
            println("[PLAYBACK_DEBUG] Playability reason: ${mainPlayerResponse.playabilityStatus.reason}")
            println("[PLAYBACK_DEBUG] Video details: title=${mainPlayerResponse.videoDetails?.title}, videoId=${mainPlayerResponse.videoDetails?.videoId}")
            println("[PLAYBACK_DEBUG] Streaming data null? ${mainPlayerResponse.streamingData == null}")
            println("[PLAYBACK_DEBUG] Adaptive formats count: ${mainPlayerResponse.streamingData?.adaptiveFormats?.size ?: 0}")
        }

        var usedAgeRestrictedClient: YouTubeClient? = null
        val wasOriginallyAgeRestricted: Boolean

        // Check if WEB_REMIX response indicates age-restricted
        val mainStatus = mainPlayerResponse.playabilityStatus.status
        val isAgeRestrictedFromResponse = mainStatus in listOf("AGE_CHECK_REQUIRED", "AGE_VERIFICATION_REQUIRED", "LOGIN_REQUIRED", "CONTENT_CHECK_REQUIRED")
        wasOriginallyAgeRestricted = isAgeRestrictedFromResponse

        if (isAgeRestrictedFromResponse && isLoggedIn) {
            // Age-restricted: use WEB_CREATOR directly (no NewPipe needed from here)
            Timber.tag(logTag).d("Age-restricted detected, using WEB_CREATOR")
            Timber.tag(TAG).i("Age-restricted: using WEB_CREATOR for videoId=$videoId")
            // Without the player's signature timestamp and the token YouTube now answers this
            // with "The page needs to be reloaded" nearly every time (seen on a signed-in phone,
            // 2026-12-11): with both it played four songs of four.
            val creatorResponse =
                YouTube.player(videoId, playlistId, WEB_CREATOR, signatureTimestamp.timestamp, poToken?.playerRequestPoToken)
                .onFailure {
                    // Distinguish thrown request/parse failures from genuine playability
                    // rejections (both otherwise surface as a null response downstream).
                    Timber.tag(logTag).e(it, "player() request FAILED for WEB_CREATOR")
                }.getOrNull()
            if (creatorResponse?.playabilityStatus?.status == "OK") {
                Timber.tag(logTag).d("WEB_CREATOR works for age-restricted content")
                mainPlayerResponse = creatorResponse
                usedAgeRestrictedClient = WEB_CREATOR
            }
        }

        // "The page needs to be reloaded" is the main client being turned away, not the song: the
        // same answer comes for every song for a while. Rest it as when its stream is refused, so
        // the clients that do work are asked first.
        if (mainPlayerResponse.playabilityStatus.status == "UNPLAYABLE" &&
            mainPlayerResponse.playabilityStatus.reason?.contains("reload", ignoreCase = true) == true
        ) {
            Timber.tag(TAG).w("${MAIN_CLIENT.clientName} says the page needs to be reloaded")
            noteMainClientRefused()
        }

        // If we still don't have a valid response, throw

        var audioConfig = mainPlayerResponse.playerConfig?.audioConfig
        val videoDetails = mainPlayerResponse.videoDetails

        // A broadcast that is on air has no ordinary formats to choose between: YouTube serves it
        // as a playlist of segments instead. There is nothing to decipher, nothing to validate and
        // no length to read, so the playlist is handed back as it is and the player is told what
        // it is dealing with. This is what a 24/7 station is, and without it such an item resolved
        // to an address that never sent a single byte.
        val hlsManifestUrl = mainPlayerResponse.streamingData?.hlsManifestUrl
        if (videoDetails?.isLive == true && hlsManifestUrl != null) {
            val playlistUrl = liveManifestUrl(hlsManifestUrl, poToken?.streamingDataPoToken)
            Timber.tag(TAG).i("Live broadcast: playing the segment playlist for videoId=$videoId")
            return@coroutineScope PlaybackData(
                audioConfig = audioConfig,
                videoDetails = videoDetails,
                playbackTracking = mainPlayerResponse.playbackTracking,
                format = liveFormat(playlistUrl),
                streamUrl = playlistUrl,
                streamExpiresInSeconds = mainPlayerResponse.streamingData?.expiresInSeconds ?: 0,
                streamClient = MAIN_CLIENT.clientName,
                isLive = true,
            )
        }
        val playbackTracking = mainPlayerResponse.playbackTracking
        var format: PlayerResponse.StreamingData.Format? = null
        var streamUrl: String? = null
        var streamExpiresInSeconds: Int? = null
        var streamPlayerResponse: PlayerResponse? = null
        val retryMainPlayerResponse: PlayerResponse? = if (usedAgeRestrictedClient != null) mainPlayerResponse else null

        // Check current status
        val currentStatus = mainPlayerResponse.playabilityStatus.status
        val isAgeRestricted = currentStatus in listOf("AGE_CHECK_REQUIRED", "AGE_VERIFICATION_REQUIRED", "LOGIN_REQUIRED", "CONTENT_CHECK_REQUIRED")

        if (isAgeRestricted) {
            Timber.tag(logTag).d("Content is still age-restricted (status: $currentStatus), will try fallback clients")
            Timber.tag(TAG)
                .i("Age-restricted content detected: videoId=$videoId, status=$currentStatus")
        }

        // For age-restricted: skip main client, start with fallbacks
        // For normal content: standard order, unless the main client has just
        // been refusing us.
        //
        // The main client needs a cipher, and when the app cannot extract one
        // from the current player JS every request it makes is refused. Trying
        // it anyway costs a whole round trip per song for no possible gain, and
        // that round trip was measured at sixteen seconds on a real phone.
        // After it fails, it is left out for a few minutes and the fallbacks —
        // which need no cipher — are asked instead.
        //
        // It is left out as well when no streaming token could be made for it. Without one the
        // content server sends the first megabyte or so of the song and refuses the rest, so the
        // song stops about thirty seconds in (issue 23, a phone where the token's browser engine
        // never answered). The other clients need no token and play the whole song.
        val noStreamingToken = MAIN_CLIENT.useWebPoTokens && poToken?.streamingDataPoToken == null
        if (noStreamingToken) {
            Timber.tag(TAG).w("No streaming token for ${MAIN_CLIENT.clientName}: playing $videoId from the other clients")
        }
        val startIndex = when {
            isAgeRestricted -> 0
            mainClientRefusing() -> 0
            noStreamingToken -> 0
            else -> -1
        }

        var bestFallbackFormat: PlayerResponse.StreamingData.Format? = null
        var bestFallbackUrl: String? = null
        var bestFallbackExpiry: Int? = null
        var bestFallbackResponse: PlayerResponse? = null
        var bestFallbackClient: String? = null
        var successClient: String? = null

        val hasHighQuality = mainPlayerResponse.streamingData?.adaptiveFormats?.any { it.audioQuality == "AUDIO_QUALITY_HIGH" } == true

        // Without a token the main client's stream is not dropped, only moved to the back. Where
        // every other client is refused as well (a network YouTube is asking to prove it is not a
        // bot, an old phone whose browser engine cannot make the token), its first minute or so
        // is still more than nothing, which is what the song got before the others were tried.
        val mainAsLastResort =
            noStreamingToken && !isAgeRestricted && !mainClientRefusing() &&
                MAIN_CLIENT.clientName !in disabledStreamClients
        val baseOrder =
            if (mainAsLastResort) {
                STREAM_FALLBACK_CLIENTS.indices + listOf(-1)
            } else {
                (startIndex until STREAM_FALLBACK_CLIENTS.size).toList()
            }
        // The other client that worked last goes first among the others (after the main client,
        // when that is still being asked first).
        val preferred = preferredFallbackIndex()
        val clientOrder =
            if (preferred != null && preferred in baseOrder) {
                val rest = baseOrder.filter { it != preferred }
                if (rest.firstOrNull() == -1) listOf(-1, preferred) + rest.drop(1) else listOf(preferred) + rest
            } else {
                baseOrder
            }
        var successIndex: Int? = null
        var bestFallbackIndex: Int? = null

        // Whether any client was turned away with a bot check. That is the identity being doubted,
        // not the song being blocked, and a fresh identity clears it; but the last client's answer
        // is the one reported, and when that was a plain "unavailable" the song was written off
        // without the identity ever being renewed.
        var botChecked = false

        for (clientIndex in clientOrder) {
            // Once the quick path has the song this search is cancelled; without this check every
            // remaining client was still "asked", each failing at once as cancelled.
            currentCoroutineContext().ensureActive()
            // reset for each client
            format = null
            streamUrl = null
            streamExpiresInSeconds = null

            // decide which client to use for streams and load its player response
            val client: YouTubeClient
            if (clientIndex == -1) {
                // try with streams from main client first (use retry response if available)
                client = MAIN_CLIENT
                if (client.clientName in disabledStreamClients) {
                    Timber.tag(logTag).d("Skipping MAIN_CLIENT ${client.clientName} — disabled in stream sources")
                    continue
                }
                streamPlayerResponse = retryMainPlayerResponse ?: mainPlayerResponse
                Timber.tag(logTag).d("Trying stream from MAIN_CLIENT: ${client.clientName}")
            } else {
                // after main client use fallback clients
                client = STREAM_FALLBACK_CLIENTS[clientIndex]
                Timber.tag(logTag).d("Trying fallback client ${clientIndex + 1}/${STREAM_FALLBACK_CLIENTS.size}: ${client.clientName}")

                if (client.clientName in disabledStreamClients) {
                    Timber.tag(logTag).d("Skipping client ${client.clientName} — disabled in stream sources")
                    continue
                }

                if (client.loginRequired && !isLoggedIn && YouTube.cookie == null) {
                    // skip client if it requires login but user is not logged in
                    Timber.tag(logTag).d("Skipping client ${client.clientName} - requires login but user is not logged in")
                    continue
                }

                Timber.tag(logTag).d("Fetching player response for fallback client: ${client.clientName}")
                // A client that needs the session-bound token for its player request as well
                // (TVHTML5_SIMPLY) is refused without it: skip it rather than spend a round trip.
                if (client.playerTokenFromSession && poToken?.streamingDataPoToken == null) {
                    Timber.tag(logTag).d("Skipping client ${client.clientName} - no session token")
                    continue
                }
                // Only pass poToken for clients that support it
                val clientPoToken =
                    when {
                        !client.useWebPoTokens -> null
                        client.playerTokenFromSession -> poToken?.streamingDataPoToken
                        else -> poToken?.playerRequestPoToken
                    }
                // Age-restricted songs need it too: without it WEB_CREATOR was refused with "The
                // page needs to be reloaded".
                val clientSigTimestamp = signatureTimestamp.timestamp
                streamPlayerResponse =
                    prefetched[client.clientName]
                        ?: YouTube.player(videoId, playlistId, client, clientSigTimestamp, clientPoToken)
                            .onFailure {
                                Timber.tag(logTag).e(it, "player() request FAILED for %s", client.clientName)
                            }.getOrNull()
            }

            // process current client response
            if (streamPlayerResponse?.playabilityStatus?.status == "OK") {
                Timber.tag(logTag).d("Player response status OK for client: ${if (clientIndex == -1) MAIN_CLIENT.clientName else STREAM_FALLBACK_CLIENTS[clientIndex].clientName}")

                // Skip NewPipe for age-restricted content (NewPipe doesn't use our auth)
                val progressiveClient = clientIndex >= 0 && STREAM_FALLBACK_CLIENTS[clientIndex].progressiveOnly
                val responseToUse = if (wasOriginallyAgeRestricted || progressiveClient) {
                    Timber.tag(logTag).d("Skipping NewPipe for age-restricted content")
                    streamPlayerResponse
                } else {
                    // Try to get streams using newPipePlayer method
                    val newPipeResponse = YouTube.newPipePlayer(videoId, streamPlayerResponse)
                    newPipeResponse ?: streamPlayerResponse
                }

                if (audioConfig == null) {
                    audioConfig = responseToUse.playerConfig?.audioConfig

                    if (audioConfig != null) {
                        Timber.tag(logTag).d("AudioConfig obtained from response of client: ${if (clientIndex == -1) MAIN_CLIENT.clientName else STREAM_FALLBACK_CLIENTS[clientIndex].clientName}")
                    } else {
                        Timber.tag(logTag).d("No audioConfig found in responseToUse.")
                    }
                }

                format =
                    if (progressiveClient) {
                        progressiveFormat(responseToUse)
                    } else {
                        findFormat(
                            responseToUse,
                            audioQuality,
                            connectivityManager,
                        )
                    }

                if (format == null) {
                    Timber.tag(logTag).d("No suitable format found for client: ${if (clientIndex == -1) MAIN_CLIENT.clientName else STREAM_FALLBACK_CLIENTS[clientIndex].clientName}")
                    continue
                }

                Timber.tag(logTag).d("Format found: ${format.mimeType}, bitrate: ${format.bitrate}")

                streamUrl = findUrlOrNull(format, videoId, responseToUse, skipNewPipe = wasOriginallyAgeRestricted)
                if (streamUrl == null) {
                    Timber.tag(logTag).d("Stream URL not found for format")
                    continue
                }

                // Apply n-transform for throttle parameter handling
                val currentClient = if (clientIndex == -1) {
                    usedAgeRestrictedClient ?: MAIN_CLIENT
                } else {
                    STREAM_FALLBACK_CLIENTS[clientIndex]
                }

                val musicVideoType = streamPlayerResponse.videoDetails?.musicVideoType

                Timber.tag(TAG).d("=== N-TRANSFORM DECISION ===")
                Timber.tag(TAG).d("Content type analysis:")
                Timber.tag(TAG).d("  musicVideoType: $musicVideoType")
                Timber.tag(TAG).d("  isUploadedTrack (from playlistId): $isUploadedTrack")
                Timber.tag(TAG).d("  wasOriginallyAgeRestricted: $wasOriginallyAgeRestricted")
                Timber.tag(TAG).d("Client analysis:")
                Timber.tag(TAG).d("  currentClient: ${currentClient.clientName}")
                Timber.tag(TAG).d("  useWebPoTokens: ${currentClient.useWebPoTokens}")

                // Apply n-transform and PoToken for web clients (WEB, WEB_REMIX, WEB_CREATOR, TVHTML5)
                val needsNTransform = currentClient.useWebPoTokens ||
                    currentClient.clientName in listOf("WEB", "WEB_REMIX", "WEB_CREATOR", "TVHTML5")

                Timber.tag(TAG).d("N-transform decision:")
                Timber.tag(TAG).d("  needsNTransform: $needsNTransform")
                Timber.tag(TAG).d("  Reason: useWebPoTokens=${currentClient.useWebPoTokens}, " +
                    "clientInList=${currentClient.clientName in listOf("WEB", "WEB_REMIX", "WEB_CREATOR", "TVHTML5")}")

                if (needsNTransform) {
                    try {
                        Timber.tag(TAG).d("Applying n-transform to stream URL...")
                        Timber.tag(TAG).d("  Original URL length: ${streamUrl.length}")
                        Timber.tag(TAG).d("  Original URL preview: ${streamUrl.take(100)}...")

                        val originalUrl = streamUrl
                        // Use CipherDeobfuscator for n-transform (fixed implementation)
                        streamUrl = CipherDeobfuscator.transformNParamInUrl(streamUrl)

                        Timber.tag(TAG).d("  Transformed URL length: ${streamUrl.length}")
                        Timber.tag(TAG).d("  URL changed: ${originalUrl != streamUrl}")

                        // Unchanged means it could not be done, not that there was
                        // nothing to do — the transform hands the address back as it
                        // found it when the player script has been rewritten into a
                        // shape it cannot read. That address still carries its
                        // throttle, and the content server answers it with a 403, so
                        // the song fails on a step that reported no error at all.
                        // Ask the library that follows those rewrites for a second
                        // opinion before giving up on the client entirely.
                        if (streamUrl == originalUrl && ("&n=" in originalUrl || "?n=" in originalUrl)) {
                            val viaNewPipe = withContext(Dispatchers.IO) {
                                NewPipeExtractor.deobfuscateThrottling(videoId, originalUrl)
                            }
                            if (viaNewPipe != null && viaNewPipe != originalUrl) {
                                Timber.tag(TAG).d("N-transform recovered via NewPipe")
                                streamUrl = viaNewPipe
                            } else {
                                Timber.tag(TAG).w("N-transform unavailable from both sources")
                            }
                        }

                        // Append pot= parameter with streaming data poToken. The TV client
                        // swaps the two: its player request carries the session token, so the
                        // address carries the one made for this song.
                        val streamToken =
                            if (currentClient.playerTokenFromSession) poToken?.playerRequestPoToken else poToken?.streamingDataPoToken
                        val needsPoToken = currentClient.useWebPoTokens && streamToken != null
                        Timber.tag(TAG).d("PoToken decision:")
                        Timber.tag(TAG).d("  needsPoToken: $needsPoToken")
                        Timber.tag(TAG).d("  hasStreamingDataPoToken: ${poToken?.streamingDataPoToken != null}")

                        if (needsPoToken) {
                            Timber.tag(TAG).d("Appending pot= parameter to stream URL")
                            val separator = if ("?" in streamUrl) "&" else "?"
                            streamUrl = "${streamUrl}${separator}pot=${Uri.encode(streamToken)}"
                            Timber.tag(TAG).d("  Final URL length (with pot): ${streamUrl.length}")
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e // request superseded/cancelled — abort cleanly, don't validate an un-transformed URL
                    } catch (e: Exception) {
                        Timber.tag(TAG).e(e, "N-transform or pot append failed: ${e.message}")
                        Timber.tag(TAG).e("Stack trace: ${e.stackTraceToString().take(500)}")
                        // Continue with original URL
                    }
                } else {
                    Timber.tag(TAG).d("Skipping n-transform (not required for this client/content)")
                }

                streamExpiresInSeconds = streamPlayerResponse.streamingData?.expiresInSeconds
                if (streamExpiresInSeconds == null) {
                    Timber.tag(logTag).d("Stream expiration time not found")
                    continue
                }

                Timber.tag(logTag).d("Stream expires in: $streamExpiresInSeconds seconds")

                fun scoreFallbackQuality(quality: String?): Int = when (quality) {
                    "AUDIO_QUALITY_HIGH" -> 3
                    "AUDIO_QUALITY_MEDIUM" -> 2
                    "AUDIO_QUALITY_LOW" -> 1
                    else -> 0
                }

                fun scoreFallbackCodec(mimeType: String): Int = when {
                    mimeType.contains("opus", ignoreCase = true) -> 2
                    mimeType.contains("mp4a", ignoreCase = true) -> 1
                    else -> 0
                }

                // Never for the 360p last resort: it is kept only after its own test (below), as a stub of it
                // played untested sat loading for a minute and a half.
                if (audioQuality == AudioQuality.HIGH && format.audioQuality != "AUDIO_QUALITY_HIGH" && hasHighQuality && !currentClient.progressiveOnly) {
                    val isBetter = bestFallbackFormat == null ||
                        compareValuesBy(
                            format, bestFallbackFormat,
                            { scoreFallbackQuality(it.audioQuality) },
                            { it.audioChannels ?: 2 },
                            { scoreFallbackCodec(it.mimeType) },
                            { it.bitrate }
                        ) > 0
                    if (isBetter) {
                        Timber.tag(logTag).d("Saving fallback format: ${format.mimeType}, bitrate: ${format.bitrate}")
                        bestFallbackFormat = format
                        bestFallbackUrl = streamUrl
                        bestFallbackExpiry = streamExpiresInSeconds
                        bestFallbackResponse = streamPlayerResponse
                        bestFallbackClient = currentClient.clientName
                        bestFallbackIndex = clientIndex
                    }
                    continue
                }

                // The 360p last resort is tested all the same: YouTube sometimes keeps only a stub
                // of that file (76 KB of a three-minute song, then "not found"), and played
                // untested the song sat loading for a minute and a half before failing.
                if (clientIndex == STREAM_FALLBACK_CLIENTS.size - 1 && !currentClient.progressiveOnly) {
                    /** skip [validateStatus] for last client */
                    Timber.tag(logTag).d("Using last fallback client without validation: ${STREAM_FALLBACK_CLIENTS[clientIndex].clientName}")
                    Timber.tag(TAG)
                        .i("Playback: client=${currentClient.clientName}, videoId=$videoId")
                    successClient = currentClient.clientName
                    successIndex = clientIndex
                    break
                }

                // Private uploads and age-restricted songs keep their test: those are exactly the
                // cases where the main client's address can look fine and still be refused.
                val isMainClient = currentClient.clientName == MAIN_CLIENT.clientName
                // Reached without a token only as the last resort, whose stream is known to fail a
                // test late in the file: it is played for the part it has.
                val playWithoutTest =
                    isMainClient && (mainClientTrusted() || noStreamingToken) && !isUploadedTrack && !wasOriginallyAgeRestricted
                if (playWithoutTest && noStreamingToken) {
                    Timber.tag(TAG).w("Every other client refused $videoId: playing ${MAIN_CLIENT.clientName} without a token")
                } else if (playWithoutTest) {
                    Timber.tag(logTag).d("Main client trusted — playing its stream without a test request")
                }
                // A progressive file comes without its size: the test goes halfway through what
                // its length and bitrate add up to, well inside a whole file and far past a stub.
                val testLength = format.contentLength ?: if (currentClient.progressiveOnly) {
                    format.approxDurationMs?.toLongOrNull()?.let { ms -> (format.averageBitrate ?: format.bitrate).toLong() * ms / 8000 * 2 / 3 }
                } else {
                    null
                }
                if (playWithoutTest || validateStatus(streamUrl, testLength, slow = currentClient.progressiveOnly)) {
                    if (isMainClient && !playWithoutTest) trustMainClient()
                    // working stream found
                    Timber.tag(logTag).d("Stream validated successfully with client: ${currentClient.clientName}")
                    // Log for release builds
                    Timber.tag(TAG).i("Playback: client=${currentClient.clientName}, videoId=$videoId")
                    successClient = currentClient.clientName
                    successIndex = clientIndex
                    break
                } else {
                    Timber.tag(logTag).d("Stream validation failed for client: ${currentClient.clientName}")
                    if (currentClient.clientName == MAIN_CLIENT.clientName) noteMainClientRefused()
                    // Whatever fails every test is still handed to the player from the last client
                    // asked. Not a 360p file that failed: it is a stub, the player retried it
                    // without end, and it would have been kept as if it were the full song.
                    if (currentClient.progressiveOnly) {
                        format = null
                        streamUrl = null
                    }
                    // A cipher client failing validation can mean a wrong-but-non-throwing signature
                    // from a stale/wrong player config — caught here at resolution, so it never
                    // reaches ExoPlayer and MusicService's 403 handler never fires. Ask the cipher to
                    // re-fetch its config (rate-limited, off this coroutine); if it changes, the
                    // cipher rebuilds its WebView and the next resolution returns to this client — no
                    // app restart. This is what covers WEB_CREATOR/TVHTML5/WEB-only users.
                    if (needsNTransform) {
                        cipherRefreshScope.launch { CipherDeobfuscator.onStreamRejected() }
                    }
                }
            } else {
                Timber.tag(logTag).d("Player response status not OK: ${streamPlayerResponse?.playabilityStatus?.status}, reason: ${streamPlayerResponse?.playabilityStatus?.reason}")
                if (streamPlayerResponse?.playabilityStatus?.reason?.contains("not a bot", ignoreCase = true) == true) {
                    botChecked = true
                }
            }
        }

        if (audioQuality == AudioQuality.HIGH && format?.audioQuality != "AUDIO_QUALITY_HIGH" && bestFallbackFormat != null) {
            Timber.tag(logTag).d("Using best fallback format: ${bestFallbackFormat.mimeType}, bitrate: ${bestFallbackFormat.bitrate}")
            format = bestFallbackFormat
            streamUrl = bestFallbackUrl
            streamExpiresInSeconds = bestFallbackExpiry
            streamPlayerResponse = bestFallbackResponse
            successClient = bestFallbackClient
            successIndex = bestFallbackIndex
        }

        if (streamPlayerResponse == null) {
            Timber.tag(logTag).e("Bad stream player response - all clients failed")
            if (isUploadedTrack) {
                println("[PLAYBACK_DEBUG] FAILURE: All clients failed for uploaded track videoId=$videoId")
            }
            throw Exception("Bad stream player response")
        }

        if (streamPlayerResponse.playabilityStatus.status != "OK") {
            val errorReason = streamPlayerResponse.playabilityStatus.reason
            // YouTube often surfaces generic reasons (e.g. "error 2000") for restricted or
            // unavailable streams; Blazify cannot recover those without official playback.
            Timber.tag(logTag).e("Playability status not OK: $errorReason")
            if (isUploadedTrack) {
                println("[PLAYBACK_DEBUG] FAILURE: Playability not OK for uploaded track - status=${streamPlayerResponse.playabilityStatus.status}, reason=$errorReason")
            }
            // Only a plain refusal is final. A sign-in or bot check can clear up with a fresh
            // identity or a moment's wait, so those keep the old error and its retries.
            val refused = streamPlayerResponse.playabilityStatus.status in setOf("UNPLAYABLE", "ERROR") && !botChecked
            if (refused) unavailableSongs[videoId] = System.currentTimeMillis()
            throw PlaybackException(
                errorReason,
                null,
                if (refused) ERROR_CODE_SONG_UNAVAILABLE else PlaybackException.ERROR_CODE_REMOTE_ERROR,
            )
        }

        if (streamExpiresInSeconds == null) {
            Timber.tag(logTag).e("Missing stream expire time")
            throw Exception("Missing stream expire time")
        }

        if (format == null) {
            Timber.tag(logTag).e("Could not find format")
            throw Exception("Could not find format")
        }

        if (streamUrl == null) {
            Timber.tag(logTag).e("Could not find stream url")
            throw Exception("Could not find stream url")
        }

        Timber.tag(logTag).d("Successfully obtained playback data with format: ${format.mimeType}, bitrate: ${format.bitrate}")
        successIndex?.takeIf { it >= 0 }?.let { notePreferredFallback(STREAM_FALLBACK_CLIENTS[it]) }
        if (isUploadedTrack) {
            println("[PLAYBACK_DEBUG] SUCCESS: Got playback data for uploaded track - format=${format.mimeType}, streamUrl=${streamUrl.take(100)}...")
        }
        PlaybackData(
            audioConfig,
            videoDetails,
            playbackTracking,
            format,
            streamUrl,
            streamExpiresInSeconds,
            streamClient = successClient ?: "unknown",
            isProgressive = successIndex?.takeIf { it >= 0 }?.let { STREAM_FALLBACK_CLIENTS[it].progressiveOnly } == true,
        )
    } }.onFailure { e ->
        println("[PLAYBACK_DEBUG] EXCEPTION during playback for videoId=$videoId: ${e::class.simpleName}: ${e.message}")
        e.printStackTrace()
    }
    /**
     * Player response intended for metadata / playback-tracking retrieval.
     * Stream URLs of this response might not work so don't use them.
     */
    suspend fun playerResponseForMetadata(
        videoId: String,
        playlistId: String? = null,
    ): Result<PlayerResponse> {
        Timber.tag(logTag).d("Fetching metadata player response for videoId: $videoId using MAIN_CLIENT: ${MAIN_CLIENT.clientName}")
        val signatureTimestamp = getSignatureTimestampOrNull(videoId)
        val sessionId = YouTube.visitorData
        var poToken: PoTokenResult? = null
        if (MAIN_CLIENT.useWebPoTokens && sessionId != null) {
            try {
                poToken = poTokenGenerator.getWebClientPoToken(videoId, sessionId)
            } catch (_: Exception) { }
        }
        return YouTube.player(videoId, playlistId, WEB_REMIX, signatureTimestamp.timestamp, poToken?.playerRequestPoToken)
            .onSuccess { Timber.tag(logTag).d("Successfully fetched metadata player response") }
            .onFailure { Timber.tag(logTag).e(it, "Failed to fetch metadata player response") }
    }

    /** The progressive file of the last-resort client: itag 18 (360p, AAC sound) when offered. */
    private fun progressiveFormat(playerResponse: PlayerResponse): PlayerResponse.StreamingData.Format? =
        playerResponse.streamingData?.formats
            ?.filter { it.url != null && it.mimeType.contains("mp4a") }
            ?.let { formats -> formats.firstOrNull { it.itag == 18 } ?: formats.minByOrNull { it.bitrate } }
            ?.also { Timber.tag(logTag).d("Progressive format: itag=${it.itag}, ${it.mimeType}") }

    private fun findFormat(
        playerResponse: PlayerResponse,
        audioQuality: AudioQuality,
        connectivityManager: ConnectivityManager,
    ): PlayerResponse.StreamingData.Format? {
        Timber.tag(logTag).d("Finding format with audioQuality: $audioQuality, network metered: ${connectivityManager.isActiveNetworkMetered}")

        val adaptiveFormats = playerResponse.streamingData?.adaptiveFormats ?: return null

        val audioCapableFormats = adaptiveFormats.filter { it.isAudio }
        if (audioCapableFormats.isEmpty()) return null

        val maxBitrate = audioCapableFormats.maxOfOrNull { it.bitrate } ?: return null

        fun scoreCodec(mimeType: String): Int = when {
            mimeType.contains("opus", ignoreCase = true) -> 2
            mimeType.contains("mp4a", ignoreCase = true) -> 1
            else -> 0
        }

        val format = when (audioQuality) {
            AudioQuality.HIGH -> {
                audioCapableFormats.maxWithOrNull(
                    compareBy<PlayerResponse.StreamingData.Format> { format ->
                        when (format.audioQuality) {
                            "AUDIO_QUALITY_HIGH" -> 3
                            "AUDIO_QUALITY_MEDIUM" -> 2
                            "AUDIO_QUALITY_LOW" -> 1
                            else -> 0
                        }
                    }.thenBy { it.audioChannels ?: 2 }
                        .thenBy { scoreCodec(it.mimeType) }
                        .thenBy { it.bitrate }
                )
            }

            AudioQuality.LOW -> {
                val cappedFormats = audioCapableFormats.filter { it.bitrate <= 128000 }
                val lowFormat = cappedFormats
                    .filter { it.isOriginal }
                    .maxByOrNull { it.bitrate }
                    ?: cappedFormats.maxByOrNull { it.bitrate }
                    ?: audioCapableFormats
                        .filter { it.isOriginal }
                        .minByOrNull { kotlin.math.abs(it.bitrate.toDouble() - 128000.0) }
                    ?: audioCapableFormats.maxByOrNull { it.bitrate }

                if (lowFormat != null) {
                    Timber.tag(logTag).d("Selected LOW format: itag=${lowFormat.itag}, bitrate: ${lowFormat.bitrate}")
                }

                lowFormat
            }

            AudioQuality.AUTO -> {
                val targetBitrate =
                    if (saveDataOnMobile && connectivityManager.isActiveNetworkMetered) 128000.0 else maxBitrate.toDouble()
                val cappedFormats = audioCapableFormats.filter { it.bitrate <= targetBitrate }
                val autoFormat = cappedFormats
                    .filter { it.isOriginal }
                    .maxByOrNull { it.bitrate }
                    ?: cappedFormats.maxByOrNull { it.bitrate }
                    ?: audioCapableFormats
                        .filter { it.isOriginal }
                        .minByOrNull { kotlin.math.abs(it.bitrate - targetBitrate) }
                    ?: audioCapableFormats.maxByOrNull { it.bitrate }

                if (autoFormat != null) {
                    Timber.tag(logTag).d("Selected AUTO format: itag=${autoFormat.itag}, bitrate: ${autoFormat.bitrate}")
                }

                autoFormat
            }
        }

        if (format != null) {
            Timber.tag(logTag).d("Selected format: itag=${format.itag}, mimeType=${format.mimeType}, bitrate=${format.bitrate}, audioQuality label: ${format.audioQuality}")
        } else {
            Timber.tag(logTag).d("No suitable audio format found")
        }

        return format
    }
    /**
     * Checks if the stream url returns a successful status.
     * If this returns true the url is likely to work.
     * If this returns false the url might cause an error during playback.
     */
    /**
     * Ask the content server the same question the player is about to ask.
     *
     * Two bytes of the actual stream, by the same method and with the same
     * range header the player uses. It used to ask with HEAD, which is a
     * different question and sometimes gets a different answer: these
     * addresses can refuse a HEAD and serve the song perfectly on the ranged
     * GET that follows. That made the check untrustworthy for the main client,
     * which was therefore exempted from it and left to discover its own
     * failures through the player — a whole failed load, a cache clear and a
     * re-resolve, thirteen seconds of silence, where one round trip would have
     * moved on to the next client in four.
     *
     * The two bytes come from three quarters of the way in, not the start. An
     * address the content server only half accepts — the main client's without
     * a working token — serves its first megabyte or so and refuses everything
     * after it, so a test at the start passed and the song then stopped about
     * thirty seconds in (issue 23). Late in the file, the test sees the refusal.
     */
    private fun validateStatus(url: String, contentLength: Long?, slow: Boolean = false): Boolean {
        Timber.tag(logTag).d("Validating stream URL status")
        try {
            val probeAt = contentLength?.takeIf { it > 2 }?.let { it * 3 / 4 } ?: 0L
            val requestBuilder = okhttp3.Request.Builder()
                .get()
                .header("Range", "bytes=$probeAt-${probeAt + 1}")
                .url(url)

            // Add authentication cookie for privately owned tracks
            YouTube.cookie?.let { cookie ->
                requestBuilder.addHeader("Cookie", cookie)
                println("[PLAYBACK_DEBUG] Added cookie to validation request")
            }

            (if (slow) slowTestClient else httpClient).newCall(requestBuilder.build()).execute().use { response ->
                val isSuccessful = response.isSuccessful
                Timber.tag(logTag).d("Stream URL validation result: ${if (isSuccessful) "Success" else "Failed"} (${response.code})")
                return isSuccessful
            }
        } catch (e: Exception) {
            Timber.tag(logTag).e(e, "Stream URL validation failed with exception")
            reportException(e)
        }
        return false
    }
    data class SignatureTimestampResult(
        val timestamp: Int?,
        val isAgeRestricted: Boolean
    )

    private suspend fun getSignatureTimestampOrNull(videoId: String): SignatureTimestampResult {
        Timber.tag(logTag).d("Getting signature timestamp for videoId: $videoId")

        // Prefer the STS of the player the cipher actually deciphers with. The STS decides which
        // player generation YouTube mints the signatureCipher for; during A/B rollouts NewPipe's
        // independently fetched player can be a DIFFERENT generation, and a sig minted for one
        // player but deciphered by another 403s on the CDN. NewPipe is kept for age-restriction
        // detection and as the STS source only when the cipher player fetch fails.
        val cipherSts = try {
            CipherDeobfuscator.signatureTimestamp()
                ?.also { Timber.tag(logTag).d("Signature timestamp from cipher player: $it") }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e // cooperative cancellation: don't swallow, let the playback coroutine unwind
        } catch (e: Exception) {
            Timber.tag(logTag).e(e, "Cipher player STS fetch failed")
            null
        }

        val result = NewPipeExtractor.getSignatureTimestamp(videoId)
        return result.fold(
            onSuccess = { timestamp ->
                val chosen = cipherSts ?: timestamp
                Timber.tag(logTag).d("Signature timestamp resolved: cipher=$cipherSts newpipe=$timestamp -> using $chosen")
                SignatureTimestampResult(chosen, isAgeRestricted = false)
            },
            onFailure = { error ->
                val isAgeRestricted = error.message?.contains("age-restricted", ignoreCase = true) == true ||
                    error.cause?.message?.contains("age-restricted", ignoreCase = true) == true
                when {
                    isAgeRestricted -> {
                        Timber.tag(logTag).d("Age-restricted content detected from NewPipe")
                        Timber.tag(TAG).i("Age-restricted detected early via NewPipe: videoId=$videoId")
                    }
                    cipherSts != null -> {
                        // Non-fatal: the cipher player's STS already covers us, so NewPipe is just
                        // a fallback here — don't report its failure as an exception (avoids noise).
                        Timber.tag(logTag).w("NewPipe STS unavailable, using cipher player STS: ${error.message}")
                    }
                    else -> {
                        Timber.tag(logTag).e(error, "Failed to get signature timestamp via NewPipe")
                        reportException(error)
                    }
                }
                // The cipher player's STS is exactly the one the cipher will decipher with.
                Timber.tag(logTag).d("Signature timestamp resolved: cipher=$cipherSts (NewPipe failed)")
                SignatureTimestampResult(cipherSts, isAgeRestricted)
            }
        )
    }

    private suspend fun findUrlOrNull(
        format: PlayerResponse.StreamingData.Format,
        videoId: String,
        playerResponse: PlayerResponse,
        skipNewPipe: Boolean = false
    ): String? {
        Timber.tag(logTag).d("Finding stream URL for format: ${format.mimeType}, videoId: $videoId, skipNewPipe: $skipNewPipe")

        // First check if format already has a URL
        if (!format.url.isNullOrEmpty()) {
            Timber.tag(logTag).d("Using URL from format directly")
            return format.url
        }

        // Try custom cipher deobfuscation for signatureCipher formats
        val signatureCipher = format.signatureCipher ?: format.cipher
        if (!signatureCipher.isNullOrEmpty()) {
            Timber.tag(logTag).d("Format has signatureCipher, using custom deobfuscation")
            // Bounded, because it is allowed to fail and something else here
            // will work. Working out YouTube's signature means running its own
            // JavaScript in a WebView, and when the player changes shape the
            // attempt does not fail so much as never finish: measured at
            // thirteen seconds on a real phone, spent on the first song of
            // every session, before falling back to a client that needs no
            // signature at all and starts in one. Two and a half seconds is
            // longer than a working answer has ever taken.
            val customDeobfuscatedUrl =
                if (cipherResting()) {
                    null
                } else {
                    withTimeoutOrNull(2500) {
                        CipherDeobfuscator.deobfuscateStreamUrl(signatureCipher, videoId)
                    } ?: run {
                        Timber.tag(logTag).d("Cipher deobfuscation gave up — falling through")
                        noteCipherFailed()
                        null
                    }
                }
            if (customDeobfuscatedUrl != null) {
                Timber.tag(logTag).d("Stream URL obtained via custom cipher deobfuscation")
                return customDeobfuscatedUrl
            }
            Timber.tag(logTag).d("Custom cipher deobfuscation failed")
        }

        // Always try NewPipe signature deobfuscation - it doesn't need auth,
        // it just applies the cipher algorithm from player.js.
        // This is critical for privately-owned tracks where skipNewPipe is true.
        val deobfuscatedUrl = NewPipeExtractor.getStreamUrl(format, videoId)
        if (deobfuscatedUrl != null) {
            Timber.tag(logTag).d("Stream URL obtained via NewPipe deobfuscation")
            return deobfuscatedUrl
        }

        // Skip StreamInfo fallback for age-restricted or private content
        // (StreamInfo fetch may fail without auth for these)
        if (skipNewPipe) {
            Timber.tag(logTag).d("Skipping StreamInfo fallback for age-restricted/private content")
            return null
        }

        // Fallback: try to get URL from StreamInfo
        Timber.tag(logTag).d("Trying StreamInfo fallback for URL")
        val streamUrls = YouTube.getNewPipeStreamUrls(videoId)
        if (streamUrls.isNotEmpty()) {
            val streamUrl = streamUrls.find { it.first == format.itag }?.second
            if (streamUrl != null) {
                Timber.tag(logTag).d("Stream URL obtained from StreamInfo")
                return streamUrl
            }

            // If exact itag not found, try to find any audio stream
            val audioStream = streamUrls.find { urlPair ->
                playerResponse.streamingData?.adaptiveFormats?.any {
                    it.itag == urlPair.first && it.isAudio
                } == true
            }?.second

            if (audioStream != null) {
                Timber.tag(logTag).d("Audio stream URL obtained from StreamInfo (different itag)")
                return audioStream
            }
        }

        Timber.tag(logTag).e("Failed to get stream URL")
        return null
    }

    fun forceRefreshForVideo(videoId: String) {
        Timber.tag(logTag).d("Force refreshing for videoId: $videoId")
        // The stream may have been played without a test; the retry must not skip it again.
        distrustMainClient()
    }
}
