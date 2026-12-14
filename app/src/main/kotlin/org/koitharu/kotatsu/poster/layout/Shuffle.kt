package org.koitharu.kotatsu.poster.layout

import org.koitharu.kotatsu.poster.model.Frame
import org.koitharu.kotatsu.poster.model.Grade
import org.koitharu.kotatsu.poster.model.LightTone
import org.koitharu.kotatsu.poster.model.PosterDoc
import org.koitharu.kotatsu.poster.model.PosterLayout
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * "Acak": the deterministic shuffle. Every tap advances a step counter and the decisions come
 * from the van der Corput sequence at that step, so the same document and step always give the
 * same result, and pressing it again never repeats the current layout immediately.
 *
 * Card positions belong to the layouts, not to this shuffle: it only picks the arrangement (from a
 * bag of nine), the frame preset, the light colour and position, and the film grade.
 */
object Shuffle {

	private const val LAYOUT_COUNT = 9
	private const val FRAME_PRESET_COUNT = 5

	/** Frame presets, in the order the sequence picks them: haze, shade, gloss, edge, tint. */
	val FRAME_PRESETS = listOf(
		Frame(haze = 0.25f, shade = 0.333f, gloss = 1.0f, edge = 40f, tint = 0.167f),
		Frame(haze = 0.833f, shade = 0.25f, gloss = 0.5f, edge = 12f, tint = 0.125f),
		Frame(haze = 0.5f, shade = 0.333f, gloss = 0.667f, edge = 16f, tint = 0.25f),
		Frame(haze = 0.5f, shade = 0.8f, gloss = 0.6f, edge = 16f, tint = 0.5f),
		Frame(haze = 0.125f, shade = 0.167f, gloss = 0.833f, edge = 8f, tint = 0.0625f),
	)

	/** Applies one shuffle step to [doc]. [step] is the updated counter value. */
	fun apply(doc: PosterDoc, step: Int): PosterDoc {
		val layout = pickLayout(doc.layout, step)
		val frame = FRAME_PRESETS[floor(VanDerCorput.value(step, 5) * FRAME_PRESET_COUNT).toInt()
			.coerceIn(0, FRAME_PRESET_COUNT - 1)]
		val hue = hueBucket(doc)
		val grade = when (hue) {
			HueBucket.WARM -> if (VanDerCorput.value(step, 7) < 0.5f) Grade.GOLDEN else Grade.VIVID
			HueBucket.COOL -> if (VanDerCorput.value(step, 7) < 0.5f) Grade.BLUE_HOUR else Grade.MONO
			HueBucket.NEUTRAL -> if (VanDerCorput.value(step, 7) < 0.5f) Grade.FADED else Grade.NATURAL
		}
		val lightTone = when (hue) {
			HueBucket.WARM -> if (VanDerCorput.value(step, 11) < 0.5f) LightTone.LAMP else LightTone.CANDLE
			HueBucket.COOL -> if (VanDerCorput.value(step, 11) < 0.5f) LightTone.SHADE else LightTone.DAYLIGHT
			HueBucket.NEUTRAL -> LightTone.AUTO
		}
		val light = doc.light
		val newLight = if (light.pinned) {
			light.copy(tone = lightTone)
		} else {
			val theta = (VanDerCorput.value(step, 2) + 1f) * PI.toFloat()
			val r = sqrt(VanDerCorput.value(step, 3))
			light.copy(
				padX = cos(theta) * r,
				padY = sin(theta) * r,
				tone = lightTone,
			)
		}
		return doc.copy(
			layout = layout,
			frame = frame,
			film = doc.film.copy(grade = grade),
			light = newLight,
		)
	}

	/** Next layout from the nine-item bag, skipping the one already shown. */
	fun pickLayout(current: PosterLayout, step: Int): PosterLayout {
		val entries = PosterLayout.entries
		var index = floor(VanDerCorput.value(step, LAYOUT_COUNT) * LAYOUT_COUNT).toInt()
			.coerceIn(0, LAYOUT_COUNT - 1)
		if (entries[index] == current) {
			index = (index + 1) % LAYOUT_COUNT
		}
		return entries[index]
	}

	/**
	 * Warm, cool or neutral from the cover colour's luminance and hue distance from 50°:
	 * dark covers (L < 24) are neutral.
	 */
	fun hueBucket(doc: PosterDoc): HueBucket {
		val color = doc.panels.firstOrNull()?.dominantColor ?: return HueBucket.NEUTRAL
		val r = (color shr 16 and 0xFF) / 255f
		val g = (color shr 8 and 0xFF) / 255f
		val b = (color and 0xFF) / 255f
		val max = maxOf(r, g, b)
		val min = minOf(r, g, b)
		val luminance = (max + min) / 2f * 100f
		if (luminance < 24f) {
			return HueBucket.NEUTRAL
		}
		val delta = max - min
		if (delta < 1e-5f) {
			return HueBucket.NEUTRAL
		}
		val hue = when (max) {
			r -> 60f * (((g - b) / delta) % 6f)
			g -> 60f * ((b - r) / delta + 2f)
			else -> 60f * ((r - g) / delta + 4f)
		}.let { if (it < 0f) it + 360f else it }
		val distance = abs(hue - 50f).let { if (it > 180f) 360f - it else it }
		return if (distance <= 90f) HueBucket.WARM else HueBucket.COOL
	}

	enum class HueBucket {
		WARM,
		COOL,
		NEUTRAL,
	}
}
