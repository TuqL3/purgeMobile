package com.purge.mobile

import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.opengl.EGL14
import android.opengl.EGLExt
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Surface
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

/** Target settings for one compression. Pure, so the choices are unit-tested. */
data class VideoPlan(
    val width: Int, val height: Int, val rotation: Int, val fps: Int,
    val videoBps: Int, val estimatedBytes: Long, val inputBytes: Long,
) {
    /** Skipped when the copy would keep 80% or more of the original. */
    val worthIt get() = worth(estimatedBytes, inputBytes)
    val savedPercent get() = (100 - estimatedBytes * 100 / inputBytes.coerceAtLeast(1)).toInt().coerceIn(0, 100)

    companion object {
        const val LONG_SIDE = 1280
        const val BPS_720P = 2_500_000
        const val AUDIO_BPS = 128_000

        fun worth(outBytes: Long, inBytes: Long) = outBytes < inBytes * 0.8

        /** [width]×[height] as coded (before rotation); [audioBps] 0 when there is no audio. */
        fun of(width: Int, height: Int, rotation: Int, fps: Int, durationUs: Long, inputBytes: Long, audioBps: Int): VideoPlan {
            require(width > 0 && height > 0 && durationUs > 0) { "Không đọc được kích thước hoặc thời lượng video" }
            val scale = minOf(1.0, LONG_SIDE.toDouble() / maxOf(width, height))
            fun even(v: Int) = ((v * scale).roundToInt() / 2 * 2).coerceAtLeast(2)
            val w = even(width)
            val h = even(height)
            val f = if (fps in 1..240) fps else 30
            // 2.5 Mbps at 1280×720 and 30 fps, scaled by pixels; high frame rates get half again.
            val bps = (BPS_720P.toLong() * w * h / (1280 * 720) * (if (f > 40) 3 else 2) / 2).toInt().coerceAtLeast(200_000)
            val bytes = (bps.toLong() + audioBps) * durationUs / 8_000_000 * 102 / 100 // ~2% container overhead
            return VideoPlan(w, h, ((rotation % 360 + 360) % 360).takeIf { it % 90 == 0 } ?: 0, f, bps, bytes, inputBytes)
        }
    }
}

/**
 * Re-encodes a video to H.264 / AAC MP4 with platform codecs only: extractor → decoder → GL surface →
 * encoder input surface → muxer. The original is only ever read.
 */
object VideoCompressor {
    /** A failure with a message meant for the user; anything else is shown as a generic one. */
    class VideoError(msg: Msg, cause: Throwable? = null) : MsgException(msg, cause)
    private fun fail(msg: Msg): Nothing = throw VideoError(msg)

    private const val AVC = MediaFormat.MIMETYPE_VIDEO_AVC
    private const val AAC = MediaFormat.MIMETYPE_AUDIO_AAC
    private const val TIMEOUT_US = 10_000L

    private class Tracks(val video: Int, val videoFormat: MediaFormat, val audio: Int, val audioFormat: MediaFormat?)

    private fun tracks(ex: MediaExtractor): Tracks {
        var v = -1
        var a = -1
        for (i in 0 until ex.trackCount) {
            val mime = ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
            if (v < 0 && mime.startsWith("video/")) v = i
            if (a < 0 && mime.startsWith("audio/")) a = i
        }
        if (v < 0) fail(Msg("video_err_no_video"))
        return Tracks(v, ex.getTrackFormat(v), a, if (a >= 0) ex.getTrackFormat(a) else null)
    }

    private fun MediaFormat.int(key: String, default: Int) = if (containsKey(key)) getInteger(key) else default

    /** Reads the source and picks the target; throws with a message to show when the file can't be read. */
    fun plan(src: File): VideoPlan {
        val ex = MediaExtractor()
        try {
            ex.setDataSource(src.path)
            val t = tracks(ex)
            val v = t.videoFormat
            val audioBps = t.audioFormat?.let { if (it.getString(MediaFormat.KEY_MIME) == AAC) it.int(MediaFormat.KEY_BIT_RATE, VideoPlan.AUDIO_BPS) else VideoPlan.AUDIO_BPS } ?: 0
            return VideoPlan.of(
                v.int(MediaFormat.KEY_WIDTH, 0), v.int(MediaFormat.KEY_HEIGHT, 0), v.int(MediaFormat.KEY_ROTATION, 0),
                v.int(MediaFormat.KEY_FRAME_RATE, 30), if (v.containsKey(MediaFormat.KEY_DURATION)) v.getLong(MediaFormat.KEY_DURATION) else 0,
                src.length(), audioBps,
            )
        } catch (e: Exception) {
            throw e as? VideoError ?: VideoError(Msg("video_err_read"), e)
        } finally {
            ex.release()
        }
    }

