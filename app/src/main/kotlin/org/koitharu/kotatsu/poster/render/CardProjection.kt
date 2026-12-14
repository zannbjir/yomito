package org.koitharu.kotatsu.poster.render

import android.graphics.Matrix
import android.graphics.Path
import android.graphics.PointF
import org.koitharu.kotatsu.poster.model.Frame
import org.koitharu.kotatsu.poster.model.PanelSpot
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The 3D maths of one card: rotation, camera distance, the 3×3 projective matrix and the rounded
 * silhouette. Everything works in the card's local space (480×720, centre 240,360) and produces a
 * [Matrix] that maps it onto the poster.
 *
 * Rotation order is roll (Z), then pitch (X), then yaw (Y); pitch and yaw are clamped to ±75°.
 */
object CardProjection {

	private const val LOCAL_W = PanelSpot.LOCAL_WIDTH
	private const val LOCAL_H = PanelSpot.LOCAL_HEIGHT
	private const val LOCAL_CX = LOCAL_W / 2f
	private const val LOCAL_CY = LOCAL_H / 2f

	/** Diagonal of the 35 mm frame, in mm. */
	private const val FILM_DIAGONAL_MM = 43.27f

	/** Baseline poster diagonal the focal length is measured against (1080×1920). */
	private const val BASE_DIAGONAL = 2202.9071f

	private const val MM_TO_PX = BASE_DIAGONAL / FILM_DIAGONAL_MM

	/** Samples per rounded corner of the silhouette: 4 corners × 5 points. */
	private const val ARC_SAMPLES = 5

	/**
	 * Camera distance in poster px: the focal length in px, but never closer than the card's own
	 * thickness allows, so a very wide lens does not put the camera inside the glass.
	 */
	fun cameraDistance(width: Float, frame: Frame): Float {
		val focalPx = clamp(frame.focal, Frame.MIN_FOCAL, Frame.MAX_FOCAL) * MM_TO_PX
		val scale = width / LOCAL_W
		val diagonal = hypot(LOCAL_W.toDouble(), (1.5 * LOCAL_W).toDouble()).toFloat() / 2f
		val clearance = (scale * frame.edge + diagonal) * 1.5f
		return max(focalPx, clearance)
	}

