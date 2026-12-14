package org.koitharu.kotatsu.poster.model

/**
 * Where the light comes from and how it falls: [padX]/[padY] in -1..1 move the point, [spread]
 * widens the source (and the shadow penumbra), [depth] darkens the cast shadow, [key]/[rim]/[pool]
 * weigh the highlight, the glowing edge and the pool of light on the ground.
 */
data class Lighting(
	val padX: Float = 0f,
	val padY: Float = 0f,
	val spread: Float = 0.4f,
	val depth: Float = 0.6f,
	val cast: CastTone? = null,
	val key: Float = 0.25f,
	val rim: Float = 0.6f,
	val pool: Float = 0.3333f,
	val tone: LightTone? = null,
	val pinned: Boolean = false,
) {

	companion object {

		val DEFAULT = Lighting()
	}
}

/** Tint of the cast shadow. */
enum class CastTone {
	INK,
	AMBER,
	DUSK,
	COVER,
}

/** Tint of the light itself. */
enum class LightTone {
	AUTO,
	CANDLE,
	LAMP,
	DAYLIGHT,
	SHADE,
	ROSE,
	VIOLET,
	TEAL,
}
