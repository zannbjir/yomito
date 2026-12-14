package org.koitharu.kotatsu.studio.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLExt
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import android.view.Surface
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koitharu.kotatsu.studio.model.StudioDoc
import org.koitharu.kotatsu.studio.motion.StudioClock
import org.koitharu.kotatsu.studio.render.YomitoGlassRenderer
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * 30fps H.264 MP4 export.
 *
 * The encoder writes into an input [Surface], which only accepts GPU rendering: every frame is
 * therefore drawn with the Canvas renderer into a software bitmap, uploaded as a GL texture and
 * drawn as a full-screen quad into the encoder surface. The EGL boilerplate lives here; the
 * scene itself stays a pure Canvas renderer, shared with the preview and the PNG export.
 *
 * With an audio track, the video is encoded first, the audio second, and the two are merged at
 * the end ([AudioTrackMuxer.merge]): [MediaMuxer] needs every track added before it starts, which
 * one-pass interleaving would not allow.
 */
class VideoExporter(
	private val doc: StudioDoc,
	private val scene: YomitoGlassRenderer.PreparedScene,
	private val outputFile: File,
	private val audioUri: Uri? = null,
	private val context: android.content.Context? = null,
	private val onProgress: (Float) -> Unit = {},
	private val isCancelled: () -> Boolean = { false },
) {

	/** Runs the whole export off the main thread and returns the finished MP4 file. */
	suspend fun export(): File = withContext(Dispatchers.Default) {
		val videoFile = File(outputFile.parentFile, outputFile.nameWithoutExtension + ".video.mp4")
		val audioFile = File(outputFile.parentFile, outputFile.nameWithoutExtension + ".audio.m4a")
		try {
			encodeVideo(videoFile)
			if (audioUri != null && context != null) {
				onProgress(0.9f)
				val hasAudio = AudioTrackMuxer(context).export(
					uri = audioUri,
					durationMs = doc.durationSec * 1000L,
					outputFile = audioFile,
					isCancelled = isCancelled,
				)
				if (hasAudio) {
					AudioTrackMuxer.merge(videoFile, audioFile, outputFile)
				} else {
					videoFile.copyTo(outputFile, overwrite = true)
				}
			} else {
				videoFile.copyTo(outputFile, overwrite = true)
			}
			onProgress(1f)
			outputFile
		} finally {
			videoFile.delete()
			audioFile.delete()
		}
	}

	private fun encodeVideo(videoFile: File) {
		val width = doc.shape.width
		val height = doc.shape.height
		val fps = FPS
		val totalFrames = doc.durationSec * fps
		val muxer = MediaMuxer(videoFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
		val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
		var trackIndex = -1
		var muxerStarted = false
		val bufferInfo = MediaCodec.BufferInfo()
		try {
			val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
				setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
				setInteger(MediaFormat.KEY_BIT_RATE, BITRATE)
				setInteger(MediaFormat.KEY_FRAME_RATE, fps)
				setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
			}
			encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
			val inputSurface = encoder.createInputSurface()
			encoder.start()

			val gl = GLFrameRenderer(inputSurface, width, height)
			val frameBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
			val frameCanvas = Canvas(frameBitmap)
			try {
				for (frameIndex in 0 until totalFrames) {
					if (isCancelled()) throw CancellationException("Export cancelled")
					val t = frameIndex / fps.toFloat()
					scene.draw(frameCanvas, StudioClock.frame(t, doc.shape, doc.motion), doc, doc.cardOffsets)
					gl.drawFrame(frameBitmap, frameIndex * 1_000_000_000L / fps)
					val drained = drain(encoder, muxer, bufferInfo, trackIndex, muxerStarted)
					trackIndex = drained.first
					muxerStarted = drained.second
					onProgress(frameIndex / totalFrames.toFloat() * 0.9f)
				}
				encoder.signalEndOfInputStream()
				val drained = drain(encoder, muxer, bufferInfo, trackIndex, muxerStarted, endOfStream = true)
				trackIndex = drained.first
				muxerStarted = drained.second
			} finally {
				gl.release()
				frameBitmap.recycle()
			}
			encoder.stop()
			encoder.release()
			if (muxerStarted) {
				muxer.stop()
			}
		} catch (e: Throwable) {
			runCatching { encoder.stop() }
			runCatching { encoder.release() }
			runCatching { muxer.stop() }
			videoFile.delete()
			throw e
		} finally {
			runCatching { muxer.release() }
		}
	}

	/** Returns the (trackIndex, muxerStarted) state after draining. */
	private fun drain(
		encoder: MediaCodec,
		muxer: MediaMuxer,
		bufferInfo: MediaCodec.BufferInfo,
		trackIndexIn: Int,
		muxerStartedIn: Boolean,
		endOfStream: Boolean = false,
	): Pair<Int, Boolean> {
		var trackIndex = trackIndexIn
		var muxerStarted = muxerStartedIn
		var idleRounds = 0
		while (true) {
			val outIndex = encoder.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
			when {
				outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
					if (!endOfStream || idleRounds++ > 100) return trackIndex to muxerStarted
				}

				outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
					if (!muxerStarted) {
						trackIndex = muxer.addTrack(encoder.outputFormat)
						muxer.start()
						muxerStarted = true
					}
				}

				outIndex >= 0 -> {
					val encoded = encoder.getOutputBuffer(outIndex)
					if (encoded != null) {
						if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
							bufferInfo.size = 0
						}
						if (bufferInfo.size > 0 && muxerStarted) {
							encoded.position(bufferInfo.offset)
							encoded.limit(bufferInfo.offset + bufferInfo.size)
							muxer.writeSampleData(trackIndex, encoded, bufferInfo)
						}
					}
					encoder.releaseOutputBuffer(outIndex, false)
					if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
						return trackIndex to muxerStarted
					}
				}
			}
		}
	}

	/**
	 * Minimal EGL + GLES20 pipeline: a window surface on the encoder's input Surface, one
	 * full-screen textured quad, and one swap per frame with an explicit presentation time.
	 */
	private class GLFrameRenderer(
		surface: Surface,
		private val width: Int,
		private val height: Int,
	) {

		private val display: EGLDisplay
		private val context: EGLContext
		private val eglSurface: EGLSurface
		private val program: Int
		private val texture: Int
		private val vertexBuffer: FloatBuffer
		private val texCoordBuffer: FloatBuffer

		init {
			display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
			val version = IntArray(2)
			check(EGL14.eglInitialize(display, version, 0, version, 1)) { "eglInitialize failed" }
			val attribs = intArrayOf(
				EGL14.EGL_RED_SIZE, 8,
				EGL14.EGL_GREEN_SIZE, 8,
				EGL14.EGL_BLUE_SIZE, 8,
				EGL14.EGL_ALPHA_SIZE, 8,
				EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
				0x3142, 1, // EGL_RECORDABLE_ANDROID
				EGL14.EGL_NONE,
			)
			val configs = arrayOfNulls<EGLConfig>(1)
			val numConfigs = IntArray(1)
			check(
				EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, numConfigs, 0) && numConfigs[0] > 0,
			) { "eglChooseConfig failed" }
			val config = checkNotNull(configs[0])
			context = EGL14.eglCreateContext(
				display, config, EGL14.EGL_NO_CONTEXT,
				intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0,
			)
			check(context != EGL14.EGL_NO_CONTEXT) { "eglCreateContext failed" }
			eglSurface = EGL14.eglCreateWindowSurface(display, config, surface, intArrayOf(EGL14.EGL_NONE), 0)
			check(eglSurface != EGL14.EGL_NO_SURFACE) { "eglCreateWindowSurface failed" }
			check(EGL14.eglMakeCurrent(display, eglSurface, eglSurface, context)) { "eglMakeCurrent failed" }

			program = buildProgram()
			texture = IntArray(1).also { GLES20.glGenTextures(1, it, 0) }[0]
			GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture)
			GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
			GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
			GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
			GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

			vertexBuffer = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f).toFloatBuffer()
			texCoordBuffer = floatArrayOf(0f, 1f, 1f, 1f, 0f, 0f, 1f, 0f).toFloatBuffer()
		}

		fun drawFrame(bitmap: Bitmap, presentationTimeNanos: Long) {
			GLES20.glViewport(0, 0, width, height)
			GLES20.glClearColor(0f, 0f, 0f, 1f)
			GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
			GLES20.glUseProgram(program)
			GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
			GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture)
			GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
			GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uTexture"), 0)

			val posHandle = GLES20.glGetAttribLocation(program, "aPosition")
			GLES20.glEnableVertexAttribArray(posHandle)
			GLES20.glVertexAttribPointer(posHandle, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer)
			val texHandle = GLES20.glGetAttribLocation(program, "aTexCoord")
			GLES20.glEnableVertexAttribArray(texHandle)
			GLES20.glVertexAttribPointer(texHandle, 2, GLES20.GL_FLOAT, false, 0, texCoordBuffer)
			GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
			GLES20.glFinish()

			EGLExt.eglPresentationTimeANDROID(display, eglSurface, presentationTimeNanos)
			check(EGL14.eglSwapBuffers(display, eglSurface)) { "eglSwapBuffers failed" }
		}

		fun release() {
			EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
			EGL14.eglDestroySurface(display, eglSurface)
			EGL14.eglDestroyContext(display, context)
			EGL14.eglTerminate(display)
		}

		private fun buildProgram(): Int {
			val vertexSrc = """
				attribute vec4 aPosition;
				attribute vec2 aTexCoord;
				varying vec2 vTexCoord;
				void main() {
					gl_Position = aPosition;
					vTexCoord = aTexCoord;
				}
			""".trimIndent()
			val fragmentSrc = """
				precision mediump float;
				uniform sampler2D uTexture;
				varying vec2 vTexCoord;
				void main() {
					gl_FragColor = texture2D(uTexture, vTexCoord);
				}
			""".trimIndent()
			val vertex = compileShader(GLES20.GL_VERTEX_SHADER, vertexSrc)
			val fragment = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSrc)
			return GLES20.glCreateProgram().also {
				GLES20.glAttachShader(it, vertex)
				GLES20.glAttachShader(it, fragment)
				GLES20.glLinkProgram(it)
				val status = IntArray(1)
				GLES20.glGetProgramiv(it, GLES20.GL_LINK_STATUS, status, 0)
				check(status[0] == GLES20.GL_TRUE) { "GL program link failed: ${GLES20.glGetProgramInfoLog(it)}" }
			}
		}

		private fun compileShader(type: Int, source: String): Int {
			val shader = GLES20.glCreateShader(type)
			GLES20.glShaderSource(shader, source)
			GLES20.glCompileShader(shader)
			val status = IntArray(1)
			GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
			check(status[0] == GLES20.GL_TRUE) { "GL shader compile failed: ${GLES20.glGetShaderInfoLog(shader)}" }
			return shader
		}

		private fun FloatArray.toFloatBuffer(): FloatBuffer =
			ByteBuffer.allocateDirect(size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
				put(this@toFloatBuffer)
				position(0)
			}
	}

	companion object {

		const val FPS = 30
		const val BITRATE = 12_000_000
		private const val TIMEOUT_US = 10_000L
	}
}