    /**
     * Writes "<name> (nén).mp4" next to [src] (" (1)" when taken) through a hidden temp file, and returns it.
     * Cancelling the coroutine stops and deletes the partial output; so does any failure.
     */
    suspend fun compress(src: File, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val plan = plan(src)
        if (!plan.worthIt) fail(Msg("video_err_small"))
        val dir = src.parentFile ?: fail(Msg("video_err_dir"))
        if (dir.usableSpace < plan.estimatedBytes * 12 / 10) fail(Msg("video_err_space"))
        // Not hidden: if the app dies mid-run, the junk rule (*.tmp untouched > 1 day) cleans it up.
        val tmp = File(dir, "${src.nameWithoutExtension} (nén).mp4.tmp")
        try {
            transcode(src, tmp, plan, onProgress)
            if (!VideoPlan.worth(tmp.length(), src.length())) fail(Msg("video_err_small"))
            runCatching { mvhdTime(src)?.let { setMvhdTime(tmp, it) } } // keep the date the gallery sorts by
            val out = FileOps(emptyList()).freeName(dir, "${src.nameWithoutExtension} (nén).mp4")
            if (!tmp.renameTo(out)) fail(Msg("video_err_save"))
            out.setLastModified(src.lastModified())
            out
        } catch (e: Throwable) {
            tmp.delete()
            if (e is VideoError || e is CancellationException) throw e
            Log.w("Purge", "compress failed: ${src.name}", e)
            throw VideoError(Msg("video_err_compress"), e)
        }
    }

    /** Muxer that holds samples back until every track's format is known (MediaMuxer can't start before). */
    private class Mux(path: String, private val tracks: Int, rotation: Int) {
        val muxer = MediaMuxer(path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).apply { setOrientationHint(rotation) }
        private val ids = IntArray(2) { -1 }
        private var added = 0
        var started = false
            private set
        private val held = ArrayList<Triple<Int, ByteBuffer, MediaCodec.BufferInfo>>()

        fun add(slot: Int, format: MediaFormat) {
            ids[slot] = muxer.addTrack(format)
            if (++added < tracks) return
            muxer.start()
            started = true
            held.forEach { (s, b, i) -> muxer.writeSampleData(ids[s], b, i) }
            held.clear()
        }

        fun write(slot: Int, buf: ByteBuffer, info: MediaCodec.BufferInfo) {
            if (started) return muxer.writeSampleData(ids[slot], buf, info)
            val copy = ByteBuffer.allocate(info.size).put(buf.duplicate().apply { position(info.offset); limit(info.offset + info.size) })
            copy.flip()
            held += Triple(slot, copy, MediaCodec.BufferInfo().apply { set(0, info.size, info.presentationTimeUs, info.flags) })
        }
    }

