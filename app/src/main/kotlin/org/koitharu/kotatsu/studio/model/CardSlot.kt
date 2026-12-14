package org.koitharu.kotatsu.studio.model

/**
 * One floating comic card's geometry in the studio canvas, in 1080-wide design units.
 * [tiltRad] is the in-plane roll in radians, [yawDeg]/[pitchDeg] feed the 3D projection,
 * [depthScale] scales the sprite for depth and [progress] is the reading progress shown
 * on the card (0..1).
 */
data class CardSlot(
	val cx: Float,
	val cy: Float,
	val cardW: Float,
	val cardH: Float,
	val tiltRad: Float,
	val yawDeg: Float,
	val pitchDeg: Float,
	val depthScale: Float,
	val progress: Float,
)
