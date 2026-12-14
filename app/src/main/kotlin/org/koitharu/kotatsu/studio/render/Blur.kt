package org.koitharu.kotatsu.studio.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint

/**
 * Multi-pass box blur on a downscaled copy. No RenderScript, no third-party deps.
 *
 * Strategy: scale the source down by [DOWNSCALE_FACTOR], apply [PASSES] passes of a
 * separable box blur (horizontal then vertical, alpha included so transparent cutouts keep
 * their silhouette), scale back up with bilinear sampling, then apply the colour matrix
 * (saturation, brightness) in one final draw.
 */
object Blur {

	private const val DOWNSCALE_FACTOR = 4
	private const val PASSES = 3

	/**
	 * Returns a new blurred bitmap; the source is not modified. Intermediate buffers are
	 * recycled before returning.
	 *
	 * [radius] is the blur radius in source pixels, [brightness] and [saturation] feed the
	 * colour matrix applied after the blur.
	 */
	fun boxBlur(
		src: Bitmap,
		radius: Int,
		brightness: Float = 1f,
		saturation: Float = 1f,
	): Bitmap {
		val half = (radius / DOWNSCALE_FACTOR).coerceAtLeast(1)
		val w = (src.width / DOWNSCALE_FACTOR).coerceAtLeast(1)
		val h = (src.height / DOWNSCALE_FACTOR).coerceAtLeast(1)
		val scaled = Bitmap.createScaledBitmap(src, w, h, true)
		var work = scaled
		repeat(PASSES) {
			val horizontal = boxBlurPass(work, half, horizontal = true)
			if (work !== scaled) work.recycle()
			val vertical = boxBlurPass(horizontal, half, horizontal = false)
			horizontal.recycle()
			work = vertical
		}
		val upscaled = Bitmap.createScaledBitmap(work, src.width, src.height, true)
		if (work !== scaled) work.recycle()
		scaled.recycle()

		if (brightness == 1f && saturation == 1f) {
			return upscaled
		}
		val dst = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
		val canvas = Canvas(dst)
		val paint = Paint(Paint.FILTER_BITMAP_FLAG)
		val cm = ColorMatrix().apply {
			setSaturation(saturation)
		}
		cm.postConcat(
			ColorMatrix().apply {
				setScale(brightness, brightness, brightness, 1f)
			},
		)
		paint.colorFilter = ColorMatrixColorFilter(cm)
		canvas.drawBitmap(upscaled, 0f, 0f, paint)
		upscaled.recycle()
		return dst
	}

	/** One separable box blur pass with a square kernel of half-width [half]; alpha included. */
	private fun boxBlurPass(src: Bitmap, half: Int, horizontal: Boolean): Bitmap {
		val w = src.width
		val h = src.height
		val pixels = IntArray(w * h)
		src.getPixels(pixels, 0, w, 0, 0, w, h)
		val out = IntArray(w * h)
		val window = half * 2 + 1
		if (horizontal) {
			for (y in 0 until h) {
				val row = y * w
				for (channel in 0..3) {
					var sum = 0
					for (x in -half..half) sum += channelOf(pixels[row + x.coerceIn(0, w - 1)], channel)
					for (x in 0 until w) {
						out[row + x] = setChannel(
							out[row + x],
							channel,
							sum / window,
						)
						sum -= channelOf(pixels[row + (x - half).coerceIn(0, w - 1)], channel)
						sum += channelOf(pixels[row + (x + half + 1).coerceIn(0, w - 1)], channel)
					}
				}
			}
		} else {
			for (x in 0 until w) {
				for (channel in 0..3) {
					var sum = 0
					for (y in -half..half) sum += channelOf(pixels[y.coerceIn(0, h - 1) * w + x], channel)
					for (y in 0 until h) {
						out[y * w + x] = setChannel(
							out[y * w + x],
							channel,
							sum / window,
						)
						sum -= channelOf(pixels[(y - half).coerceIn(0, h - 1) * w + x], channel)
						sum += channelOf(pixels[(y + half + 1).coerceIn(0, h - 1) * w + x], channel)
					}
				}
			}
		}
		val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
		result.setPixels(out, 0, w, 0, 0, w, h)
		return result
	}

	private fun channelOf(color: Int, channel: Int): Int = when (channel) {
		0 -> (color ushr 24) and 0xFF
		1 -> (color ushr 16) and 0xFF
		2 -> (color ushr 8) and 0xFF
		else -> color and 0xFF
	}

	private fun setChannel(color: Int, channel: Int, value: Int): Int {
		val v = value.coerceIn(0, 255).shl(
			when (channel) {
				0 -> 24
				1 -> 16
				2 -> 8
				else -> 0
			},
		)
		val mask = 0xFF.shl(
			when (channel) {
				0 -> 24
				1 -> 16
				2 -> 8
				else -> 0
			},
		).inv()
		return (color and mask) or v
	}
}