    /** Copies an encoder's output to [mux]; true once it has sent end of stream. */
    private fun drain(codec: MediaCodec, mux: Mux, slot: Int, info: MediaCodec.BufferInfo): Boolean {
        while (true) {
            val o = codec.dequeueOutputBuffer(info, 0)
            when {
                o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> mux.add(slot, codec.outputFormat)
                o < 0 -> return false
                else -> {
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0) mux.write(slot, codec.getOutputBuffer(o)!!, info)
                    codec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return true
                }
            }
        }
    }

    /** Feeds one sample from [ex] into [codec]; true once end of stream was queued. */
    private fun feed(ex: MediaExtractor, codec: MediaCodec): Boolean {
        val i = codec.dequeueInputBuffer(TIMEOUT_US)
        if (i < 0) return false
        val n = ex.readSampleData(codec.getInputBuffer(i)!!, 0)
        if (n < 0) {
            codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            return true
        }
        codec.queueInputBuffer(i, 0, n, ex.sampleTime, 0)
        ex.advance()
        return false
    }

    /** The best matching decoder; the strict match rejects some files over metadata (level, bitrate), so fall back by type. */
    private fun decoderFor(format: MediaFormat): MediaCodec {
        val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
        val name = MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(format)
        return runCatching { if (name != null) MediaCodec.createByCodecName(name) else MediaCodec.createDecoderByType(mime) }
            .getOrElse { fail(Msg("video_err_decode", mime.substringAfter('/'))) }
    }

    private suspend fun transcode(src: File, out: File, plan: VideoPlan, onProgress: (Float) -> Unit) {
        val cleanup = ArrayList<() -> Unit>() // releases, run in reverse order; failures there are ignored
        try {
            val vex = MediaExtractor().also { cleanup += it::release }
            vex.setDataSource(src.path)
            val t = tracks(vex)
            vex.selectTrack(t.video)
            val durationUs = t.videoFormat.getLong(MediaFormat.KEY_DURATION)
            val passAudio = t.audioFormat?.getString(MediaFormat.KEY_MIME) == AAC
            val mux = Mux(out.path, if (t.audioFormat != null) 2 else 1, plan.rotation)
            cleanup += mux.muxer::release

            // Video: decoder renders into a SurfaceTexture, GL draws it scaled onto the encoder's input surface.
            val encoder = MediaCodec.createEncoderByType(AVC).also { cleanup += it::release }
            encoder.configure(
                MediaFormat.createVideoFormat(AVC, plan.width, plan.height).apply {
                    setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                    setInteger(MediaFormat.KEY_BIT_RATE, plan.videoBps)
                    setInteger(MediaFormat.KEY_FRAME_RATE, plan.fps)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
                },
                null, null, MediaCodec.CONFIGURE_FLAG_ENCODE,
            )
            val gl = Gl(encoder.createInputSurface(), plan.width, plan.height).also { cleanup += it::release }
            encoder.start()
            // Rotation goes into the MP4 header, so the decoder must not rotate the frames as well.
            val vFormat = t.videoFormat.apply { setInteger(MediaFormat.KEY_ROTATION, 0) }
            val decoder = decoderFor(vFormat).also { cleanup += it::release }
            decoder.configure(vFormat, gl.surface, null, 0)
            decoder.start()

            val audio = t.audioFormat?.let { f ->
                val aex = MediaExtractor().also { cleanup += it::release }
                aex.setDataSource(src.path)
                aex.selectTrack(t.audio)
                if (passAudio) PassAudio(aex, f, mux) else AacAudio(aex, f, mux, cleanup)
            }

            val vInfo = MediaCodec.BufferInfo()
            val eInfo = MediaCodec.BufferInfo()
            var inDone = false
            var decDone = false
            var videoDone = false
            var videoUs = 0L
            while (!videoDone || audio?.done == false) {
                coroutineContext.ensureActive()
                if (!videoDone) {
                    if (!inDone) inDone = feed(vex, decoder)
                    if (!decDone) {
                        val o = decoder.dequeueOutputBuffer(vInfo, TIMEOUT_US)
                        if (o >= 0) {
                            val render = vInfo.size > 0
                            decoder.releaseOutputBuffer(o, render)
                            if (render) {
                                gl.awaitFrame()
                                gl.draw(vInfo.presentationTimeUs * 1000)
                                videoUs = vInfo.presentationTimeUs
                                onProgress((videoUs.toFloat() / durationUs).coerceIn(0f, 1f))
                            }
                            if (vInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                encoder.signalEndOfInputStream()
                                decDone = true
                            }
                        }
                    }
                    videoDone = drain(encoder, mux, 0, eInfo)
                }
                // Audio follows the video clock so the file stays interleaved and few samples wait in memory.
                if (audio != null && !audio.done && (videoDone || audio.us <= videoUs)) audio.step()
            }
            mux.muxer.stop() // throws when nothing was written: the file is not usable
            onProgress(1f)
        } finally {
            cleanup.asReversed().forEach { runCatching(it) }
        }
    }

    private abstract class Audio {
        var done = false
        var us = 0L
        abstract fun step()
    }

    /** AAC is copied sample by sample, no re-encode. */
    private class PassAudio(private val ex: MediaExtractor, format: MediaFormat, private val mux: Mux) : Audio() {
        private val buf = ByteBuffer.allocateDirect(format.int(MediaFormat.KEY_MAX_INPUT_SIZE, 256 * 1024).coerceAtLeast(64 * 1024))
        private val info = MediaCodec.BufferInfo()

        init { mux.add(1, format) }

        override fun step() {
            val n = ex.readSampleData(buf, 0)
            if (n < 0) { done = true; return }
            us = ex.sampleTime
            info.set(0, n, us, if (ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
            mux.write(1, buf, info)
            ex.advance()
        }
    }

    /** Other audio (Opus, AMR, AC-3…) is decoded to PCM and re-encoded as AAC 128 kbps. */
    private class AacAudio(private val ex: MediaExtractor, format: MediaFormat, private val mux: Mux, private val cleanup: MutableList<() -> Unit>) : Audio() {
        private val decoder = decoderFor(format).also { cleanup += it::release; it.configure(format, null, null, 0); it.start() }
        private var encoder: MediaCodec? = null
        private val dInfo = MediaCodec.BufferInfo()
        private val eInfo = MediaCodec.BufferInfo()
        private var inDone = false
        private var decDone = false
        private var pending = -1 // decoder output buffer being copied into the encoder
        private var pos = 0
        private var end = 0
        private var start = 0

        /** Configured from the decoder's real output (sample rate, channels), known once it has produced PCM. */
        private fun encoder(): MediaCodec = encoder ?: run {
            val pcm = decoder.outputFormat
            MediaCodec.createEncoderByType(AAC).also { e ->
                encoder = e
                cleanup += e::release
                e.configure(
                    MediaFormat.createAudioFormat(AAC, pcm.getInteger(MediaFormat.KEY_SAMPLE_RATE), pcm.getInteger(MediaFormat.KEY_CHANNEL_COUNT)).apply {
                        setInteger(MediaFormat.KEY_BIT_RATE, VideoPlan.AUDIO_BPS)
                        setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    },
                    null, null, MediaCodec.CONFIGURE_FLAG_ENCODE,
                )
                e.start()
            }
        }

        override fun step() {
            if (!inDone) inDone = feed(ex, decoder)
            if (pending < 0 && !decDone) {
                val o = decoder.dequeueOutputBuffer(dInfo, TIMEOUT_US)
                if (o >= 0) {
                    pending = o
                    start = dInfo.offset
                    pos = start
                    end = dInfo.offset + dInfo.size
                }
            }
            if (pending >= 0) {
                val enc = encoder()
                val i = enc.dequeueInputBuffer(TIMEOUT_US)
                if (i >= 0) {
                    val dst = enc.getInputBuffer(i)!!
                    val n = minOf(dst.remaining(), end - pos)
                    dst.put(decoder.getOutputBuffer(pending)!!.duplicate().apply { position(pos); limit(pos + n) })
                    val pcm = decoder.outputFormat
                    val frameBytes = 2 * pcm.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    val pts = dInfo.presentationTimeUs + (pos - start) / frameBytes * 1_000_000L / pcm.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    pos += n
                    val last = pos >= end
                    val eos = last && dInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    enc.queueInputBuffer(i, 0, n, pts, if (eos) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                    us = pts
                    if (last) {
                        decoder.releaseOutputBuffer(pending, false)
                        pending = -1
                        decDone = eos
                    }
                }
            }
            encoder?.let { done = drain(it, mux, 1, eInfo) }
        }
    }

    /** EGL context on the encoder's input surface, and a SurfaceTexture the decoder renders into. */
    private class Gl(private val encoderSurface: Surface, private val width: Int, private val height: Int) {
        private val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        private val context: android.opengl.EGLContext
        private val eglSurface: android.opengl.EGLSurface
        private val program: Int
        private val thread = HandlerThread("purge-frames").apply { start() }
        private val texture: SurfaceTexture
        val surface: Surface
        private val lock = Object()
        private var frameReady = false
        private val matrix = FloatArray(16)
        private val quad = ByteBuffer.allocateDirect(16 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            .put(floatArrayOf(-1f, -1f, 0f, 0f, 1f, -1f, 1f, 0f, -1f, 1f, 0f, 1f, 1f, 1f, 1f, 1f)).apply { position(0) }

        init {
            val v = IntArray(2)
            check(EGL14.eglInitialize(display, v, 0, v, 1)) { "EGL init failed" }
            val configs = arrayOfNulls<android.opengl.EGLConfig>(1)
            val n = IntArray(1)
            val attrs = intArrayOf(
                // RGBA8888: without alpha a 24-bit config can be picked, which the encoder misreads as 4 bytes a pixel.
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGLExt.EGL_RECORDABLE_ANDROID, 1, EGL14.EGL_NONE,
            )
            check(EGL14.eglChooseConfig(display, attrs, 0, configs, 0, 1, n, 0) && n[0] > 0) { "no EGL config" }
            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
            eglSurface = EGL14.eglCreateWindowSurface(display, configs[0], encoderSurface, intArrayOf(EGL14.EGL_NONE), 0)
            check(EGL14.eglMakeCurrent(display, eglSurface, eglSurface, context)) { "eglMakeCurrent failed" }
            program = GLES20.glCreateProgram()
            for ((type, code) in listOf(GLES20.GL_VERTEX_SHADER to VERTEX, GLES20.GL_FRAGMENT_SHADER to FRAGMENT)) {
                val s = GLES20.glCreateShader(type)
                GLES20.glShaderSource(s, code)
                GLES20.glCompileShader(s)
                GLES20.glAttachShader(program, s)
            }
            GLES20.glLinkProgram(program)
            val ok = IntArray(1)
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, ok, 0)
            check(ok[0] == GLES20.GL_TRUE) { "GL link failed: ${GLES20.glGetProgramInfoLog(program)}" }
            val tex = IntArray(1)
            GLES20.glGenTextures(1, tex, 0)
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, tex[0])
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            texture = SurfaceTexture(tex[0])
            texture.setOnFrameAvailableListener({ synchronized(lock) { frameReady = true; lock.notifyAll() } }, Handler(thread.looper))
            surface = Surface(texture)
        }

        fun awaitFrame() {
            synchronized(lock) {
                val deadline = System.currentTimeMillis() + 5000
                while (!frameReady) {
                    val left = deadline - System.currentTimeMillis()
                    check(left > 0) { "Bộ giải mã không trả khung hình" }
                    lock.wait(left)
                }
                frameReady = false
            }
            texture.updateTexImage()
        }

        fun draw(ptsNs: Long) {
            texture.getTransformMatrix(matrix)
            GLES20.glViewport(0, 0, width, height)
            GLES20.glUseProgram(program)
            val pos = GLES20.glGetAttribLocation(program, "aPos")
            val uv = GLES20.glGetAttribLocation(program, "aUv")
            quad.position(0)
            GLES20.glVertexAttribPointer(pos, 2, GLES20.GL_FLOAT, false, 16, quad)
            quad.position(2)
            GLES20.glVertexAttribPointer(uv, 2, GLES20.GL_FLOAT, false, 16, quad)
            GLES20.glEnableVertexAttribArray(pos)
            GLES20.glEnableVertexAttribArray(uv)
            GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "uTex"), 1, false, matrix, 0)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            EGLExt.eglPresentationTimeANDROID(display, eglSurface, ptsNs)
            check(EGL14.eglSwapBuffers(display, eglSurface)) { "eglSwapBuffers failed" }
        }

        fun release() {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(display, eglSurface)
            EGL14.eglDestroyContext(display, context)
            EGL14.eglReleaseThread()
            EGL14.eglTerminate(display)
            surface.release()
            texture.release()
            encoderSurface.release()
            thread.quitSafely()
        }

        companion object {
            const val VERTEX = "uniform mat4 uTex; attribute vec4 aPos; attribute vec4 aUv; varying vec2 vUv;\n" +
                "void main() { gl_Position = aPos; vUv = (uTex * aUv).xy; }"
            const val FRAGMENT = "#extension GL_OES_EGL_image_external : require\nprecision mediump float;\n" +
                "varying vec2 vUv; uniform samplerExternalOES sTex;\nvoid main() { gl_FragColor = texture2D(sTex, vUv); }"
        }
    }
}

