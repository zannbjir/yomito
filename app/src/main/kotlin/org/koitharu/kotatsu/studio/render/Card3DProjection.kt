package org.koitharu.kotatsu.studio.render

import android.graphics.Matrix
import org.koitharu.kotatsu.studio.model.CardSlot
import kotlin.math.cos
import kotlin.math.sin

/**
 * 3D projection of one studio card: a true projective (homography) map, built from the card's
 * rotated corners exactly like `poster/render/CardProjection` does for the poster editor.
 *
 * [FOV] is the perspective distance in design units: a point at depth z is scaled by
 * `FOV / (FOV - z)`, which is what `perspective: 1120px` means in CSS-style 3D. Rotation order
 * is roll (in-plane, from [CardSlot.tiltRad]), then pitch (X), then yaw (Y).
 */
object Card3DProjection {

	/** The spec's perspective distance in design units (1080-wide canvas). */
	const val FOV = 1120f

	/**
	 * The matrix mapping a [CardSlot.cardW] x [CardSlot.cardH] sprite, centred on its own
	 * origin, onto the canvas: slot centre ([CardSlot.cx], [CardSlot.cy]) plus the animation's
	 * [swayX]/[swayY], with an extra in-plane roll of [dTilt] radians.
	 */
	fun transformMatrix(
		card: CardSlot,
		swayX: Float = 0f,
		swayY: Float = 0f,
		dTilt: Float = 0f,
	): Matrix {
		val halfW = card.cardW / 2f
		val halfH = card.cardH / 2f
		val r = rotation(card.tiltRad + dTilt, card.pitchDeg, card.yawDeg)
		val cx = card.cx + swayX
		val cy = card.cy + swayY

		fun project(dx: Float, dy: Float, out: FloatArray, index: Int) {
			val x = r[0] * dx + r[3] * dy
			val y = r[1] * dx + r[4] * dy
			val z = r[2] * dx + r[5] * dy
			val s = FOV / (FOV - z)
			out[index] = cx + x * s
			out[index + 1] = cy + y * s
		}

		val src = floatArrayOf(-halfW, -halfH, halfW, -halfH, halfW, halfH, -halfW, halfH)
		val dst = FloatArray(8)
		for (i in 0 until 4) {
			project(src[i * 2], src[i * 2 + 1], dst, i * 2)
		}
		return Matrix().apply { setPolyToPoly(src, 0, dst, 0, 4) }
	}

	/**
	 * Column-major rotation as flat array [r00, r10, r20, r01, r11, r21, r02, r12, r22]:
	 * roll (Z), then pitch (X), then yaw (Y), the same order as `CardProjection.rotation`.
	 */
	internal fun rotation(rollRad: Float, pitchDeg: Float, yawDeg: Float): FloatArray {
		val cosR = cos(rollRad)
		val sinR = sin(rollRad)
		val cosP = cos(Math.toRadians(pitchDeg.toDouble())).toFloat()
		val sinP = sin(Math.toRadians(pitchDeg.toDouble())).toFloat()
		val cosY = cos(Math.toRadians(yawDeg.toDouble())).toFloat()
		val sinY = sin(Math.toRadians(yawDeg.toDouble())).toFloat()

		// Column 0: basis (1,0,0)
		var x1 = cosR
		var y1 = sinR
		var z1 = 0f
		var y2 = y1 * cosP + z1 * sinP
		var z2 = z1 * cosP - y1 * sinP
		val c0x = x1 * cosY + z2 * sinY
		val c0y = y2
		val c0z = z2 * cosY - x1 * sinY

		// Column 1: basis (0,1,0)
		x1 = -sinR
		y1 = cosR
		z1 = 0f
		y2 = y1 * cosP + z1 * sinP
		z2 = z1 * cosP - y1 * sinP
		val c1x = x1 * cosY + z2 * sinY
		val c1y = y2
		val c1z = z2 * cosY - x1 * sinY

		// Column 2: basis (0,0,1)
		x1 = 0f
		y1 = 0f
		z1 = 1f
		y2 = y1 * cosP + z1 * sinP
		z2 = z1 * cosP - y1 * sinP
		val c2x = x1 * cosY + z2 * sinY
		val c2y = y2
		val c2z = z2 * cosY - x1 * sinY

		return floatArrayOf(c0x, c0y, c0z, c1x, c1y, c1z, c2x, c2y, c2z)
	}
}
