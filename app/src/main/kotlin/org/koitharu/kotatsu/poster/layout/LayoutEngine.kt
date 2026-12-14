package org.koitharu.kotatsu.poster.layout

import org.koitharu.kotatsu.poster.model.PanelSpot
import org.koitharu.kotatsu.poster.model.PosterLayout
import org.koitharu.kotatsu.poster.model.PosterShape
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The nine arrangements. Each generator only fills x, y, width and the three angles; elevation
 * stays at the default except where Hero and Pile lift the top card. After generating,
 * [fit] nudges and scales the set so every rotated card stays inside the poster.
 */
object LayoutEngine {

	private const val GOLDEN_ANGLE_DEG = (360f / (1.618f * 1.618f))

	private const val CARD_W = PanelSpot.LOCAL_WIDTH
	private const val CARD_H = PanelSpot.LOCAL_HEIGHT

	/** The default elevation every generator keeps unless noted. */
	private const val BASE_ELEVATION = PanelSpot.DEFAULT_ELEVATION

	fun arrange(layout: PosterLayout, count: Int, shape: PosterShape): List<PanelSpot> {
		val n = count.coerceAtLeast(1)
		val spots = when (layout) {
			PosterLayout.GRID -> grid(n, shape)
			PosterLayout.SHELF -> shelf(n, shape)
			PosterLayout.TOWER -> tower(n, shape)
			PosterLayout.HERO -> hero(n, shape)
			PosterLayout.HALO -> halo(n, shape)
			PosterLayout.CAROUSEL -> carousel(n, shape)
			PosterLayout.PILE -> pile(n, shape)
			PosterLayout.STEPS -> steps(n, shape)
			PosterLayout.RIBBON -> ribbon(n, shape)
		}
		return fit(spots, shape)
	}

	// region generators

	/** Uniform cells; the column count with the smallest area/ratio error wins. */
	private fun grid(n: Int, shape: PosterShape): List<PanelSpot> {
		var bestCols = 1
		var bestError = Float.MAX_VALUE
		for (cols in 1..n) {
			val rows = (n + cols - 1) / cols
			val cellW = shape.width / cols
			val cellH = effectiveHeight(shape) / rows
			val scale = minOf(cellW / CARD_W, cellH / CARD_H).coerceAtMost(2f)
			val cardW = CARD_W * scale
			val cardH = CARD_H * scale
			val error = abs(cellW * cellH - cardW * cardH) / (cellW * cellH) +
				abs(cardW / cardH - CARD_W / CARD_H) * 0.1f
			if (error < bestError) {
				bestError = error
				bestCols = cols
			}
		}
		val cols = bestCols
		val rows = (n + cols - 1) / cols
		val cellW = shape.width / cols
		val cellH = effectiveHeight(shape) / rows
		val scale = minOf(cellW / CARD_W, cellH / CARD_H).coerceAtMost(2f)
		val result = ArrayList<PanelSpot>(n)
		for (i in 0 until n) {
			val col = i % cols
			val row = i / cols
			result.add(
				PanelSpot(
					x = cellW * (col + 0.5f),
					y = cellH * (row + 0.5f),
					width = CARD_W * scale,
					elevation = BASE_ELEVATION,
					placed = true,
				),
			)
		}
		return result
	}

	/** Rows of leaning books: each card yaws outward from its row's centre. */
	private fun shelf(n: Int, shape: PosterShape): List<PanelSpot> {
		val perRow = ((shape.width / (CARD_W * 0.62f)).toInt()).coerceIn(1, n)
		val rows = (n + perRow - 1) / perRow
		val cellH = effectiveHeight(shape) / rows
		val scale = minOf(
			(shape.width / perRow) / (CARD_W * 1.15f),
			cellH / CARD_H,
		).coerceAtMost(1.6f)
		val result = ArrayList<PanelSpot>(n)
		for (i in 0 until n) {
			val row = i / perRow
			val inRow = i % perRow
			val countInRow = if (row == rows - 1) n - (rows - 1) * perRow else perRow
			val centre = countInRow / 2f
			val offset = inRow - centre + 0.5f * (countInRow % 2)
			val step = shape.width / perRow
			result.add(
				PanelSpot(
					x = step * (inRow + 0.5f),
					y = cellH * (row + 0.5f),
					width = CARD_W * scale,
					yaw = offset * 6f,
					elevation = BASE_ELEVATION,
					placed = true,
				),
			)
		}
		return result
	}

