package org.koitharu.kotatsu.studio.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import org.koitharu.kotatsu.studio.model.CardSlot
import org.koitharu.kotatsu.studio.model.GlassSettings
import org.koitharu.kotatsu.studio.model.StudioComic
import java.util.Locale
import kotlin.math.min

/**
 * Paints one Liquid Glass comic card sprite at its design size ([CardSlot.cardW] x
 * [CardSlot.cardH]). The sprite is later projected by [Card3DProjection]; everything here is in
 * the card's local space, origin top-left.
 *
 * Layers, bottom to top (per the reference):
 * 1. Backdrop refraction: the blurred backdrop slice, counter-rotated by -tilt.
 * 2. White-purple linear wash.
 * 3. Radial glare blooms at (0.14, 0.88) and (0.86, 0.12), plus the top specular sheen.
 * 4. Double-specular edge rim (diagonal gradient stroke).
 * 5. Content: header brand row, cover, source pill, status badge + chapter, bookmark,
 *    title, author, progress bar and label, mini controls.
 */
object GlassCardPainter {

	/** Distance in card-space px between the sprite edge and the card's visible border. */
	private const val PAD = 18f

	/** Cover corner radius, 18dp at 1080 base (18dp = 18 * density; the canvas is 1080-wide). */
	private const val COVER_RADIUS = 40f

	/**
	 * Paints the card into a fresh ARGB_8888 bitmap of exactly cardW x cardH.
	 * [backdropSlice] must already be the blurred backdrop cut around the card's position;
	 * it is counter-rotated by -tilt so the refraction follows the glass.
	 */
	fun paint(
		comic: StudioComic,
		backdropSlice: Bitmap,
		slot: CardSlot,
		settings: GlassSettings,
		cover: Bitmap?,
		text: TextPainter,
	): Bitmap {
		val w = slot.cardW.toInt().coerceAtLeast(1)
		val h = slot.cardH.toInt().coerceAtLeast(1)
		val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
		val canvas = Canvas(bitmap)
		val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
		val radius = w * 0.11f
		val clip = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }

		canvas.save()
		canvas.clipPath(clip)

		// 1. Backdrop refraction: counter-rotate the slice by -tilt around the card centre.
		canvas.save()
		canvas.rotate(-Math.toDegrees(slot.tiltRad.toDouble()).toFloat(), w / 2f, h / 2f)
		val coverScale = maxOf(w.toFloat() / backdropSlice.width, h.toFloat() / backdropSlice.height) * 1.15f
		val dw = backdropSlice.width * coverScale
		val dh = backdropSlice.height * coverScale
		canvas.drawBitmap(
			backdropSlice,
			null,
			RectF((w - dw) / 2f, (h - dh) / 2f, (w + dw) / 2f, (h + dh) / 2f),
			Paint(Paint.FILTER_BITMAP_FLAG),
		)
		canvas.restore()

		// 2. White-purple linear wash (top-left to bottom-right).
		val washPaint = Paint(Paint.ANTI_ALIAS_FLAG)
		val washAlpha = (0.30f * settings.wash * 255).toInt().coerceIn(0, 255)
		val tint = settings.tintColor
		washPaint.shader = LinearGradient(
			0f, 0f, w.toFloat(), h.toFloat(),
			intArrayOf(
				withAlpha(0xFFFFFFFF.toInt(), washAlpha),
				withAlpha(tint, (washAlpha * 0.85f).toInt()),
				withAlpha(0xFFFFFFFF.toInt(), (washAlpha * 0.45f).toInt()),
			),
			floatArrayOf(0f, 0.55f, 1f),
			Shader.TileMode.CLAMP,
		)
		canvas.drawRect(rect, washPaint)
		washPaint.shader = null

		// 3. Radial glare blooms at the spec corners + top specular sheen.
		drawGlare(canvas, w * 0.14f, h * 0.88f, min(w, h) * 0.55f, settings.glare * 0.34f)
		drawGlare(canvas, w * 0.86f, h * 0.12f, min(w, h) * 0.48f, settings.glare * 0.30f)
		val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
		sheenPaint.shader = LinearGradient(
			0f, 0f, 0f, h * 0.22f,
			intArrayOf(0x66FFFFFF, 0x00FFFFFF),
			floatArrayOf(0f, 1f),
			Shader.TileMode.CLAMP,
		)
		canvas.drawRect(0f, 0f, w.toFloat(), h * 0.22f, sheenPaint)
		sheenPaint.shader = null

