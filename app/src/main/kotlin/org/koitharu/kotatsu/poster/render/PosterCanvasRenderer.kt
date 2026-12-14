package org.koitharu.kotatsu.poster.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
import org.koitharu.kotatsu.poster.model.PanelSpot
import org.koitharu.kotatsu.poster.model.PosterDoc
import kotlin.math.max

/**
 * Draws the poster with plain [Canvas] calls: backdrop gradient, three-layer shadows, then each
 * comic card with its 3×3 projective matrix applied through `canvas.concat`. Covers are loaded
 * through Coil at 480×720 with `allowHardware(false)`, because a software Canvas cannot draw a
 * hardware bitmap and `saveLayer` needs software layers.
 */
class PosterCanvasRenderer(
	private val context: Context,
	private val imageLoader: ImageLoader,
) {

	private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
	private val coverPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

	/** Draws [doc] into [canvas]; [covers] must be keyed by panel id. */
	fun draw(canvas: Canvas, doc: PosterDoc, covers: Map<Long, Bitmap>) {
		canvas.save()
		canvas.clipRect(0f, 0f, doc.width, doc.height)
		drawBackdrop(canvas, doc)
		drawShadows(canvas, doc)
		drawCards(canvas, doc, covers)
		canvas.restore()
	}

	/** Renders [doc] into a fresh software bitmap at poster size. */
	fun renderToBitmap(doc: PosterDoc, covers: Map<Long, Bitmap>): Bitmap {
		val bitmap = Bitmap.createBitmap(
			doc.width.toInt().coerceAtLeast(1),
			doc.height.toInt().coerceAtLeast(1),
			Bitmap.Config.ARGB_8888,
		)
		draw(Canvas(bitmap), doc, covers)
		return bitmap
	}

	/** Loads the cover for [url] at card size, or null when it cannot be loaded. */
	suspend fun loadCover(url: String?): Bitmap? {
		if (url.isNullOrEmpty()) {
			return null
		}
		val request = ImageRequest.Builder(context)
			.data(url)
			.size(Size(COVER_WIDTH, COVER_HEIGHT))
			.allowHardware(false)
			.build()
		val result = runCatching { imageLoader.execute(request) }.getOrNull()
		return (result as? SuccessResult)?.let { success ->
			runCatching { success.image.toBitmap() }.getOrNull()
		}
	}

	/** Loads every panel's cover, keyed by panel id; failed loads are simply absent. */
	suspend fun loadCovers(doc: PosterDoc): Map<Long, Bitmap> {
		val result = LinkedHashMap<Long, Bitmap>(doc.panels.size)
		for (panel in doc.panels) {
			val bitmap = loadCover(panel.coverUrl) ?: continue
			result[panel.id] = bitmap
		}
		return result
	}

	private fun drawBackdrop(canvas: Canvas, doc: PosterDoc) {
		val coverColor = doc.panels.firstOrNull()?.dominantColor ?: DEFAULT_COVER_COLOR
		val backdropColor = doc.backdrop.color ?: coverColor
		val dark = darken(backdropColor, 0.55f)
		paint.reset()
		paint.isAntiAlias = true
		paint.shader = RadialGradient(
			doc.width * 0.5f,
			doc.height * 0.35f,
			max(doc.width, doc.height) * 0.75f,
			intArrayOf(lighten(backdropColor, 0.15f), backdropColor, dark),
			floatArrayOf(0f, 0.55f, 1f),
			Shader.TileMode.CLAMP,
		)
		canvas.drawRect(0f, 0f, doc.width, doc.height, paint)
		paint.shader = null
	}

	private fun drawShadows(canvas: Canvas, doc: PosterDoc) {
		for (card in doc.cards) {
			CardShadow.draw(canvas, card, doc.light, doc.frame, paint)
		}
	}

	private fun drawCards(canvas: Canvas, doc: PosterDoc, covers: Map<Long, Bitmap>) {
		val panels = doc.panels.associateBy { it.id }
		for (card in doc.cards) {
			val panelId = card.panelId ?: continue
			val cover = covers[panelId]
			val matrix = CardProjection.toMatrix(card, doc.frame)
			val save = canvas.save()
			canvas.concat(matrix)
			if (cover != null) {
				drawCard(canvas, cover, doc)
			} else {
				drawCardPlaceholder(canvas, card, doc, panels[panelId]?.title)
			}
			canvas.restoreToCount(save)
		}
	}

	private fun drawCard(canvas: Canvas, cover: Bitmap, doc: PosterDoc) {
		val corner = doc.frame.corner.coerceIn(8f, 120f)
		val rect = RectF(0f, 0f, PanelSpot.LOCAL_WIDTH, PanelSpot.LOCAL_HEIGHT)
		val clip = Path().apply { addRoundRect(rect, corner, corner, Path.Direction.CW) }

		canvas.save()
		canvas.clipPath(clip)
		// centreCrop the cover into the 480×720 card
		val scale = max(rect.width() / cover.width, rect.height() / cover.height)
		val dx = (rect.width() - cover.width * scale) / 2f
		val dy = (rect.height() - cover.height * scale) / 2f
		val m = android.graphics.Matrix().apply {
			setScale(scale, scale)
			postTranslate(dx, dy)
		}
		canvas.drawBitmap(cover, m, coverPaint)

		// glass shade
		paint.reset()
		paint.isAntiAlias = true
		val shadeAlpha = ((1f - twoPow(-2f * doc.frame.shade)) * 255f).toInt().coerceIn(0, 255)
		paint.color = (shadeAlpha shl 24)
		canvas.drawRect(rect, paint)

		// gloss: mirrored copy of the content, fading downward
		val glossAlpha = (85f * doc.frame.gloss).toInt().coerceIn(0, 255)
		if (glossAlpha > 0) {
			paint.color = (glossAlpha shl 24) or 0x00FFFFFF
			paint.shader = LinearGradient(
				0f,
				0f,
				0f,
				rect.height(),
				intArrayOf(0x00FFFFFF, 0x80FFFFFF.toInt(), 0x00FFFFFF),
				floatArrayOf(0f, 0.18f, 0.55f),
				Shader.TileMode.CLAMP,
			)
			canvas.drawRect(rect, paint)
			paint.shader = null
		}
		canvas.restore()

		// frame edge
		paint.reset()
		paint.isAntiAlias = true
		paint.style = Paint.Style.STROKE
		paint.strokeWidth = max(1f, doc.frame.edge * 0.25f)
		paint.color = edgeColor(doc)
		canvas.drawRoundRect(rect, corner, corner, paint)
		paint.style = Paint.Style.FILL
	}

	private fun drawCardPlaceholder(canvas: Canvas, card: PanelSpot, doc: PosterDoc, title: String?) {
		val corner = doc.frame.corner.coerceIn(8f, 120f)
		val rect = RectF(0f, 0f, PanelSpot.LOCAL_WIDTH, PanelSpot.LOCAL_HEIGHT)
		paint.reset()
		paint.isAntiAlias = true
		paint.color = 0xFF2B2B33.toInt()
		canvas.drawRoundRect(rect, corner, corner, paint)
		paint.color = 0x33FFFFFF
		paint.style = Paint.Style.STROKE
		paint.strokeWidth = 2f
		canvas.drawRoundRect(rect, corner, corner, paint)
		paint.style = Paint.Style.FILL
		if (!title.isNullOrEmpty()) {
			paint.color = 0xCCFFFFFF.toInt()
			paint.textSize = 26f
			paint.textAlign = Paint.Align.CENTER
			canvas.drawText(title, rect.centerX(), rect.centerY(), paint)
			paint.textAlign = Paint.Align.LEFT
		}
	}

	private fun edgeColor(doc: PosterDoc): Int {
		val alpha = (140 + 100 * doc.frame.gloss).toInt().coerceIn(0, 255)
		return (alpha shl 24) or 0x00FFFFFF
	}

	private fun twoPow(x: Float): Float = Math.pow(2.0, x.toDouble()).toFloat()

	private fun darken(color: Int, factor: Float): Int = scaleColor(color, 1f - factor)

	private fun lighten(color: Int, factor: Float): Int {
		val r = ((color shr 16 and 0xFF) + (255 - (color shr 16 and 0xFF)) * factor).toInt()
		val g = ((color shr 8 and 0xFF) + (255 - (color shr 8 and 0xFF)) * factor).toInt()
		val b = ((color and 0xFF) + (255 - (color and 0xFF)) * factor).toInt()
		return 0xFF000000.toInt() or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
	}

	private fun scaleColor(color: Int, factor: Float): Int {
		val r = ((color shr 16 and 0xFF) * factor).toInt().coerceIn(0, 255)
		val g = ((color shr 8 and 0xFF) * factor).toInt().coerceIn(0, 255)
		val b = ((color and 0xFF) * factor).toInt().coerceIn(0, 255)
		return 0xFF000000.toInt() or (r shl 16) or (g shl 8) or b
	}

	companion object {

		const val COVER_WIDTH = 480
		const val COVER_HEIGHT = 720

		private const val DEFAULT_COVER_COLOR = 0xFF3A3A44.toInt()
	}
}
