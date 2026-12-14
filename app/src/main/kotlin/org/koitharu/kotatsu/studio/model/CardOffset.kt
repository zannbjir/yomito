package org.koitharu.kotatsu.studio.model

/**
 * A user drag offset for one card, in 1080-wide design units. Added on top of the animated sway
 * so a dragged card keeps moving with the scene around its new resting place.
 */
data class CardOffset(
	val dx: Float = 0f,
	val dy: Float = 0f,
)
