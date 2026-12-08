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
import kotlinx.coroutines.ensureActive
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
): Bitmap {
    val h = width * 16 / 9
    val b = createBitmap(width, h)
    val c = Canvas(b)
    c.scale(width / Timeline.W, h / Timeline.H)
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
    private companion object {
        const val SAMPLE_RATE = 48_000
        const val MIME_VIDEO = MediaFormat.MIMETYPE_VIDEO_AVC
        const val MIME_AUDIO = MediaFormat.MIMETYPE_AUDIO_AAC
    }

    private class Sample(
        val data: ByteArray,
        val pts: Long,
        val flags: Int,
    )

    /** 1080×1920 where the phone's encoder can do it, 720×1280 where it cannot. */
    private fun videoFormat(): MediaFormat {
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        for ((w, h, rate) in listOf(Triple(1080, 1920, 12_000_000), Triple(720, 1280, 6_000_000))) {
            val f = MediaFormat.createVideoFormat(MIME_VIDEO, w, h).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, rate)
                setInteger(MediaFormat.KEY_FRAME_RATE, Timeline.FPS)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            if (list.findEncoderForFormat(f) != null) return f
        }
        error("This phone cannot make H.264 video")
    }

    suspend fun encode(
        scene: YearScene,
        pcm: ShortArray,
        progress: (Float) -> Unit,
    ) {
        val audio = encodeAudio(pcm)
        val vf = videoFormat()
        val w = vf.getInteger(MediaFormat.KEY_WIDTH)
        val h = vf.getInteger(MediaFormat.KEY_HEIGHT)
        val codec = MediaCodec.createEncoderByType(MIME_VIDEO)
        codec.configure(vf, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val input = codec.createInputSurface()
        codec.start()
        val muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var videoTrack = -1
        var started = false
        val info = MediaCodec.BufferInfo()
        val gl = Gl(input, w, h)
        val frame = createBitmap(w, h)
        val canvas = Canvas(frame)
        canvas.scale(w / Timeline.W, h / Timeline.H)

        fun drain(end: Boolean) {
            while (true) {
                val i = codec.dequeueOutputBuffer(info, if (end) 10_000 else 0)
                when {
                    i == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!end) return
                    i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        videoTrack = muxer.addTrack(codec.outputFormat)
                        val audioTrack = muxer.addTrack(audio.first)
                        muxer.start()
                        started = true
                        val ab = MediaCodec.BufferInfo()
                        audio.second.forEach { s ->
                            ab.set(0, s.data.size, s.pts, s.flags)
                            muxer.writeSampleData(audioTrack, ByteBuffer.wrap(s.data), ab)
                        }
                    }
                    i >= 0 -> {
                        val buf = codec.getOutputBuffer(i)!!
                        if ((info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) info.size = 0
                        if (info.size > 0 && started) {
                            buf.position(info.offset)
                            buf.limit(info.offset + info.size)
                            muxer.writeSampleData(videoTrack, buf, info)
                        }
                        codec.releaseOutputBuffer(i, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return
                    }
                }
            }
        }

        try {
            val frames = (Timeline.TOTAL * Timeline.FPS).toInt()
            for (n in 0 until frames) {
                coroutineContext.ensureActive()
                val t = n / Timeline.FPS.toFloat()
                scene.draw(canvas, t)
                gl.draw(frame, n * 1_000_000_000L / Timeline.FPS)
                drain(false)
                if (n % 6 == 0) progress(n / frames.toFloat())
            }
            codec.signalEndOfInputStream()
            drain(true)
            progress(1f)
        } finally {
            runCatching { codec.stop() }
            codec.release()
            gl.release()
            input.release()
            runCatching { if (started) muxer.stop() }
            muxer.release()
            frame.recycle()
        }
    }

    private suspend fun encodeAudio(pcm: ShortArray): Pair<MediaFormat, List<Sample>> {
        val f = MediaFormat.createAudioFormat(MIME_AUDIO, SAMPLE_RATE, 2).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
        }
        val codec = MediaCodec.createEncoderByType(MIME_AUDIO)
        codec.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        val samples = ArrayList<Sample>()
        var format: MediaFormat? = null
        val info = MediaCodec.BufferInfo()
        var pos = 0 // in shorts
        var inputDone = false
        try {
            while (true) {
                coroutineContext.ensureActive()
                if (!inputDone) {
                    val i = codec.dequeueInputBuffer(5_000)
                    if (i >= 0) {
                        val buf = codec.getInputBuffer(i)!!
                        buf.clear()
                        val n = minOf((buf.capacity() / 2) and 1.inv(), pcm.size - pos, 4096)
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
                }
                val o = codec.dequeueOutputBuffer(info, 5_000)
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
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
        } finally {
            runCatching { codec.stop() }
            codec.release()
        }
        return (format ?: codec.outputFormat) to samples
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