	/** Vertical columns with alternating x offset. */
	private fun tower(n: Int, shape: PosterShape): List<PanelSpot> {
		val columns = 3.coerceAtMost(n)
		val colW = shape.width / columns
		val rows = (n + columns - 1) / columns
		val cellH = effectiveHeight(shape) / rows
		val scale = minOf(colW / (CARD_W * 1.25f), cellH / CARD_H).coerceAtMost(1.5f)
		val result = ArrayList<PanelSpot>(n)
		for (i in 0 until n) {
			val col = i % columns
			val row = i / columns
			val side = if (col % 2 == 0) -1f else 1f
			result.add(
				PanelSpot(
					x = colW * (col + 0.5f) + side * colW * 0.08f,
					y = cellH * (row + 0.5f),
					width = CARD_W * scale,
					roll = side * 4f,
					elevation = BASE_ELEVATION,
					placed = true,
				),
			)
		}
		return result
	}

	/** One big centre card with small satellites around it. */
	private fun hero(n: Int, shape: PosterShape): List<PanelSpot> {
		val result = ArrayList<PanelSpot>(n)
		val heroScale = 1.25f
		result.add(
			PanelSpot(
				x = shape.width / 2f,
				y = shape.height / 2f,
				width = CARD_W * heroScale,
				elevation = BASE_ELEVATION * 1.5f,
				placed = true,
			),
		)
		val satellites = n - 1
		val ringR = minOf(shape.width, shape.height) * 0.38f
		for (i in 0 until satellites) {
			val angle = (i.toFloat() / satellites) * 2f * PI.toFloat() - PI.toFloat() / 2f
			result.add(
				PanelSpot(
					x = shape.width / 2f + cos(angle) * ringR * 1.35f,
					y = shape.height / 2f + sin(angle) * ringR,
					width = CARD_W * 0.45f,
					roll = (i % 2 * 2 - 1) * 6f,
					elevation = BASE_ELEVATION,
					placed = true,
				),
			)
		}
		return result
	}

	/** A ring; with many cards the radius grows into a spiral. */
	private fun halo(n: Int, shape: PosterShape): List<PanelSpot> {
		val result = ArrayList<PanelSpot>(n)
		val cx = shape.width / 2f
		val cy = shape.height / 2f
		val baseR = minOf(shape.width, shape.height) * 0.32f
		for (i in 0 until n) {
			val t = i.toFloat() / n
			val angle = t * 2f * PI.toFloat() - PI.toFloat() / 2f
			val r = baseR + baseR * (i / n.toFloat()) * 0.5f
			val scale = 0.55f + 0.2f * (1f - t)
			result.add(
				PanelSpot(
					x = cx + cos(angle) * r * 1.3f,
					y = cy + sin(angle) * r,
					width = CARD_W * scale,
					roll = (angle * 180f / PI.toFloat()) * 0.08f,
					elevation = BASE_ELEVATION,
					placed = true,
				),
			)
		}
		return result
	}

	/** Cards on a circular arc, yawed along the tangent like a carousel. */
	private fun carousel(n: Int, shape: PosterShape): List<PanelSpot> {
		val result = ArrayList<PanelSpot>(n)
		val cx = shape.width / 2f
		val cy = shape.height * 0.46f
		val r = minOf(shape.width * 0.42f, shape.height * 0.34f)
		for (i in 0 until n) {
			val angle = if (n == 1) 0f else (-90f + 180f * i / (n - 1)) * PI.toFloat() / 180f
			val x = cx + sin(angle) * r
			val y = cy - cos(angle) * r * 0.55f + r * 0.35f
			result.add(
				PanelSpot(
					x = x,
					y = y,
					width = CARD_W * 0.62f,
					yaw = (angle * 180f / PI.toFloat()).coerceIn(-75f, 75f) * 0.9f,
					elevation = BASE_ELEVATION,
					placed = true,
				),
			)
		}
		return result
	}

