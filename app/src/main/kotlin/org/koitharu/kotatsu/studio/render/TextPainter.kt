package org.koitharu.kotatsu.studio.render

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils

/**
 * Canvas text helper for the studio: one [TextPaint] reused for every string, with the weight
 * applied through `fontVariationSettings` on API 26+ (fake bold below), following the pattern
 * of `WrapShareCard.Texts`.
 */
class TextPainter(private val font: Typeface = Typeface.DEFAULT) {

	private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)

	private fun prepare(size: Float, weight: Int, color: Int, tabular: Boolean = false, letterSpacing: Float = 0f) {
		paint.textSize = size
		paint.color = color
		paint.isAntiAlias = true
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
			paint.typeface = font
			paint.fontVariationSettings = "'wght' $weight"
			paint.isFakeBoldText = false
		} else {
			paint.typeface = Typeface.create(font, if (weight >= 600) Typeface.BOLD else Typeface.NORMAL)
		}
		paint.fontFeatureSettings = if (tabular) "tnum" else null
		paint.letterSpacing = letterSpacing
	}

	fun widthOf(text: String, size: Float, weight: Int): Float {
		prepare(size, weight, 0xFF000000.toInt())
		return paint.measureText(text)
	}

	/**
	 * Draws [text] with its baseline at ([x], [baseline]); ellipsized at the end when it
	 * exceeds [maxWidth].
	 */
	fun draw(
		canvas: Canvas,
		text: String,
		x: Float,
		baseline: Float,
		size: Float,
		weight: Int,
		color: Int,
		maxWidth: Float = Float.MAX_VALUE,
		tabular: Boolean = false,
		letterSpacing: Float = 0f,
	) {
		prepare(size, weight, color, tabular, letterSpacing)
		val fitted = if (maxWidth < Float.MAX_VALUE) {
			TextUtils.ellipsize(text, paint, maxWidth, TextUtils.TruncateAt.END).toString()
		} else {
			text
		}
		canvas.drawText(fitted, x, baseline, paint)
	}

	/** Centres [text] horizontally around [cx]. */
	fun drawCentered(
		canvas: Canvas,
		text: String,
		cx: Float,
		baseline: Float,
		size: Float,
		weight: Int,
		color: Int,
		maxWidth: Float = Float.MAX_VALUE,
	) {
		prepare(size, weight, color, false)
		val fitted = if (maxWidth < Float.MAX_VALUE) {
			TextUtils.ellipsize(text, paint, maxWidth, TextUtils.TruncateAt.END).toString()
		} else {
			text
		}
		canvas.drawText(fitted, cx - paint.measureText(fitted) / 2f, baseline, paint)
	}
}
