package org.koitharu.kotatsu.studio.export

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import kotlinx.coroutines.CancellationException
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

/**
 * Background music for the MP4 export: loops the chosen track to the video's duration, fades it
 * in ([FADE_IN_MS]) and out ([FADE_OUT_MS]), and writes it as an AAC track in an .m4a file that
 * [merge] then combines with the encoded video.
 *
 * Two paths, per the spec:
 * - `.m4a` / AAC: samples are copied through the extractor untouched (no re-encode, so no fade),
 *   looped and trimmed to the duration.
 * - everything else (`.mp3` / `.wav` / ...): decoded to PCM, looped, gain-applied for the fades,
 *   then re-encoded to AAC.
 */
class AudioTrackMuxer(private val context: android.content.Context) {

	/**
	 * Writes the audio track for [uri] to [outputFile] (.m4a), lasting [durationMs].
	 * Returns false when the source has no decodable audio track (the video then exports silent).
	 */
	fun export(uri: Uri, durationMs: Long, outputFile: File, isCancelled: () -> Boolean): Boolean {
		val extractor = MediaExtractor()
		try {
			extractor.setDataSource(context, uri, null)
			val (trackIndex, format) = findAudioTrack(extractor) ?: return false
			extractor.selectTrack(trackIndex)
			val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
			return if (mime == MediaFormat.MIMETYPE_AUDIO_AAC) {
				copyThrough(extractor, format, durationMs, outputFile, isCancelled)
			} else {
				reEncode(extractor, format, durationMs, outputFile, isCancelled)
			}
		} finally {
			extractor.release()
		}
	}

	private fun findAudioTrack(extractor: MediaExtractor): Pair<Int, MediaFormat>? {
		for (i in 0 until extractor.trackCount) {
			val format = extractor.getTrackFormat(i)
			val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
			if (mime.startsWith("audio/")) {
				return i to format
			}
		}
		return null
	}

	/** Copies encoded AAC samples into a new muxer, looping the source to fill [durationMs]. */
	private fun copyThrough(
		extractor: MediaExtractor,
		format: MediaFormat,
		durationMs: Long,
		outputFile: File,
		isCancelled: () -> Boolean,
	): Boolean {
		val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
		try {
			val track = muxer.addTrack(format)
			muxer.start()
			val bufferInfo = MediaCodec.BufferInfo()
			val targetUs = durationMs * 1000L
			val sourceDurationUs = format.getLongOrNull(MediaFormat.KEY_DURATION) ?: targetUs
			val bufferSize = format.getIntOrNull(MediaFormat.KEY_MAX_INPUT_SIZE)?.coerceAtLeast(64 * 1024)
				?: (256 * 1024)
			val buffer = ByteBuffer.allocateDirect(bufferSize)
			var loopOffsetUs = 0L
			while (true) {
				if (isCancelled()) throw CancellationException("Export cancelled")
				buffer.clear()
				val size = extractor.readSampleData(buffer, 0)
				if (size < 0) {
					// End of source: rewind and keep looping until the target duration is covered.
					if (loopOffsetUs >= targetUs) break
					loopOffsetUs += sourceDurationUs
					extractor.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
					continue
				}
				val presentationUs = extractor.sampleTime.coerceAtLeast(0L) + loopOffsetUs
				if (presentationUs >= targetUs) break
				bufferInfo.set(0, size, presentationUs, extractor.sampleFlags)
				muxer.writeSampleData(track, buffer, bufferInfo)
				extractor.advance()
			}
			muxer.stop()
			return true
		} finally {
			runCatching { muxer.release() }
		}
	}

	/**
	 * Decodes the whole (looped) track to PCM, applies the fades, and encodes it to AAC in one
	 * pass. Durations are capped at 15 s, so the PCM buffer is a few MB at most.
	 */
	private fun reEncode(
		extractor: MediaExtractor,
		inputFormat: MediaFormat,
		durationMs: Long,
		outputFile: File,
		isCancelled: () -> Boolean,
	): Boolean {
		val sampleRate = inputFormat.getIntOrNull(MediaFormat.KEY_SAMPLE_RATE) ?: 44100
		val channelCount = inputFormat.getIntOrNull(MediaFormat.KEY_CHANNEL_COUNT) ?: 2
		val targetBytes = durationMs * sampleRate * channelCount * 2 / 1000
		val pcm = decodeLoopedPcm(extractor, inputFormat, targetBytes.toInt(), isCancelled)
			?: return false
		applyFades(pcm, sampleRate, channelCount, durationMs * 1000L)
		encodePcm(pcm, sampleRate, channelCount, outputFile)
		return true
	}