	/** The golden-angle spiral: card n sits at n·137.5°, radius √n. */
	private fun pile(n: Int, shape: PosterShape): List<PanelSpot> {
		val result = ArrayList<PanelSpot>(n)
		val cx = shape.width / 2f
		val cy = shape.height / 2f
		val baseScale = minOf(shape.width / (CARD_W * 2.1f), shape.height / (CARD_H * 2.1f)).coerceAtMost(1.1f)
		for (i in 0 until n) {
			val angle = i * GOLDEN_ANGLE_DEG * PI.toFloat() / 180f
			val radius = sqrt(i.toFloat()) * minOf(shape.width, shape.height) * 0.085f
			result.add(
				PanelSpot(
					x = cx + cos(angle) * radius,
					y = cy + sin(angle) * radius,
					width = CARD_W * baseScale,
					roll = (i % 7 - 3) * 3.5f,
					elevation = BASE_ELEVATION + i * 6f,
					placed = true,
				),
			)
		}
		return result
	}

	/** A rising diagonal staircase. */
	private fun steps(n: Int, shape: PosterShape): List<PanelSpot> {
		val result = ArrayList<PanelSpot>(n)
		val scale = minOf(
			shape.width / (CARD_W * (1.1f + n * 0.16f)),
			shape.height / (CARD_H * (0.9f + n * 0.1f)),
		).coerceIn(0.28f, 0.85f)
		for (i in 0 until n) {
			val t = if (n == 1) 0f else i.toFloat() / (n - 1)
			result.add(
				PanelSpot(
					x = shape.width * (0.22f + 0.56f * t),
					y = shape.height * (0.78f - 0.56f * t),
					width = CARD_W * scale,
					roll = -6f,
					elevation = BASE_ELEVATION + i * 8f,
					placed = true,
				),
			)
		}
		return result
	}

	/** Diagonal rows tilted -8°. */
	private fun ribbon(n: Int, shape: PosterShape): List<PanelSpot> {
		val result = ArrayList<PanelSpot>(n)
		val perRow = ((shape.width / (CARD_W * 0.55f)).toInt()).coerceIn(1, n)
		val rows = (n + perRow - 1) / perRow
		val cellH = effectiveHeight(shape) / rows
		val scale = minOf((shape.width / perRow) / (CARD_W * 1.05f), cellH / CARD_H).coerceAtMost(1.3f)
		for (i in 0 until n) {
			val row = i / perRow
			val inRow = i % perRow
			result.add(
				PanelSpot(
					x = (shape.width / perRow) * (inRow + 0.5f),
					y = cellH * (row + 0.5f),
					width = CARD_W * scale,
					roll = -8f,
					elevation = BASE_ELEVATION,
					placed = true,
				),
			)
		}
		return result
	}

	// endregion

	/** Room left under the top edge for the poster's own chrome. */
	private fun effectiveHeight(shape: PosterShape): Float =
		shape.height - (shape.width / 1080f) * 168f

	/** Nudges and scales a generated set so every card stays inside the poster. */
	private fun fit(spots: List<PanelSpot>, shape: PosterShape): List<PanelSpot> {
		if (spots.isEmpty()) {
			return spots
		}
		var maxOverrun = 0f
		for (card in spots) {
			val halfW = card.width * 0.62f
			val halfH = card.width * 0.93f
			val left = card.x - halfW
			val right = card.x + halfW
			val top = card.y - halfH
			val bottom = card.y + halfH
			maxOverrun = maxOf(
				maxOverrun,
				-left,
				right - shape.width,
				-top,
				bottom - shape.height,
			)
		}
		if (maxOverrun <= 0f) {
			return spots
		}
		val cx = shape.width / 2f
		val cy = shape.height / 2f
		val shrink = (minOf(shape.width, shape.height) - maxOverrun * 2f) /
			minOf(shape.width, shape.height)
		val factor = shrink.coerceIn(0.5f, 1f)
		return spots.map { card ->
			card.copy(
				x = cx + (card.x - cx) * factor,
				y = cy + (card.y - cy) * factor,
				width = (card.width * factor).coerceIn(PanelSpot.MIN_WIDTH, PanelSpot.MAX_WIDTH),
			)
		}
	}
}
