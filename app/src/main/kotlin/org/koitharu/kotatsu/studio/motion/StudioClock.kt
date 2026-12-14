package org.koitharu.kotatsu.studio.motion

import org.koitharu.kotatsu.studio.model.MotionSettings
import org.koitharu.kotatsu.studio.model.StudioShape
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure function: given a time t within an animation cycle, returns everything the renderer needs
 * for that frame - camera, card sway, bokeh motes, glare phase and star glint. The 3.6s cycle
 * drives card sway, glare and bokeh; the camera tracks a 9.2s sine that is continuous across
 * cycles (the spec's formula, kept literal).
 *
 * All values are deterministic (seeded bokeh) so the preview and the encoder produce identical frames.
 */
object StudioClock {

	private const val CAM_PERIOD = 9.2f
	private const val CYCLE = MotionSettings.CYCLE_SECONDS
	private const val BOKEH_COUNT = 16

	/**
	 * Returns the per-frame state at time `t` seconds.
	 * [shape] provides canvas dimensions for bokeh wrapping and card count.
	 * [motion] provides animation amplitudes and the parallax factors.
	 */
	fun frame(t: Float, shape: StudioShape, motion: MotionSettings): FrameState {
		val cycleT = (t % CYCLE) / CYCLE // 0..1 within the repeating cycle
		val camT = t / CAM_PERIOD * 2f * PI.toFloat() // continuous 9.2s sine phase

		// Camera: handheld breathe
		val camX = motion.cameraAmplitude * 7.5f * sin(camT)
		val camY = motion.cameraAmplitude * 6.0f * cos(camT)
		val camZoom = 1.022f + 0.014f * (sin(camT) * 0.5f + 0.5f)

		// Card sway: orbital per slot, each slot on its own phase
		val cardSway = List(shape.cardSlots.size) { i ->
			val phase = 2f * PI.toFloat() * cycleT + i * (PI.toFloat() * 0.5f / shape.cardSlots.size)
			val dx = motion.swayAmplitude * 12f * sin(phase)
			val dy = motion.swayAmplitude * 16.5f * cos(phase * 0.88f)
			dx to dy
		}

		// Per-card tilt delta (small oscillation on top of the static slot tilt)
		val dTilt = List(shape.cardSlots.size) { i ->
			val phase = 2f * PI.toFloat() * cycleT + i * 1.3f
			0.018f * sin(phase)
		}

		// Rising bokeh motes, seeded deterministic, capped by the motion setting.
		val bokehCount = motion.bokehCount.coerceIn(0, BOKEH_COUNT)
		val bokeh = List(bokehCount) { i ->
			val seed = i * 2654435761L
			val speed = 0.4f + (seed and 0xFFL) / 255f * 0.6f
			val baseX = ((seed shr 8) and 0xFFL) / 255f * shape.width
			val riseOffset = (t * speed) % (shape.height + 200f)
			val y = shape.height - riseOffset
			val radius = 10f + (seed shr 16 and 0xFFL) / 255f * 36f
			val alpha = 0.18f + 0.12f * sin(t * 2.3f + i)
			BokehMote(x = baseX + sin(i + t) * 30f, y = y, radius = radius, alpha = alpha)
		}

		// Glare sweep: 0 at cycle start (bottom-left) to 1 at cycle end (top-right)
		val glarePhase = cycleT
		// Star glint: peaks twice per cycle for the diagonal needles
		val starGlint = (sin(2f * PI.toFloat() * cycleT * 2f) * 0.5f + 0.5f) *
			(if (motion.glareEnabled) 1f else 0f)

		// Cutout parallax: foreground moves at 1.22x / 1.18x the camera offset
		val cutoutX = -camX * motion.parallaxX
		val cutoutY = -camY * motion.parallaxY

		return FrameState(
			camX = camX, camY = camY, camZoom = camZoom,
			cardSway = cardSway, dTilt = dTilt,
			bokeh = bokeh, glarePhase = glarePhase, starGlint = starGlint,
			cutoutX = cutoutX, cutoutY = cutoutY,
		)
	}
}
