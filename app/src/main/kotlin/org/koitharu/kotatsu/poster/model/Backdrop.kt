package org.koitharu.kotatsu.poster.model

/**
 * What the cards stand on. [AUTO] samples the cover's palette, [DUOTONE] suits black-and-white
 * manga pages, [FLAT] is one solid colour and [COVER_MIST]/[MESH] paint soft colour fields.
 */
data class Backdrop(
	val kind: BackdropKind = BackdropKind.AUTO,
	val color: Int? = null,
) {

	companion object {

		val DEFAULT = Backdrop()
	}
}

enum class BackdropKind {
	AUTO,
	COVER_MIST,
	MESH,
	FLAT,
	DUOTONE,
}