	/**
	 * The rotation matrix, column-major as flat array [r00, r10, r20, r01, r11, r21, r02, r12, r22]:
	 * basis vectors are rotated and stored as columns.
	 */
	fun rotation(card: PanelSpot): FloatArray {
		val roll = Math.toRadians(card.roll.toDouble())
		val pitch = Math.toRadians(clamp(card.pitch, -PanelSpot.MAX_TILT, PanelSpot.MAX_TILT).toDouble())
		val yaw = Math.toRadians(clamp(card.yaw, -PanelSpot.MAX_TILT, PanelSpot.MAX_TILT).toDouble())
		val cosR = cos(roll).toFloat()
		val sinR = sin(roll).toFloat()
		val cosP = cos(pitch).toFloat()
		val sinP = sin(pitch).toFloat()
		val cosY = cos(yaw).toFloat()
		val sinY = sin(yaw).toFloat()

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

	/**
	 * The projective matrix of one card, as a row-major 9-float array ready for
	 * `Matrix.setValues`. Because the matrix already carries the divide by [camera], the card's
	 * local centre lands exactly on (x, y).
	 */
	fun matrix(card: PanelSpot, frame: Frame): FloatArray {
		val r = rotation(card)
		val r00 = r[0]
		val r10 = r[1]
		val r20 = r[2]
		val r01 = r[3]
		val r11 = r[4]
		val r21 = r[5]

		val s = card.width / LOCAL_W
		val cam = cameraDistance(card.width, frame)

		// Front face: thickness offset is 0.
		val tx = -LOCAL_CX * s * r00 - LOCAL_CY * s * r01
		val ty = -LOCAL_CX * s * r10 - LOCAL_CY * s * r11
		val zTL = -LOCAL_CX * s * r20 - LOCAL_CY * s * r21
		val k = 1f - zTL / cam

		val x = card.x
		val y = card.y
		return floatArrayOf(
			s * r00 - x * s * r20 / cam, s * r01 - x * s * r21 / cam, x * k + tx,
			s * r10 - y * s * r20 / cam, s * r11 - y * s * r21 / cam, y * k + ty,
			-s * r20 / cam, -s * r21 / cam, k,
		)
	}
	/** [matrix] as an android Matrix. */
	fun toMatrix(card: PanelSpot, frame: Frame): Matrix = Matrix().apply {
		setValues(matrix(card, frame))
	}

	/** One local point (relative to the card centre, at depth [z]) in poster space. */
	fun project(card: PanelSpot, frame: Frame, r: FloatArray, dx: Float, dy: Float, z: Float): PointF {
		val rx = r[0] * dx + r[3] * dy + r[6] * z
		val ry = r[1] * dx + r[4] * dy + r[7] * z
		val rz = r[2] * dx + r[5] * dy + r[8] * z
		val cam = cameraDistance(card.width, frame)
		val s = card.width / LOCAL_W * (cam / (cam - rz))
		return PointF(card.x + rx * s, card.y + ry * s)
	}

	/**
	 * Rounded-rect silhouette of the card: 5 points per corner arc, projected twice (front face at
	 * z = 0 and back face at z = -edge) and wrapped in a convex hull. This is the path used for the
	 * shadow, the glass edge and the gloss mask.
	 */
	fun silhouette(card: PanelSpot, frame: Frame, rotation: FloatArray = rotation(card)): Path {
		val radius = clamp(frame.corner, Frame.MIN_CORNER, Frame.MAX_CORNER)
		val points = ArrayList<Float>(80)
		forEachRoundRectPoint(radius) { px, py ->
			val dx = px - LOCAL_CX
			val dy = py - LOCAL_CY
			val front = project(card, frame, rotation, dx, dy, 0f)
			points.add(front.x)
			points.add(front.y)
			val back = project(card, frame, rotation, dx, dy, -frame.edge)
			points.add(back.x)
			points.add(back.y)
		}
		val hull = convexHull(points)
		return Path().apply {
			if (hull.size >= 6) {
				moveTo(hull[0], hull[1])
				var i = 2
				while (i < hull.size) {
					lineTo(hull[i], hull[i + 1])
					i += 2
				}
				close()
			}
		}
	}

	/** Walks the four corner arcs clockwise starting at the top-left. */
	private inline fun forEachRoundRectPoint(radius: Float, action: (Float, Float) -> Unit) {
		val left = 0f
		val top = 0f
		val right = LOCAL_W
		val bottom = LOCAL_H
		// corner centres and start angle, in order: TL, TR, BR, BL
		val centres = floatArrayOf(
			left + radius, top + radius, 180f,
			right - radius, top + radius, 270f,
			right - radius, bottom - radius, 0f,
			left + radius, bottom - radius, 90f,
		)
		var i = 0
		while (i < centres.size) {
			val cx = centres[i]
			val cy = centres[i + 1]
			val start = Math.toRadians(centres[i + 2].toDouble())
			for (sample in 0..ARC_SAMPLES) {
				val angle = start + Math.PI / 2.0 * sample / ARC_SAMPLES
				action(cx + radius * cos(angle).toFloat(), cy + radius * sin(angle).toFloat())
			}
			i += 3
		}
	}

	/** Monotone chain convex hull, returning x,y pairs. */
	internal fun convexHull(points: ArrayList<Float>): FloatArray {
		val count = points.size / 2
		if (count < 3) {
			return points.toFloatArray()
		}
		val indices = (0 until count).sortedWith(
			compareBy<Int>({ points[it * 2] }, { points[it * 2 + 1] }),
		)
		val hull = ArrayList<Int>(count * 2)
		for (index in indices) {
			while (hull.size >= 2 && cross(points, hull[hull.size - 2], hull[hull.size - 1], index) <= 0f) {
				hull.removeAt(hull.size - 1)
			}
			hull.add(index)
		}
		val lowerSize = hull.size + 1
		for (index in indices.asReversed()) {
			while (hull.size >= lowerSize && cross(points, hull[hull.size - 2], hull[hull.size - 1], index) <= 0f) {
				hull.removeAt(hull.size - 1)
			}
			hull.add(index)
		}
		hull.removeAt(hull.size - 1)
		return FloatArray(hull.size * 2) { i ->
			val p = hull[i / 2]
			points[p * 2 + (i % 2)]
		}
	}

	private fun cross(points: ArrayList<Float>, a: Int, b: Int, c: Int): Float {
		val ax = points[a * 2]
		val ay = points[a * 2 + 1]
		val bx = points[b * 2]
		val by = points[b * 2 + 1]
		val cx = points[c * 2]
		val cy = points[c * 2 + 1]
		return (bx - ax) * (cy - ay) - (by - ay) * (cx - ax)
	}

	private fun clamp(value: Float, min: Float, max: Float): Float = min(max(value, min), max)

	private fun clamp(value: Double, min: Double, max: Double): Double = min(max(value, min), max)
}
