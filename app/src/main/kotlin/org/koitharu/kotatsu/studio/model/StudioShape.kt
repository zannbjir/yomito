package org.koitharu.kotatsu.studio.model

/**
 * Canvas ratio of a studio poster, with the per-shape card slots.
 * 9:16 is the story format (1080x1920), 4:5 the feed format (1080x1350).
 * The slot numbers are the renderer's single source of truth: exact values from the
 * final reference code (do not "tidy" them up).
 */
enum class StudioShape(
	val width: Int,
	val height: Int,
	val cardW: Float,
	val cardH: Float,
	private val slots: List<SlotSpec>,
) {
	R9X16(
		width = 1080,
		height = 1920,
		cardW = 354f,
		cardH = 556f,
		slots = listOf(
			SlotSpec(226f, 486f, -0.215f, 14f, 5f, 1.01f, 0.62f),
			SlotSpec(848f, 446f, 0.112f, -16f, 5f, 0.99f, 0.44f),
			SlotSpec(248f, 1344f, 0.098f, 15f, -6f, 1.00f, 0.36f),
			SlotSpec(852f, 1272f, -0.158f, -16f, -6f, 0.97f, 0.58f),
		),
	),
	R4X5(
		width = 1080,
		height = 1350,
		cardW = 324f,
		cardH = 486f,
		slots = listOf(
			SlotSpec(214f, 344f, -0.205f, 14f, 5f, 1.01f, 0.62f),
			SlotSpec(866f, 316f, 0.110f, -16f, 5f, 0.99f, 0.44f),
			SlotSpec(234f, 944f, 0.095f, 15f, -6f, 1.00f, 0.36f),
			SlotSpec(854f, 896f, -0.150f, -16f, -6f, 0.97f, 0.58f),
		),
	),
	;

	val cardSlots: List<CardSlot> = slots.map { spec ->
		CardSlot(
			cx = spec.cx,
			cy = spec.cy,
			cardW = cardW,
			cardH = cardH,
			tiltRad = spec.tiltRad,
			yawDeg = spec.yawDeg,
			pitchDeg = spec.pitchDeg,
			depthScale = spec.depthScale,
			progress = spec.progress,
		)
	}

	val isStory: Boolean get() = this == R9X16

	private class SlotSpec(
		val cx: Float,
		val cy: Float,
		val tiltRad: Float,
		val yawDeg: Float,
		val pitchDeg: Float,
		val depthScale: Float,
		val progress: Float,
	)
}
