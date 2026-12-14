package org.koitharu.kotatsu.studio.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import org.koitharu.kotatsu.studio.model.CardOffset
import org.koitharu.kotatsu.studio.model.RenderMode
import org.koitharu.kotatsu.studio.model.StudioComic
import org.koitharu.kotatsu.studio.model.StudioDoc
import org.koitharu.kotatsu.studio.motion.FrameState
import kotlin.math.min

/**
 * The studio's Canvas renderer: draws one full frame of a [StudioDoc] at the shape's exact
 * resolution (1080x1920 or 1080x1350) for the live preview, the PNG export and (through the
 * encoder surface) the MP4 export.
 *
 * Work is split in two, per the spec:
 * - [prepare] pre-bakes the expensive parts once per document edit: the blurred backdrop, the
 *   four projected card sprites, the cutout's drop shadow. Runs off the main thread.
 * - [PreparedScene.draw] composites one frame from the pre-baked parts: camera translate and
 *   zoom, bokeh motes, per-card sway, glare sweep, cutout parallax, footer. Cheap enough for 30fps.
 *
 * All bitmaps are software ARGB_8888: a hardware bitmap cannot be drawn on a software Canvas.
 */
class YomitoGlassRenderer {

	/**
	 * Everything expensive, baked once. [backdrop] is the full-canvas blurred background,
	 * [cardSprites] the projected glass cards (one per slot, null when no comic), [cutoutShadow]
	 * the soft shadow under the foreground, [cutout] the foreground itself.
	 */
	class PreparedScene(
		val doc: StudioDoc,
		val backdrop: Bitmap,
		val cardSprites: List<Bitmap?>,
		val cutout: Bitmap?,
		val cutoutShadow: Bitmap?,
	) {

		/**
		 * Composites one frame. [t] is the animation time in seconds (frame index / 30 for
		 * export, nanoTime-derived for the preview).
		 *
		 * [doc] is the live document: the baked bitmaps stay valid across edits that only
		 * change placement (cutout scale, mode, card offsets), so the preview does not have
		 * to re-bake on every gesture frame. Safe to call repeatedly from one thread.
		 */
		fun draw(
			canvas: Canvas,
			frames: FrameState,
			doc: StudioDoc = this.doc,
			cardOffsets: Map<Int, CardOffset> = doc.cardOffsets,
		) {
			val width = doc.shape.width.toFloat()
			val height = doc.shape.height.toFloat()
			canvas.save()
			canvas.clipRect(0f, 0f, width, height)

			// Backdrop with the handheld camera breathe.
			canvas.save()
			canvas.translate(width / 2f + frames.camX, height / 2f + frames.camY)
			canvas.scale(frames.camZoom, frames.camZoom)
			canvas.translate(-width / 2f, -height / 2f)
			framePaint.isFilterBitmap = true
			canvas.drawBitmap(backdrop, 0f, 0f, framePaint)
			canvas.restore()

			drawBokeh(canvas, frames, width, height)

			when (doc.mode) {
				RenderMode.CARDS -> drawCards(canvas, frames, doc, cardOffsets)
				RenderMode.POSTER -> drawPoster(canvas, frames, doc)
			}

			if (doc.mode == RenderMode.CARDS) {
				drawCutout(canvas, frames, doc)
				drawFooter(canvas, width, height)
			}
			canvas.restore()
		}

		private fun drawCards(
			canvas: Canvas,
			frames: FrameState,
			doc: StudioDoc,
			cardOffsets: Map<Int, CardOffset>,
		) {
			cardSprites.forEachIndexed { i, sprite ->
				if (sprite == null) return@forEachIndexed
				val slot = doc.shape.cardSlots[i]
				val sway = frames.cardSway.getOrElse(i) { 0f to 0f }
				val dTilt = frames.dTilt.getOrElse(i) { 0f }
				val offset = cardOffsets[i]
				val matrix = Card3DProjection.transformMatrix(
					slot,
					sway.first + (offset?.dx ?: 0f),
					sway.second + (offset?.dy ?: 0f),
					dTilt,
				)
				canvas.save()
				canvas.concat(matrix)
				canvas.translate(-slot.cardW / 2f, -slot.cardH / 2f)
				canvas.drawBitmap(sprite, 0f, 0f, framePaint)
				canvas.restore()
				if (doc.motion.glareEnabled) {
					drawGlareSweep(canvas, slot, matrix, frames)
				}
			}
		}

		/**
		 * The synchronized glare sweep: a diagonal band travelling bottom-left to top-right,
		 * clipped to the card's projected silhouette so it reads as light on glass, plus the
		 * anamorphic star glint at the card's top-right corner. [matrix] is the card's
		 * projection; the band is drawn in the card's own space.
		 */
		private fun drawGlareSweep(
			canvas: Canvas,
			slot: org.koitharu.kotatsu.studio.model.CardSlot,
			matrix: android.graphics.Matrix,
			frames: FrameState,
		) {
			val phase = frames.glarePhase
			val w = slot.cardW
			val h = slot.cardH
			val save = canvas.save()
			canvas.concat(matrix)
			canvas.translate(-w / 2f, -h / 2f)
			val radius = w * 0.11f
			canvas.clipPath(
				Path().apply { addRoundRect(RectF(0f, 0f, w, h), radius, radius, Path.Direction.CW) },
			)
			val band = (phase * 2.2f - 0.6f) * (w + h)
			val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
				shader = LinearGradient(
					band - w * 0.45f, band + h * 0.45f,
					band + w * 0.45f, band - h * 0.45f,
					intArrayOf(0x00FFFFFF, 0x59FFFFFF, 0x00FFFFFF),
					floatArrayOf(0f, 0.5f, 1f),
					Shader.TileMode.CLAMP,
				)
			}
			canvas.drawRect(0f, 0f, w, h, paint)
			canvas.restoreToCount(save)

			val glint = frames.starGlint
			if (glint > 0.25f) {
				val cx = slot.cx
				val cy = slot.cy
				val gx = cx + w * 0.32f
				val gy = cy - h * 0.30f
				val starAlpha = ((glint - 0.25f) / 0.75f * 200).toInt()
				val star = Paint(Paint.ANTI_ALIAS_FLAG).apply {
					color = Color.argb(starAlpha, 255, 255, 255)
					shader = RadialGradient(
						gx, gy, w * 0.22f,
						intArrayOf(Color.argb(starAlpha, 255, 255, 255), 0x00FFFFFF),
						floatArrayOf(0f, 1f),
						Shader.TileMode.CLAMP,
					)
				}
				canvas.drawCircle(gx, gy, w * 0.22f, star)
				// Anamorphic needles: thin horizontal + vertical cross.
				val needle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
					color = Color.argb((starAlpha * 0.8f).toInt(), 255, 255, 255)
				}
				canvas.drawRect(gx - w * 0.30f, gy - 1.2f, gx + w * 0.30f, gy + 1.2f, needle)
				canvas.drawRect(gx - 1.2f, gy - h * 0.18f, gx + 1.2f, gy + h * 0.18f, needle)
			}
		}

		/** A 1-5 tilted card stack, big headline, cutout in front, glass summary dock. */
		private fun drawPoster(canvas: Canvas, frames: FrameState, doc: StudioDoc) {
			val w = doc.shape.width.toFloat()
			val h = doc.shape.height.toFloat()

			// Headline.
			val headline = doc.headline.ifBlank { doc.comics.firstOrNull()?.author ?: "Yomito" }
			text.drawCentered(canvas, headline.uppercase(), w / 2f, h * 0.13f, 74f, 900, 0xF5FFFFFF.toInt(), maxWidth = w - 160f)
			val sub = doc.subheadline.ifBlank { "LIQUID GLASS EDITION" }
			text.drawCentered(canvas, sub, w / 2f, h * 0.13f + 46f, 26f, 600, 0xB3FFFFFF.toInt(), maxWidth = w - 160f)

			// Stat pills.
			var pillX = w / 2f - 250f
			val pillY = h * 0.13f + 72f
			val pillTexts = listOf(
				"${doc.comics.size} COMICS",
				"${doc.comics.sumOf { it.readChapters }} CH",
				"${doc.comics.sumOf { it.totalChapters }} TOTAL",
			)
			pillTexts.forEach { label ->
				val pw = text.widthOf(label, 22f, 700) + 36f
				canvas.drawRoundRect(
					RectF(pillX, pillY, pillX + pw, pillY + 44f), 22f, 22f,
					Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x3DFFFFFF },
				)
				text.draw(canvas, label, pillX + 18f, pillY + 29f, 22f, 700, 0xF2FFFFFF.toInt())
				pillX += pw + 14f
			}

			// Floating comics: 5 cards fanned slightly, lowest behind.
			val count = doc.comics.size.coerceIn(1, 5)
			val baseY = h * 0.56f
			val spread = min(w * 0.62f, 700f) / count
			for (i in count - 1 downTo 0) {
				val sprite = cardSprites.getOrNull(i) ?: continue
				val tilt = -18f + i * 9f
				val cx = w / 2f + (i - (count - 1) / 2f) * spread
				val cy = baseY + (i - (count - 1) / 2f) * 40f + kotlin.math.abs(i - (count - 1) / 2f) * -30f
				canvas.save()
				canvas.rotate(tilt, cx, cy)
				canvas.translate(cx - sprite.width / 2f, cy - sprite.height / 2f)
				canvas.scale(0.72f, 0.72f, sprite.width / 2f, sprite.height / 2f)
				canvas.drawBitmap(sprite, 0f, 0f, framePaint)
				canvas.restore()
			}

			// Cutout in front, centre.
			drawCutout(canvas, frames, doc)

			// Glass summary dock at the bottom.
			val dockRect = RectF(60f, h - 200f, w - 60f, h - 70f)
			canvas.drawRoundRect(
				dockRect, 65f, 65f,
				Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x40FFFFFF },
			)
			canvas.drawRoundRect(
				dockRect, 65f, 65f,
				Paint(Paint.ANTI_ALIAS_FLAG).apply {
					style = Paint.Style.STROKE
					strokeWidth = 2.4f
					color = 0x66FFFFFF
				},
			)
			text.draw(canvas, "Yomito", dockRect.left + 44f, dockRect.centerY() + 12f, 38f, 800, 0xF2FFFFFF.toInt())
			val right = "POSTER STUDIO"
			text.draw(canvas, right, dockRect.right - 44f - text.widthOf(right, 24f, 700), dockRect.centerY() + 8f, 24f, 700, 0xB3FFFFFF.toInt())
		}

		private fun drawCutout(canvas: Canvas, frames: FrameState, doc: StudioDoc) {
			val cutout = cutout ?: return
			val w = doc.shape.width.toFloat()
			val h = doc.shape.height.toFloat()
			val scale = doc.cutoutScale
			val dw = cutout.width * scale
			val dh = cutout.height * scale
			val left = w / 2f - dw / 2f + doc.cutoutOffsetX + frames.cutoutX
			val top = h * 0.52f - dh / 2f + doc.cutoutOffsetY + frames.cutoutY
			val shadow = cutoutShadow
			if (shadow != null) {
				canvas.drawBitmap(shadow, null, RectF(left - 24f, top + 26f, left + dw + 24f, top + dh + 26f), framePaint)
			}
			canvas.drawBitmap(cutout, null, RectF(left, top, left + dw, top + dh), framePaint)
		}

		private fun drawFooter(canvas: Canvas, w: Float, h: Float) {
			val paint = Paint(Paint.ANTI_ALIAS_FLAG)
			paint.shader = LinearGradient(
				0f, h * 0.82f, 0f, h,
				intArrayOf(0x00000000, 0xE6000000.toInt()),
				floatArrayOf(0f, 1f),
				Shader.TileMode.CLAMP,
			)
			canvas.drawRect(0f, h * 0.82f, w, h, paint)
			paint.shader = null
			canvas.drawCircle(w / 2f - 72f, h - 96f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() })
			text.drawCentered(canvas, "Yomito", w / 2f + 10f, h - 86f, 34f, 800, 0xF2FFFFFF.toInt())
		}

		private fun drawBokeh(canvas: Canvas, frames: FrameState, w: Float, h: Float) {
			val paint = Paint(Paint.ANTI_ALIAS_FLAG)
			frames.bokeh.forEach { mote ->
				val x = ((mote.x + frames.camX * 0.5f) % w + w) % w
				val y = ((mote.y + frames.camY * 0.5f) % h + h) % h
				val a = (mote.alpha * 255).toInt().coerceIn(0, 255)
				paint.shader = RadialGradient(
					x, y, mote.radius,
					intArrayOf(Color.argb(a, 216, 199, 255), Color.argb(0, 216, 199, 255)),
					floatArrayOf(0f, 1f),
					Shader.TileMode.CLAMP,
				)
				canvas.drawCircle(x, y, mote.radius, paint)
			}
			paint.shader = null
		}

		private val text = TextPainter()

		/** Shared paint for every bitmap blit; per-scene so preview and export never race. */
		private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
	}

	/**
	 * Pre-bakes everything expensive for [doc]. [covers] is indexed like [doc.comics] and holds
	 * each comic's cover (null when it failed to load); [backdropImage] is the user's wallpaper
	 * (null falls back to the first cover, then a branded gradient); [cutoutImage] is the
	 * transparent foreground.
	 */
	fun prepare(
		doc: StudioDoc,
		covers: List<Bitmap?>,
		backdropImage: Bitmap?,
		cutoutImage: Bitmap?,
	): PreparedScene {
		val text = TextPainter()
		val w = doc.shape.width
		val h = doc.shape.height

		// Backdrop: user photo, else cover #1, else branded gradient.
		val base = backdropImage
			?: covers.firstOrNull { it != null }
			?: gradientBackdrop(w, h, doc.comics.firstOrNull())
		val fitted = fitCenterCrop(base, w, h)
		val blurred = Blur.boxBlur(
			fitted,
			radius = doc.glass.blurRadius,
			brightness = doc.glass.brightness,
			saturation = doc.glass.saturation,
		)
		if (fitted !== base) fitted.recycle()

		// Card sprites: one per slot, projected by the 3D transform.
		val cardSprites = doc.shape.cardSlots.mapIndexed { i, slot ->
			val comic = doc.comics.getOrNull(i) ?: return@mapIndexed null
			if (comic === StudioComic.EMPTY) return@mapIndexed null
			val slice = sliceAround(blurred, slot.cx, slot.cy, slot.cardW * 1.8f, slot.cardH * 1.4f)
			val sprite = GlassCardPainter.paint(comic, slice, slot, doc.glass, covers.getOrNull(i), text)
			slice.recycle()
			sprite
		}

		// Cutout + its soft shadow.
		val cutoutShadow = cutoutImage?.let { cutout ->
			val shadow = Bitmap.createBitmap(cutout.width, cutout.height, Bitmap.Config.ARGB_8888)
			val shadowCanvas = Canvas(shadow)
			val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
				color = Color.BLACK
				alpha = 110
				maskFilter = android.graphics.BlurMaskFilter(18f, android.graphics.BlurMaskFilter.Blur.NORMAL)
			}
			shadowCanvas.drawBitmap(cutout, 0f, 0f, paint)
			shadow
		}

		return PreparedScene(doc, blurred, cardSprites, cutoutImage, cutoutShadow)
	}

	/** Convenience for the PNG export and tests: prepare + draw one frame into a fresh bitmap. */
	fun renderToBitmap(
		doc: StudioDoc,
		covers: List<Bitmap?>,
		backdropImage: Bitmap?,
		cutoutImage: Bitmap?,
		frames: FrameState,
	): Bitmap {
		val scene = prepare(doc, covers, backdropImage, cutoutImage)
		val bitmap = Bitmap.createBitmap(doc.shape.width, doc.shape.height, Bitmap.Config.ARGB_8888)
		scene.draw(Canvas(bitmap), frames)
		return bitmap
	}

	/** Centre-crops [src] into exactly [w]x[h]; recycles [src] when it had to be scaled. */
	private fun fitCenterCrop(src: Bitmap, w: Int, h: Int): Bitmap {
		val sw = src.width
		val sh = src.height
		val scale = maxOf(w.toFloat() / sw, h.toFloat() / sh)
		val dw = (sw * scale).toInt().coerceAtLeast(1)
		val dh = (sh * scale).toInt().coerceAtLeast(1)
		val scaled = Bitmap.createScaledBitmap(src, dw, dh, true)
		val x = ((dw - w) / 2).coerceAtLeast(0)
		val y = ((dh - h) / 2).coerceAtLeast(0)
		val cropped = Bitmap.createBitmap(scaled, x, y, w, h)
		if (scaled !== src) scaled.recycle()
		return cropped
	}

	/** The region of [src] around ([cx], [cy]) of size [sw]x[sh], clamped to the bitmap. */
	private fun sliceAround(src: Bitmap, cx: Float, cy: Float, sw: Float, sh: Float): Bitmap {
		val width = sw.toInt().coerceAtLeast(1).coerceAtMost(src.width)
		val height = sh.toInt().coerceAtLeast(1).coerceAtMost(src.height)
		val x = (cx - width / 2f).toInt().coerceIn(0, src.width - width)
		val y = (cy - height / 2f).toInt().coerceIn(0, src.height - height)
		return Bitmap.createBitmap(src, x, y, width, height)
	}

	/** A branded gradient when the user has neither a wallpaper nor any cover. */
	private fun gradientBackdrop(w: Int, h: Int, first: StudioComic?): Bitmap {
		val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
		val canvas = Canvas(bitmap)
		val paint = Paint(Paint.ANTI_ALIAS_FLAG)
		paint.shader = LinearGradient(
			0f, 0f, w.toFloat(), h.toFloat(),
			intArrayOf(0xFF2B1B4A.toInt(), 0xFF4A2E7A.toInt(), 0xFF1A1024.toInt()),
			floatArrayOf(0f, 0.55f, 1f),
			Shader.TileMode.CLAMP,
		)
		canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
		paint.shader = RadialGradient(
			w * 0.3f, h * 0.25f, h * 0.6f,
			intArrayOf(0x668F6BD6, 0x008F6BD6),
			floatArrayOf(0f, 1f),
			Shader.TileMode.CLAMP,
		)
		canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
		return bitmap
	}
}