// ---------- MP4 creation time ----------
// MediaMuxer stamps "now" into the movie header, which makes the copy jump to today in the gallery.
// shortcut: only the top-level moov/mvhd time is copied (track headers keep "now"); MP4/MOV sources only.

/** Offset of the creation time inside mvhd and whether it is 64-bit, or null when the file has none. */
private fun mvhdField(f: RandomAccessFile): Pair<Long, Boolean>? {
    fun box(start: Long, end: Long, type: String): Pair<Long, Long>? { // (content start, box end)
        var p = start
        while (p + 8 <= end) {
            f.seek(p)
            var size = f.readInt().toLong() and 0xffffffffL
            val t = ByteArray(4).also { f.readFully(it) }.toString(Charsets.US_ASCII)
            var header = 8L
            if (size == 1L) { size = f.readLong(); header = 16 }
            if (size == 0L) size = end - p
            if (size < header) return null
            if (t == type) return p + header to p + size
            p += size
        }
        return null
    }
    val (moov, moovEnd) = box(0, f.length(), "moov") ?: return null
    val (mvhd, _) = box(moov, moovEnd, "mvhd") ?: return null
    f.seek(mvhd)
    return mvhd + 4 to (f.readUnsignedByte() == 1) // after version + flags
}

/** Seconds since 1904 from the movie header, or null. */
internal fun mvhdTime(file: File): Long? = RandomAccessFile(file, "r").use { f ->
    val (at, wide) = mvhdField(f) ?: return null
    f.seek(at)
    (if (wide) f.readLong() else f.readInt().toLong() and 0xffffffffL).takeIf { it > 0 }
}

