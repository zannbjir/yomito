package org.koitharu.kotatsu.poster.render

import android.graphics.Matrix
import org.koitharu.kotatsu.poster.model.Lighting
import org.koitharu.kotatsu.poster.model.PanelSpot
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/**
 * The flat (affine) part of a card's transform, used for the shadows: no perspective, just the
 * rotation's in-plane columns plus the light's offset times the elevation.
 */
object CardMatrix {

	private const val HALF_W = PanelSpot.LOCAL_WIDTH / 2f
	private const val HALF_H = PanelSpot.LOCAL_HEIGHT / 2f

	/** Direction the shadow falls: away from the light point, length grows as the light nears the edge. */
	fun lightVector(light: Lighting): FloatArray {
		val padX = light.padX
		val padY = light.padY
		val magnitude = min(1f, hypot(padX, padY))
		val theta = if (magnitude < 1e-5f) Math.toRadians(270.0) else atan2(padY, padX).toDouble()
		val mag = 1f / tan(Math.toRadians(90.0 - magnitude * 75.0)).toFloat()
		val direction = theta + Math.PI
		return floatArrayOf(cos(direction).toFloat() * mag, sin(direction).toFloat() * mag)
	}

	/**
	 * The affine shadow matrix of one card as row-major 9 floats:
	 * [sh00 sh01 sh02; sh10 sh11 sh12; 0 0 1].
	 */
	fun shadow(card: PanelSpot, light: Lighting): FloatArray {
		val rotation = CardProjection.rotation(card)
		val s = card.width / PanelSpot.LOCAL_WIDTH
		val l = lightVector(light)
		val lx = l[0]
		val ly = l[1]
		val sh00 = s * rotation[2] * lx + s * rotation[0]
		val sh01 = s * rotation[5] * lx + s * rotation[3]
		val sh10 = s * rotation[2] * ly + s * rotation[1]
		val sh11 = s * rotation[5] * ly + s * rotation[4]
		val sh02 = lx * card.elevation + card.x - sh00 * HALF_W - sh01 * HALF_H
		val sh12 = ly * card.elevation + card.y - sh10 * HALF_W - sh11 * HALF_H
		return floatArrayOf(sh00, sh01, sh02, sh10, sh11, sh12, 0f, 0f, 1f)
	}

	/** [shadow] as an android Matrix. */
	fun toMatrix(card: PanelSpot, light: Lighting): Matrix = Matrix().apply {
		setValues(shadow(card, light))
	}
}
