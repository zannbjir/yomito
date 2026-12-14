package org.koitharu.kotatsu.poster.model

/**
 * Where the page sits inside its card: zoom, pan and rotation applied before the card's own 3D
 * projection. Mirrors the photo state of the reference document.
 */
data class PageCrop(
	val zoom: Float = 1f,
	val panX: Float = 0f,
	val panY: Float = 0f,
	val rotation: Float = 0f,
	val mirror: Boolean = false,
	val darken: Float = 0f,
	val blur: Float = 0f,
) {

	companion object {

		val DEFAULT = PageCrop()
	}
}
