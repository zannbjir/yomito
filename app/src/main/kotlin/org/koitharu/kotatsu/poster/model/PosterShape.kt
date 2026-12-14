package org.koitharu.kotatsu.poster.model

/**
 * Canvas ratio of a poster. Sizes are normalized to ~2,073,600 px² (1080×1920), the same rule
 * the reference implementation uses, so one document renders identically at any supported shape.
 */
enum class PosterShape(
	val width: Float,
	val height: Float,
) {
	R9X16(1080f, 1920f),
	R2X3(1176f, 1764f),
	R3X4(1247f, 1663f),
	R4X5(1288f, 1610f),
	R1X1(1440f, 1440f),
	R4X3(1610f, 1288f),
	R3X2(1663f, 1247f),
	R16X9(1920f, 1080f),
	;

	val aspectRatio: Float
		get() = width / height

	companion object {

		/** The target area every shape is normalized around: 1080×1920. */
		const val TARGET_AREA = 2_073_600f

		/** Longest side allowed after normalization. */
		const val MAX_SIDE = 1920f
	}
}