	/** Decodes [targetBytes] of PCM, rewinding the source whenever it runs out. */
	private fun decodeLoopedPcm(
		extractor: MediaExtractor,
		inputFormat: MediaFormat,
		targetBytes: Int,
		isCancelled: () -> Boolean,
	): ByteArray? {
		val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: return null
		val decoder = MediaCodec.createDecoderByType(mime)
		try {
			decoder.configure(inputFormat, null, null, 0)
			decoder.start()
			val out = ByteArrayOutputStream(targetBytes)
			val bufferInfo = MediaCodec.BufferInfo()
			var inputDone = false
			var outputDone = false
			var loopGuard = 0
			while (!outputDone && out.size() < targetBytes) {
				if (isCancelled()) throw CancellationException("Export cancelled")
				if (!inputDone) {
					val inIndex = decoder.dequeueInputBuffer(TIMEOUT_US)
					if (inIndex >= 0) {
						val inBuffer = decoder.getInputBuffer(inIndex)
						val size = if (inBuffer != null) extractor.readSampleData(inBuffer, 0) else -1
						if (size < 0) {
							// Loop the source; only stop at the true end of the last loop. The
							// guard ends an empty source instead of rewinding forever.
							if (out.size() >= targetBytes || ++loopGuard > MAX_LOOPS) {
								decoder.queueInputBuffer(
									inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM,
								)
								inputDone = true
							} else {
								extractor.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
								decoder.queueInputBuffer(inIndex, 0, 0, 0, 0)
							}
						} else {
							decoder.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
							extractor.advance()
						}
					}
				}
				val outIndex = decoder.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
				if (outIndex >= 0) {
					val buffer = decoder.getOutputBuffer(outIndex)
					if (buffer != null && bufferInfo.size > 0) {
						buffer.position(bufferInfo.offset)
						buffer.limit(bufferInfo.offset + bufferInfo.size)
						val chunk = ByteArray(bufferInfo.size)
						buffer.get(chunk)
						out.write(chunk)
					}
					val isEos = bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
					decoder.releaseOutputBuffer(outIndex, false)
					if (isEos) outputDone = true
				}
			}
			val bytes = out.toByteArray()
			return if (bytes.size >= targetBytes) {
				bytes.copyOf(targetBytes)
			} else {
				bytes.copyOf(targetBytes) // pad with silence when the source was shorter
			}
		} finally {
			runCatching { decoder.stop() }
			runCatching { decoder.release() }
		}
	}

