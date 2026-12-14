package org.koitharu.kotatsu.studio.model

/**
 * The Liquid Glass numbers for the card faces: how strong the white-purple wash is,
 * the corner glare blooms, the specular rim stroke width, and the backdrop blur's
 * radius, brightness and saturation. Defaults match the reference values.
 */
data class GlassSettings(
	val wash: Float = 1f,
	val glare: Float = 1f,
	val rimWidthPx: Float = 2.4f,
	val blurRadius: Int = 24,
	val brightness: Float = 1.24f,
	val saturation: Float = 1.42f,
	val tintColor: Int = 0x8A9B7BFF.toInt(),
) {

	companion object {

		val DEFAULT = GlassSettings()
	}
}
