/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped.share

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * The year videos being made, so nobody waits twice.
 *
 * The look picked is started while the picker is still open; once a video is done the other
 * looks are made one by one behind it; and asking for one that is already under way joins it
 * instead of starting again. Work nobody asked for gives way the moment a look is asked for.
 * Only one video is ever drawn at a time ([YearVideoMaker.make] holds the encoder), so making
 * ahead never slows the one being waited for by more than the moment it takes to stop.
 *
 * Main thread only.
 */
internal object YearVideoRenders {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    class Render(
        val theme: YearVideoTheme,
        /** True while nobody is waiting on it; such work is stopped when another look is asked for. */
        var background: Boolean,
    ) {
        val progress = MutableStateFlow(0f)
        val phase = MutableStateFlow(YearVideoMaker.Phase.FETCHING)

        /** A small copy of the latest frame drawn, for the screen to show the video taking shape. */
        val frame = MutableStateFlow<android.graphics.Bitmap?>(null)
        lateinit var result: Deferred<Pair<File, Int>>
    }

    private val running = HashMap<YearVideoTheme, Render>()
    private var others: Job? = null

    /** The renders under way, by look, for the picker to show a bar under each. */
    val active = MutableStateFlow<Map<YearVideoTheme, Render>>(emptyMap())

    /** Each look as it finishes, for the picker to mark it Ready. */
    val finished = MutableSharedFlow<YearVideoTheme>(extraBufferCapacity = 8)

    private fun publish() {
        active.value = running.filterValues { it.result.isActive }.toMap()
    }

    /**
     * The render of [theme]: finished at once when that video is already made, the one already
     * under way, or a new one. A request someone waits on ([background] false) stops background
     * work on other looks first.
     */
    fun request(
        maker: YearVideoMaker,
        data: YearVideoData,
        theme: YearVideoTheme,
        background: Boolean = false,
    ): Render {
        maker.ready(data, theme)?.let { done ->
            return Render(theme, background).apply {
                progress.value = 1f
                phase.value = YearVideoMaker.Phase.DRAWING
                result = CompletableDeferred(done)
            }
        }
        running[theme]?.takeIf { it.result.isActive }?.let { r ->
            if (!background) {
                r.background = false
                stopBackground(except = theme)
            }
            return r
        }
        if (!background) stopBackground(except = theme)
        val r = Render(theme, background)
        r.result =
            scope.async {
                maker.make(
                    data,
                    theme,
                    progress = { phase, p ->
                        // Fetching the songs is the first 35 %, drawing the rest.
                        r.phase.value = phase
                        r.progress.value = if (phase == YearVideoMaker.Phase.FETCHING) p * .35f else .35f + p * .65f
                    },
                    preview = { if (!r.background) r.frame.value = it },
                )
            }
        running[theme] = r
        publish()
        r.result.invokeOnCompletion { cause ->
            scope.launch {
                if (running[theme] === r) running.remove(theme)
                publish()
                if (cause == null) finished.tryEmit(theme)
            }
        }
        return r
    }

    /**
     * Makes the looks other than [done] one after another, quietly. Stops at the first that
     * fails or gives way; it is started again after the next video is made.
     */
    fun makeOthers(
        maker: YearVideoMaker,
        data: YearVideoData,
        done: YearVideoTheme,
    ) {
        others?.cancel()
        others =
            scope.launch {
                for (theme in YearVideoTheme.entries) {
                    if (theme == done || maker.ready(data, theme) != null) continue
                    val r = request(maker, data, theme, background = true)
                    if (runCatching { r.result.await() }.isFailure) return@launch
                }
            }
    }

    /**
     * Stops what nobody is waiting on, keeping [except] and any look already well past halfway:
     * it is done in seconds, and stopping it would throw that work away.
     */
    fun stopBackground(except: YearVideoTheme? = null) {
        others?.cancel()
        running.values.toList().filter { it.background && it.theme != except && it.progress.value < .6f }.forEach {
            it.result.cancel()
            running.remove(it.theme)
        }
        publish()
    }

    /** Stops everything, waited on or not; videos already finished stay. */
    fun stopAll() {
        others?.cancel()
        running.values.toList().forEach { it.result.cancel() }
        running.clear()
        publish()
    }
}
