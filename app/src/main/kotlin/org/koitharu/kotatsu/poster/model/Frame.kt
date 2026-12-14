package org.koitharu.kotatsu.poster.model

/**
 * The frame around a card: glass haze, shade, gloss, edge thickness, corner radius, camera focal
 * length and bokeh. [corner] is clamped 8..120 px and [focal] 18..200 mm at use sites.
 */
data class Frame(
	val haze: Float = 0.5f,
	val shade: Float = 0.3333f,
	val gloss: Float = 0.6667f,
	val edge: Float = 16f,
	val corner: Float = 50.63291f,
	val focal: Float = 50f,
	val bokeh: Float = 0f,
	val tint: Float = 0.25f,
) {

	companion object {

		val DEFAULT = Frame()

		const val MIN_CORNER = 8f
		const val MAX_CORNER = 120f
		const val MIN_FOCAL = 18f
		const val MAX_FOCAL = 200f
	}
}
