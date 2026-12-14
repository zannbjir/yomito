package org.koitharu.kotatsu.studio.model

/**
 * Amplitudes of the 30fps motion loop: the handheld camera breathe, the card sway,
 * how many bokeh motes float up, whether the glare sweep and star glints are on,
 * and the cutout's parallax factors against the camera.
 */
data class MotionSettings(
	val cameraAmplitude: Float = 1f,
	val swayAmplitude: Float = 1f,
	val bokehCount: Int = 16,
	val glareEnabled: Boolean = true,
	val parallaxX: Float = 1.22f,
	val parallaxY: Float = 1.18f,
) {

	companion object {

		val DEFAULT = MotionSettings()

		/** One full animation cycle, in seconds. */
		const val CYCLE_SECONDS = 3.6f
	}
}
