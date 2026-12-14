package org.koitharu.kotatsu.poster.render

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import org.koitharu.kotatsu.poster.model.Frame
import org.koitharu.kotatsu.poster.model.Lighting
import org.koitharu.kotatsu.poster.model.PanelSpot
import kotlin.math.tan

/**
 * The three shadow layers under a card: a tight contact shadow, the main soft shadow and a wide
 * ambient one. All three reuse the affine matrix from [CardMatrix] and differ in alpha and blur.
 */
object CardShadow {

	/** Draws every layer for [card] onto [canvas]. Call before the card itself is drawn. */
	fun draw(
		canvas: Canvas,
		card: PanelSpot,
		light: Lighting,
		frame: Frame,
		paint: Paint = Paint(Paint.ANTI_ALIAS_FLAG),
	) {
		val depth = light.depth.coerceIn(0f, 1f)
		if (depth <= 0f) {
			return
		}
		val matrix = CardMatrix.toMatrix(card, light)
		val silhouette = CardProjection.silhouette(card, frame)
		val penumbra = penumbraFactor(light.spread)
		val contactAlpha = (0.25f * depth * 255f).toInt()
		val mainAlpha01 = (0.75f * depth * twoPow(-2f * frame.shade)).coerceIn(0f, 0.9999f)
		val mainAlpha = (mainAlpha01 * 255f).toInt()
		// Third layer fills the gap between the target opacity and the accumulated alpha
		// of the previous layers: alphaDasar = 1 - (1 - target) / (1 - alphaUtama).
		val targetAlpha = 0.75f * depth
		val ambientAlpha01 = ((targetAlpha - mainAlpha01) / (1f - mainAlpha01)).coerceIn(0f, 1f)
		val ambientAlpha = (ambientAlpha01 * 255f).toInt()

		val blurMain = card.elevation * penumbra
		drawLayer(canvas, silhouette, matrix, contactAlpha, maxOf(1f, card.elevation), paint)
		drawLayer(canvas, silhouette, matrix, mainAlpha, blurMain, paint)
		drawLayer(canvas, silhouette, matrix, ambientAlpha, blurMain, paint)
	}

	private fun drawLayer(
		canvas: Canvas,
		silhouette: Path,
		matrix: Matrix,
		alpha: Int,
		blur: Float,
		paint: Paint,
	) {
		if (alpha <= 0) {
			return
		}
		val save = canvas.save()
		canvas.concat(matrix)
		paint.reset()
		paint.isAntiAlias = true
		paint.color = SHADOW_COLOR
		paint.alpha = alpha.coerceIn(0, 255)
		if (blur > 0.5f) {
			paint.maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
		}
		canvas.drawPath(silhouette, paint)
		canvas.restoreToCount(save)
	}

	/** tan(0.53° · 113.20755^spread / 2): the blur radius per px of elevation. */
	fun penumbraFactor(spread: Float): Float {
		val degrees = 0.53f * Math.pow(113.20755, spread.toDouble()).toFloat()
		return tan(Math.toRadians(degrees.toDouble()).toFloat())
	}

	private fun twoPow(x: Float): Float = Math.pow(2.0, x.toDouble()).toFloat()

	private const val SHADOW_COLOR = 0xFF000000.toInt()
}