/** Sets creation and modification time of the movie header. */
internal fun setMvhdTime(file: File, time: Long) {
    RandomAccessFile(file, "rw").use { f ->
        val (at, wide) = mvhdField(f) ?: return
        f.seek(at)
        repeat(2) { if (wide) f.writeLong(time) else f.writeInt(time.toInt()) }
    }
}

// ---------- UI ----------

/** "Nén video" row in the details sheet: the estimate first, then [onCompress] starts it. Only for big videos. */
@Composable
fun CompressAction(item: Item, onCompress: () -> Unit) {
    if (kindOf(item) != FileKind.VIDEO || item.size < Rules.LARGE_BYTES) return
    val ctx = LocalContext.current
    val plan by produceState<Result<VideoPlan>?>(null, item.path) {
        value = withContext(Dispatchers.IO) { runCatching { VideoCompressor.plan(File(item.path)) } }
    }
    val p = plan?.getOrNull()
    Spacer(Modifier.height(12.dp))
    Card(onClick = onCompress, enabled = p?.worthIt == true, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Compress, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(stringResource(R.string.video_compress), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    when {
                        plan == null -> stringResource(R.string.video_estimating)
                        p == null -> (plan?.exceptionOrNull()?.msgOr(Msg("video_err_read")) ?: Msg("video_err_read")).text()
                        !p.worthIt -> stringResource(R.string.video_err_small)
                        else -> stringResource(R.string.video_estimate, ctx.fmt(p.estimatedBytes), p.savedPercent, minOf(p.width, p.height))
                    },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Result of one compression: [out] on success, else [error]. */
data class Compressed(val original: Item, val out: File?, val outBytes: Long, val error: Msg?)

/** Result card after compressing: old → new size, and the original can go to the trash. */
@Composable
fun CompressedDialog(r: Compressed, trashOriginal: () -> Unit, dismiss: () -> Unit) {
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = dismiss,
        icon = { Icon(Icons.Outlined.Compress, null) },
        title = { Text(stringResource(if (r.out != null) R.string.video_done_title else R.string.video_fail_title)) },
        text = {
            if (r.out == null) Text((r.error ?: Msg("err_video_generic")).text())
            else Column {
                Text("${ctx.fmt(r.original.size)} → ${ctx.fmt(r.outBytes)}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.video_reduced, (100 - r.outBytes * 100 / r.original.size.coerceAtLeast(1)).coerceIn(0, 100), r.out.name), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.video_original_kept, Trash.KEEP_DAYS),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            if (r.out != null) Button(shapes = ButtonDefaults.shapes(), onClick = trashOriginal) { Text(stringResource(R.string.video_trash_original)) }
            else TextButton(onClick = dismiss) { Text(stringResource(R.string.common_close)) }
        },
        dismissButton = { if (r.out != null) TextButton(onClick = dismiss) { Text(stringResource(R.string.video_keep_both)) } },
    )
}