	/** Ramps gain 0→1 over [FADE_IN_MS] and 1→0 over the last [FADE_OUT_MS], in place. */
	private fun applyFades(pcm: ByteArray, sampleRate: Int, channelCount: Int, targetUs: Long) {
		val buffer = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN)
		val frameBytes = 2 * channelCount
		val fadeInUs = FADE_IN_MS * 1000f
		val fadeOutUs = FADE_OUT_MS * 1000f
		val frames = pcm.size / frameBytes
		for (frame in 0 until frames) {
			val timeUs = frame.toLong() * 1_000_000L / sampleRate
			val inGain = (timeUs / fadeInUs).coerceIn(0f, 1f)
			val outGain = ((targetUs - timeUs) / fadeOutUs).coerceIn(0f, 1f)
			val gain = min(inGain, outGain)
			if (gain >= 1f) {
				// Once at full gain and before the fade-out, skip the per-sample work.
				continue
			}
			val offset = frame * frameBytes
			for (ch in 0 until channelCount) {
				val sample = buffer.getShort(offset + ch * 2)
				buffer.putShort(offset + ch * 2, (sample * gain).toInt().toShort())
			}
		}
	}

	/** Encodes the faded PCM to AAC into [outputFile]. */
	private fun encodePcm(pcm: ByteArray, sampleRate: Int, channelCount: Int, outputFile: File) {
		val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
		val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
		var track = -1
		var muxerStarted = false
		try {
			val format = MediaFormat.createAudioFormat(
				MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channelCount,
			).apply {
				setInteger(MediaFormat.KEY_BIT_RATE, AAC_BITRATE)
				setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
				setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, PCM_FEED)
			}
			encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
			encoder.start()
			val bufferInfo = MediaCodec.BufferInfo()
			val frameBytes = 2 * channelCount
			var offset = 0L
			var inputDone = false
			var outputDone = false
			while (!outputDone) {
				if (!inputDone) {
					val inIndex = encoder.dequeueInputBuffer(TIMEOUT_US)
					if (inIndex >= 0) {
						val inBuffer = encoder.getInputBuffer(inIndex)
						val size = min((pcm.size - offset).toInt(), PCM_FEED)
						if (inBuffer != null && size > 0) {
							inBuffer.clear()
							inBuffer.put(pcm, offset.toInt(), size)
							val ptsUs = offset / frameBytes * 1_000_000L / sampleRate
							encoder.queueInputBuffer(inIndex, 0, size, ptsUs, 0)
							offset += size
						} else {
							val ptsUs = offset / frameBytes * 1_000_000L / sampleRate
							encoder.queueInputBuffer(
								inIndex, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM,
							)
							inputDone = true
						}
					}
				}
				val outIndex = encoder.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
				when {
					outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
						if (!muxerStarted) {
							track = muxer.addTrack(encoder.outputFormat)
							muxer.start()
							muxerStarted = true
						}
					}
					outIndex >= 0 -> {
						val buffer = encoder.getOutputBuffer(outIndex)
						if (buffer != null && bufferInfo.size > 0 && muxerStarted) {
							buffer.position(bufferInfo.offset)
							buffer.limit(bufferInfo.offset + bufferInfo.size)
							muxer.writeSampleData(track, buffer, bufferInfo)
						}
						val isEos = bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
						encoder.releaseOutputBuffer(outIndex, false)
						if (isEos) outputDone = true
					}
				}
			}
			if (muxerStarted) muxer.stop()
		} finally {
			runCatching { encoder.stop() }
			runCatching { encoder.release() }
			runCatching { muxer.release() }
		}
	}

	companion object {

		const val FADE_IN_MS = 400
		const val FADE_OUT_MS = 600
		private const val AAC_BITRATE = 128_000
		private const val PCM_FEED = 16 * 1024
		private const val TIMEOUT_US = 10_000L
		private const val MAX_LOOPS = 64

		/**
		 * Merges the video track of [videoFile] with the audio track of [audioFile] into
		 * [outputFile], preserving both tracks' samples.
		 */
		fun merge(videoFile: File, audioFile: File, outputFile: File) {
			val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
			val videoExtractor = MediaExtractor()
			val audioExtractor = MediaExtractor()
			try {
				videoExtractor.setDataSource(videoFile.absolutePath)
				audioExtractor.setDataSource(audioFile.absolutePath)
				val videoIndex = selectFirst(videoExtractor, "video/") ?: error("No video track in $videoFile")
				val audioIndex = selectFirst(audioExtractor, "audio/") ?: error("No audio track in $audioFile")
				val videoTrack = muxer.addTrack(videoExtractor.getTrackFormat(videoIndex))
				val audioTrack = muxer.addTrack(audioExtractor.getTrackFormat(audioIndex))
				muxer.start()

				val bufferInfo = MediaCodec.BufferInfo()
				val videoBuffer = ByteBuffer.allocateDirect(2 * 1024 * 1024)
				val audioBuffer = ByteBuffer.allocateDirect(512 * 1024)
				while (true) {
					val videoSize = read(videoExtractor, videoBuffer)
					val audioSize = read(audioExtractor, audioBuffer)
					if (videoSize < 0 && audioSize < 0) break
					if (videoSize >= 0) {
						write(muxer, videoTrack, videoExtractor, videoBuffer, videoSize, bufferInfo)
						videoExtractor.advance()
					}
					if (audioSize >= 0) {
						write(muxer, audioTrack, audioExtractor, audioBuffer, audioSize, bufferInfo)
						audioExtractor.advance()
					}
				}
				muxer.stop()
			} finally {
				runCatching { muxer.release() }
				videoExtractor.release()
				audioExtractor.release()
			}
		}

		private fun selectFirst(extractor: MediaExtractor, mimePrefix: String): Int? {
			for (i in 0 until extractor.trackCount) {
				val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
				if (mime.startsWith(mimePrefix)) {
					extractor.selectTrack(i)
					return i
				}
			}
			return null
		}

		private fun read(extractor: MediaExtractor, buffer: ByteBuffer): Int {
			buffer.clear()
			return extractor.readSampleData(buffer, 0)
		}

		private fun write(
			muxer: MediaMuxer,
			track: Int,
			extractor: MediaExtractor,
			buffer: ByteBuffer,
			size: Int,
			bufferInfo: MediaCodec.BufferInfo,
		) {
			bufferInfo.set(0, size, extractor.sampleTime, extractor.sampleFlags)
			muxer.writeSampleData(track, buffer, bufferInfo)
		}

		private fun MediaFormat.getIntOrNull(key: String): Int? =
			if (containsKey(key)) getInteger(key) else null

		private fun MediaFormat.getLongOrNull(key: String): Long? =
			if (containsKey(key)) getLong(key) else null
	}
}
