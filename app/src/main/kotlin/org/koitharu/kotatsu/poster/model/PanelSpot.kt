package org.koitharu.kotatsu.poster.model

/**
 * One card on the poster. [x] and [y] are the card's centre in poster space, [width] is its on-screen
 * width (the local card space is always 480×720 and [width] only scales it), and the three angles
 * are degrees: [roll] free ±180, [yaw] and [pitch] clamped to ±75 by the projection.
 */
data class PanelSpot(
	val x: Float,
	val y: Float,
	val width: Float = DEFAULT_WIDTH,
	val roll: Float = 0f,
	val yaw: Float = 0f,
	val pitch: Float = 0f,
	val elevation: Float = DEFAULT_ELEVATION,
	val focus: Float = 0f,
	val overPerson: Boolean = false,
	val placed: Boolean = false,
	val crop: PageCrop = PageCrop.DEFAULT,
	val panelId: Long? = null,
) {

	/** Scale of the card: 1 means 480 px wide. */
	val scale: Float
		get() = width / LOCAL_WIDTH

	companion object {

		const val LOCAL_WIDTH = 480f
		const val LOCAL_HEIGHT = 720f
		const val DEFAULT_WIDTH = 480f
		const val DEFAULT_ELEVATION = 48f

		const val MIN_WIDTH = 160f
		const val MAX_WIDTH = 960f
		const val MAX_TILT = 75f
		const val MAX_ELEVATION = 192f
	}
}
