/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped.share

import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import android.view.Surface
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext

internal interface YearScene {
    fun draw(
        c: Canvas,
        t: Float,
    )
}

internal fun sceneFor(
    theme: YearVideoTheme,
    data: YearVideoData,
    fonts: VideoFonts,
): YearScene =
    when (theme) {
        YearVideoTheme.VINYL -> VinylScene(data, fonts)
        YearVideoTheme.NEON -> NeonScene(data, fonts)
        YearVideoTheme.PAPER -> PaperScene(data, fonts)
    }

/** One frame of a theme as a picture, for the theme picker. */
internal fun YearScene.still(
    t: Float,
    width: Int,
    frameH: Float = Timeline.H,
): Bitmap {
    val h = (width * frameH / Timeline.W).toInt()
    val b = createBitmap(width, h)
    val c = Canvas(b)
    c.scale(width / Timeline.W, h / frameH)
    draw(c, t)
    return b
}

/**
 * Writes the video: frames drawn on a Canvas, uploaded to a texture and drawn onto the H.264
 * encoder's surface with an exact presentation time each (so drawing speed never changes the
 * video's speed); the soundtrack is encoded to AAC first and both go into one MP4.
 */
internal class YearVideoEncoder(
    private val out: File,
) {
    companion object {
        private const val SAMPLE_RATE = 48_000

        /** The last soundtrack encoded, kept for the next look made from the same songs. */
        @Volatile private var lastAudio: Pair<ShortArray, Pair<MediaFormat, List<Sample>>>? = null

        fun forgetAudio() {
            lastAudio = null
        }

        private const val MIME_VIDEO = MediaFormat.MIMETYPE_VIDEO_AVC
        private const val MIME_AUDIO = MediaFormat.MIMETYPE_AUDIO_AAC
    }

    private class Sample(
        val data: ByteArray,
        val pts: Long,
        val flags: Int,
    )

    /**
     * [height] lines where the phone's encoder can do it, smaller where it cannot; a feed (4:5)
     * or square frame as wide as the tall one would be, in sizes encoders take. Also gives the
     * encoder that said yes to that size, when one did.
     */
    private fun videoFormat(
        height: Int,
        frameH: Float,
    ): Pair<MediaFormat, String> {
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        // Sides in steps of 16, which every encoder takes (540 is not); 1080 is the one exception,
        // the standard size every H.264 encoder is built for.
        val tall = listOf(Triple(1080, 1920, 8_000_000), Triple(720, 1280, 5_000_000), Triple(544, 960, 3_000_000))
        val sizes =
            when {
                frameH >= Timeline.H -> tall
                frameH > Timeline.W -> listOf(Triple(1088, 1360, 7_000_000), Triple(704, 880, 4_000_000), Triple(512, 640, 2_500_000))
                else -> listOf(Triple(1080, 1080, 6_000_000), Triple(720, 720, 3_500_000), Triple(544, 544, 2_000_000))
            }
        val widest = height * 9 / 16 + 8
        for ((w, h, rate) in sizes.filter { it.first <= widest }) {
            val f = MediaFormat.createVideoFormat(MIME_VIDEO, w, h).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, rate)
                setInteger(MediaFormat.KEY_FRAME_RATE, Timeline.FPS)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
            }
            list.findEncoderForFormat(f)?.let { return f to it }
        }
        error("This phone cannot make H.264 video")
    }

    /**
     * Frames are drawn by several workers at once, each with its own copy of the scene from
     * [newScene] (a scene keeps caches and paints that are not safe to share), while this one
     * thread hands them to the encoder in order. All GL and codec calls stay on that one thread,
     * which owns the GL context.
     */
    suspend fun encode(
        newScene: () -> YearScene,
        pcm: ShortArray,
        workers: Int,
        height: Int,
        progress: (Float) -> Unit,
        onFrame: (Bitmap) -> Unit = {},
        seconds: Float = Timeline.TOTAL,
        frameH: Float = Timeline.H,
    ) {
        val started = System.nanoTime()
        // The soundtrack is the same for every look: encoded once, then reused.
        val audio = lastAudio?.takeIf { it.first === pcm }?.second ?: encodeAudio(pcm).also { lastAudio = pcm to it }
        YearVideoTimes.note("audio ready in ${YearVideoTimes.ms(started)} ms")
        val glThread = Executors.newSingleThreadExecutor { r -> Thread(r, "YearVideoGL") }.asCoroutineDispatcher()
        try {
            withContext(glThread) { encodeFrames(newScene, audio, workers.coerceAtLeast(1), height, progress, onFrame, seconds, frameH) }
        } finally {
            glThread.close()
        }
    }

    private class Frame(
        val bitmap: Bitmap,
        val canvas: Canvas,
    )

    private suspend fun encodeFrames(
        newScene: () -> YearScene,
        audio: Pair<MediaFormat, List<Sample>>,
        workers: Int,
        height: Int,
        progress: (Float) -> Unit,
        onFrame: (Bitmap) -> Unit,
        seconds: Float,
        frameH: Float,
    ) {
        val (vf, name) = videoFormat(height, frameH)
        val w = vf.getInteger(MediaFormat.KEY_WIDTH)
        val h = vf.getInteger(MediaFormat.KEY_HEIGHT)
        // The encoder that said yes to this size, not just the first H.264 one, which may not take it.
        val codec = runCatching { MediaCodec.createByCodecName(name) }.getOrNull() ?: MediaCodec.createEncoderByType(MIME_VIDEO)
        // Everything made from here on is let go on the way out, whatever fails part way.
        var input: Surface? = null
        var muxer: MediaMuxer? = null
        var gl: Gl? = null
        var started = false
        // Canvases to draw on, shared by the workers (see the pool below).
        val made = ArrayList<Frame>()
        try {
            codec.configure(vf, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val surface = codec.createInputSurface().also { input = it }
            codec.start()
            val mx = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).also { muxer = it }
            var videoTrack = -1
            val info = MediaCodec.BufferInfo()
            val g = Gl(surface, w, h).also { gl = it }
            fun newFrame(): Frame {
                val bitmap = createBitmap(w, h)
                val canvas = Canvas(bitmap).apply { scale(w / Timeline.W, h / frameH) }
                return Frame(bitmap, canvas).also { made += it }
            }

            fun drain(end: Boolean) {
                while (true) {
                    val i = codec.dequeueOutputBuffer(info, if (end) 10_000 else 0)
                    when {
                        i == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!end) return
                        i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            videoTrack = mx.addTrack(codec.outputFormat)
                            val audioTrack = mx.addTrack(audio.first)
                            mx.start()
                            started = true
                            val ab = MediaCodec.BufferInfo()
                            audio.second.forEach { s ->
                                ab.set(0, s.data.size, s.pts, s.flags)
                                mx.writeSampleData(audioTrack, ByteBuffer.wrap(s.data), ab)
                            }
                        }
                        i >= 0 -> {
                            val buf = codec.getOutputBuffer(i)!!
                            if ((info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) info.size = 0
                            if (info.size > 0 && started) {
                                buf.position(info.offset)
                                buf.limit(info.offset + info.size)
                                mx.writeSampleData(videoTrack, buf, info)
                            }
                            codec.releaseOutputBuffer(i, false)
                            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return
                        }
                    }
                }
            }

            val frames = (seconds * Timeline.FPS).toInt()
            val drawStart = System.nanoTime()
            val drawNanos = java.util.concurrent.atomic.AtomicLong()
            var waitNanos = 0L
            var glNanos = 0L
            coroutineScope {
                // Whoever is free draws the next frame, so fast cores draw more than slow ones
                // (dealing frames out in turn made every worker wait for the slowest). A worker
                // takes a canvas before its frame number, so the frame waited on always has one.
                val pool = Channel<Frame>(capacity = workers + 2)
                repeat(workers + 2) { pool.trySend(newFrame()) }
                val drawn = Channel<Pair<Int, Frame>>(capacity = Channel.UNLIMITED)
                val next = java.util.concurrent.atomic.AtomicInteger(0)
                repeat(workers) {
                    launch(Dispatchers.Default) {
                        val scene = newScene()
                        while (true) {
                            val f = pool.receive()
                            val n = next.getAndIncrement()
                            if (n >= frames) {
                                pool.send(f)
                                break
                            }
                            val t0 = System.nanoTime()
                            scene.draw(f.canvas, n / Timeline.FPS.toFloat())
                            drawNanos.addAndGet(System.nanoTime() - t0)
                            drawn.send(n to f)
                        }
                    }
                }
                // In order. Resuming after a wait comes back to this same single thread, so the GL
                // context is always the current one.
                val early = HashMap<Int, Frame>()
                for (n in 0 until frames) {
                    coroutineContext.ensureActive()
                    val w0 = System.nanoTime()
                    while (n !in early) {
                        val (k, f) = drawn.receive()
                        early[k] = f
                    }
                    val f = early.remove(n)!!
                    val g0 = System.nanoTime()
                    waitNanos += g0 - w0
                    g.draw(f.bitmap, n * 1_000_000_000L / Timeline.FPS)
                    // Twice a second, a small copy for the screen to show the video taking shape.
                    if (n % 15 == 0) runCatching { onFrame(f.bitmap.scale(f.bitmap.width / 4, f.bitmap.height / 4)) }
                    pool.send(f)
                    drain(false)
                    glNanos += System.nanoTime() - g0
                    if (n % 6 == 0) progress(n / frames.toFloat())
                }
            }
            codec.signalEndOfInputStream()
            drain(true)
            // Closed here, not only on the way out: a file the muxer could not finish must fail
            // the video, never be kept as done.
            check(started) { "The encoder gave no video" }
            started = false
            mx.stop()
            progress(1f)
            YearVideoTimes.note(
                "frames ${w}x$h, $workers workers: ${YearVideoTimes.ms(drawStart)} ms in all; drawing ${drawNanos.get() / 1_000_000 / (frames)} ms a frame, " +
                    "upload and encode ${glNanos / 1_000_000 / frames} ms a frame, waiting for frames ${waitNanos / 1_000_000} ms",
            )
        } finally {
            runCatching { codec.stop() }
            codec.release()
            runCatching { gl?.release() }
            input?.release()
            runCatching { if (started) muxer?.stop() }
            muxer?.release()
            made.forEach { it.bitmap.recycle() }
        }
    }

    private suspend fun encodeAudio(pcm: ShortArray): Pair<MediaFormat, List<Sample>> {
        val f = MediaFormat.createAudioFormat(MIME_AUDIO, SAMPLE_RATE, 2).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
        }
        val codec = MediaCodec.createEncoderByType(MIME_AUDIO)
        val samples = ArrayList<Sample>()
        var format: MediaFormat? = null
        val info = MediaCodec.BufferInfo()
        var pos = 0 // in shorts
        var inputDone = false
        try {
            // Inside the try, so a codec that will not start is still let go.
            codec.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            // Feed every free input, then take every finished output, and only wait (briefly)
            // when neither moved. Waiting 5 ms after each small piece took about 6 s for 30 s.
            encode@ while (true) {
                coroutineContext.ensureActive()
                var moved = false
                while (!inputDone) {
                    val i = codec.dequeueInputBuffer(0)
                    if (i < 0) break
                    moved = true
                    val buf = codec.getInputBuffer(i)!!
                    buf.clear()
                    val n = minOf((buf.capacity() / 2) and 3.inv(), pcm.size - pos)
                    val pts = (pos / 2).toLong() * 1_000_000L / SAMPLE_RATE
                    if (n <= 0) {
                        codec.queueInputBuffer(i, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        buf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(pcm, pos, n)
                        codec.queueInputBuffer(i, 0, n * 2, pts, 0)
                        pos += n
                    }
                }
                var wait = if (moved) 0L else 2_000L
                while (true) {
                    val o = codec.dequeueOutputBuffer(info, wait)
                    wait = 0L
                    if (o == MediaCodec.INFO_TRY_AGAIN_LATER) break
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        format = codec.outputFormat
                    } else if (o >= 0) {
                        val b = codec.getOutputBuffer(o)!!
                        if (info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            val bytes = ByteArray(info.size)
                            b.position(info.offset)
                            b.get(bytes)
                            samples += Sample(bytes, info.presentationTimeUs, info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM.inv())
                        }
                        codec.releaseOutputBuffer(o, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break@encode
                    }
                }
            }
            // Read before the codec is let go: its format can't be asked for after.
            return (format ?: codec.outputFormat) to samples
        } finally {
            runCatching { codec.stop() }
            codec.release()
        }
    }

    /** The smallest GL needed: one texture, one quad, drawn onto the encoder's surface. */
    private class Gl(
        surface: Surface,
        private val w: Int,
        private val h: Int,
    ) {
        private val display: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        private val context: EGLContext
        private val eglSurface: EGLSurface
        private val program: Int
        private val tex: Int
        private var uploaded = false
        private val quad =
            ByteBuffer.allocateDirect(16 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                // x, y, s, t — bitmap row 0 is the top of the picture
                put(floatArrayOf(-1f, -1f, 0f, 1f, 1f, -1f, 1f, 1f, -1f, 1f, 0f, 0f, 1f, 1f, 1f, 0f))
                position(0)
            }

        init {
            val v = IntArray(2)
            check(EGL14.eglInitialize(display, v, 0, v, 1)) { "EGL init failed" }
            try {
                val attribs = intArrayOf(
                    EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, 0x3142, 1, // EGL_RECORDABLE_ANDROID
                    EGL14.EGL_NONE,
                )
                val configs = arrayOfNulls<EGLConfig>(1)
                val num = IntArray(1)
                check(EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, num, 0) && num[0] > 0) { "No EGL config" }
                context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
                eglSurface = EGL14.eglCreateWindowSurface(display, configs[0], surface, intArrayOf(EGL14.EGL_NONE), 0)
                check(EGL14.eglMakeCurrent(display, eglSurface, eglSurface, context)) { "EGL make current failed" }
                program = link(
                    "attribute vec4 p; attribute vec2 c; varying vec2 v; void main(){gl_Position=p;v=c;}",
                    "precision mediump float; varying vec2 v; uniform sampler2D s; void main(){gl_FragColor=texture2D(s,v);}",
                )
                val t = IntArray(1)
                GLES20.glGenTextures(1, t, 0)
                tex = t[0]
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            } catch (e: Throwable) {
                // Set up part way: let go of what was made (terminating frees the context and surface).
                runCatching {
                    EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                    EGL14.eglReleaseThread()
                    EGL14.eglTerminate(display)
                }
                throw e
            }
        }

        private fun shader(
            type: Int,
            src: String,
        ): Int =
            GLES20.glCreateShader(type).also {
                GLES20.glShaderSource(it, src)
                GLES20.glCompileShader(it)
            }

        private fun link(
            vs: String,
            fs: String,
        ): Int =
            GLES20.glCreateProgram().also {
                GLES20.glAttachShader(it, shader(GLES20.GL_VERTEX_SHADER, vs))
                GLES20.glAttachShader(it, shader(GLES20.GL_FRAGMENT_SHADER, fs))
                GLES20.glLinkProgram(it)
            }

        fun draw(
            bitmap: Bitmap,
            ptsNs: Long,
        ) {
            GLES20.glViewport(0, 0, w, h)
            GLES20.glUseProgram(program)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
            if (!uploaded) {
                GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
                uploaded = true
            } else {
                GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, bitmap)
            }
            val p = GLES20.glGetAttribLocation(program, "p")
            val c = GLES20.glGetAttribLocation(program, "c")
            quad.position(0)
            GLES20.glVertexAttribPointer(p, 2, GLES20.GL_FLOAT, false, 16, quad)
            GLES20.glEnableVertexAttribArray(p)
            quad.position(2)
            GLES20.glVertexAttribPointer(c, 2, GLES20.GL_FLOAT, false, 16, quad)
            GLES20.glEnableVertexAttribArray(c)
            GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "s"), 0)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            EGLExt.eglPresentationTimeANDROID(display, eglSurface, ptsNs)
            EGL14.eglSwapBuffers(display, eglSurface)
        }

        fun release() {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(display, eglSurface)
            EGL14.eglDestroyContext(display, context)
            EGL14.eglReleaseThread()
            EGL14.eglTerminate(display)
        }
    }
}