		// 5. Content.
		drawContent(canvas, comic, slot, cover, text, w.toFloat(), h.toFloat())

		canvas.restore()

		// 4. Double-specular edge rim: bright diagonal gradient stroke.
		val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
			style = Paint.Style.STROKE
			strokeWidth = settings.rimWidthPx
			shader = LinearGradient(
				0f, h.toFloat(), w.toFloat(), 0f,
				intArrayOf(0xE6FFFFFF.toInt(), 0x40FFFFFF, 0xE6FFFFFF.toInt()),
				floatArrayOf(0f, 0.5f, 1f),
				Shader.TileMode.CLAMP,
			)
		}
		val rimRect = RectF(rect).apply {
			inset(settings.rimWidthPx / 2f, settings.rimWidthPx / 2f)
		}
		canvas.drawRoundRect(rimRect, radius, radius, rimPaint)
		return bitmap
	}

	private fun drawGlare(canvas: Canvas, cx: Float, cy: Float, radius: Float, alpha: Float) {
		if (alpha <= 0f) return
		val paint = Paint(Paint.ANTI_ALIAS_FLAG)
		paint.shader = RadialGradient(
			cx, cy, radius,
			intArrayOf(withAlpha(0xFFFFFFFF.toInt(), (alpha * 255).toInt().coerceIn(0, 255)), 0x00FFFFFF),
			floatArrayOf(0f, 1f),
			Shader.TileMode.CLAMP,
		)
		canvas.drawCircle(cx, cy, radius, paint)
	}

	private fun drawContent(
		canvas: Canvas,
		comic: StudioComic,
		slot: CardSlot,
		cover: Bitmap?,
		text: TextPainter,
		w: Float,
		h: Float,
	) {
		val contentLeft = PAD + 6f
		val contentRight = w - PAD - 6f
		val contentWidth = contentRight - contentLeft
		val onCard = 0xF2FFFFFF.toInt()
		val dim = 0xB3FFFFFF.toInt()

		// Header: brand dot + "Yomito" left, three-dot menu right.
		val brandY = PAD + 24f
		canvas.drawCircle(contentLeft + 9f, brandY - 7f, 9f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = onCard })
		text.draw(canvas, "Yomito", contentLeft + 26f, brandY, 30f, 700, onCard)
		val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = dim }
		for (i in 0 until 3) {
			canvas.drawCircle(contentRight - 6f, brandY - 20f + i * 13f, 3.2f, dotPaint)
		}

		// Cover: portrait square-ish, rounded 18dp, occupies the upper half.
		val coverTop = brandY + 22f
		val coverH = h * 0.34f
		val coverW = min(contentWidth, coverH * 0.72f)
		val coverLeft = contentLeft
		val coverRect = RectF(coverLeft, coverTop, coverLeft + coverW, coverTop + coverH)
		val coverPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
		if (cover != null) {
			val shader = android.graphics.BitmapShader(cover, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
			val scale = maxOf(coverRect.width() / cover.width, coverRect.height() / cover.height)
			shader.setLocalMatrix(
				android.graphics.Matrix().apply {
					setScale(scale, scale)
					postTranslate(
						coverRect.left - (cover.width * scale - coverRect.width()) / 2f,
						coverRect.top - (cover.height * scale - coverRect.height()) / 2f,
					)
				},
			)
			coverPaint.shader = shader
		} else {
			coverPaint.color = 0xFF6E5B9F.toInt()
		}
		canvas.drawRoundRect(coverRect, COVER_RADIUS, COVER_RADIUS, coverPaint)
		if (cover == null) {
			text.drawCentered(canvas, initials(comic.title), coverRect.centerX(), coverRect.centerY() + 20f, 56f, 700, onCard)
		}

		// Source pill over the cover's top-left.
		val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCC1A1024.toInt() }
		val pillText = comic.sourceName.uppercase(Locale.ROOT).take(14)
		val pillW = text.widthOf(pillText, 20f, 600) + 26f
		val pillRect = RectF(coverLeft + 10f, coverTop + 10f, coverLeft + 10f + pillW, coverTop + 42f)
		canvas.drawRoundRect(pillRect, 16f, 16f, pillPaint)
		text.draw(canvas, pillText, pillRect.left + 13f, pillRect.centerY() + 7f, 20f, 600, onCard)

		// Status badge + chapter number over the cover's bottom-right.
		val statusText = when (comic.status) {
			org.koitharu.kotatsu.studio.model.ComicStatus.COMPLETED -> "COMPLETED"
			org.koitharu.kotatsu.studio.model.ComicStatus.ONGOING -> "ONGOING"
			org.koitharu.kotatsu.studio.model.ComicStatus.UNKNOWN -> "UNKNOWN"
		}
		val badgeText = "$statusText  Ch.${comic.readChapters}"
		val badgeW = text.widthOf(badgeText, 19f, 700) + 24f
		val badgeRect = RectF(coverRect.right - 10f - badgeW, coverRect.bottom - 40f, coverRect.right - 10f, coverRect.bottom - 10f)
		canvas.drawRoundRect(
			badgeRect, 15f, 15f,
			Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xE6B49BFF.toInt() },
		)
		text.draw(canvas, badgeText, badgeRect.left + 12f, badgeRect.centerY() + 6.5f, 19f, 700, 0xFF1A1024.toInt())

		// Bookmark button at the cover's right edge, above the badge.
		val bmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCC1A1024.toInt() }
		canvas.drawCircle(coverRect.right - 26f, coverTop + 26f, 16f, bmPaint)
		val bookmark = Path().apply {
			moveTo(coverRect.right - 31f, coverTop + 19f)
			lineTo(coverRect.right - 21f, coverTop + 19f)
			lineTo(coverRect.right - 21f, coverTop + 33f)
			lineTo(coverRect.right - 26f, coverTop + 29f)
			lineTo(coverRect.right - 31f, coverTop + 33f)
			close()
		}
		canvas.drawPath(bookmark, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = onCard })

		// Title (bold) + author.
		var y = coverRect.bottom + 34f
		text.draw(canvas, comic.title, contentLeft, y, 27f, 800, onCard, maxWidth = contentWidth)
		y += 26f
		text.draw(canvas, "by ${comic.author.ifBlank { "Unknown" }}", contentLeft, y, 19f, 500, dim, maxWidth = contentWidth)

		// Progress bar + label.
		y += 20f
		val barH = 9f
		val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF }
		canvas.drawRoundRect(RectF(contentLeft, y, contentRight, y + barH), barH / 2f, barH / 2f, barPaint)
		val progress = comic.progress.coerceIn(0f, 1f)
		barPaint.color = 0xFFD8C7FF.toInt()
		canvas.drawRoundRect(
			RectF(contentLeft, y, contentLeft + contentWidth * progress, y + barH),
			barH / 2f, barH / 2f, barPaint,
		)
		y += 28f
		text.draw(
			canvas,
			"Ch. ${comic.readChapters} / ${comic.totalChapters}",
			contentLeft, y, 18f, 600, onCard, tabular = true,
		)
		val percent = "${(progress * 100).toInt()}%"
		text.draw(canvas, percent, contentRight - text.widthOf(percent, 18f, 600), y, 18f, 600, dim, tabular = true)

		// Mini controls: |<   READ CH.X   >|
		val controlTop = h - PAD - 30f
		val controlRect = RectF(contentLeft, controlTop, contentRight, controlTop + 34f)
		canvas.drawRoundRect(
			controlRect, 17f, 17f,
			Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x2EFFFFFF },
		)
		val midY = controlRect.centerY() + 6f
		text.draw(canvas, "|<", controlRect.left + 16f, midY, 17f, 700, dim)
		text.draw(canvas, ">|", controlRect.right - 34f, midY, 17f, 700, dim)
		val readText = "READ CH.${comic.readChapters}"
		text.drawCentered(canvas, readText, controlRect.centerX(), midY, 17f, 700, onCard)
	}

	/** Up to two initials, same rule as the Wrap share card. */
	fun initials(title: String): String {
		val words = title.split(' ', ':').filter { it.isNotBlank() }
		return words.filter { !it.first().isLowerCase() }.ifEmpty { words }
			.take(2).joinToString("") { it.take(1) }
	}

	private fun withAlpha(color: Int, alpha: Int): Int =
		(color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)
}
