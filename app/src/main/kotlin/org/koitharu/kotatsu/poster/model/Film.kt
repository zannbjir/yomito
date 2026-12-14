package org.koitharu.kotatsu.poster.model

/**
 * The film look over the finished poster: colour grade plus bloom, glints, lens flare, grain and
 * vignette, each 0..1.
 */
data class Film(
	val grade: Grade = Grade.NATURAL,
	val bloom: Float = 0.2f,
	val glints: Float = 0.3333f,
	val flare: Float = 0f,
	val grain: Float = 0f,
	val vignette: Float = 0.3333f,
) {

	companion object {

		val DEFAULT = Film()
	}
}

/** Colour grade preset. Manga reads best in [MONO]; colour comics in [VIVID]. */
enum class Grade {
	NATURAL,
	GOLDEN,
	BLUE_HOUR,
	VIVID,
	FADED,
	MONO,
}
