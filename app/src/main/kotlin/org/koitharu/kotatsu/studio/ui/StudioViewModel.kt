package org.koitharu.kotatsu.studio.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koitharu.kotatsu.studio.model.CardOffset
import org.koitharu.kotatsu.studio.model.ComicFilter
import org.koitharu.kotatsu.studio.model.RenderMode
import org.koitharu.kotatsu.studio.model.StudioComic
import org.koitharu.kotatsu.studio.model.StudioDoc
import org.koitharu.kotatsu.studio.model.StudioShape
import javax.inject.Inject

/**
 * The studio document is the source of truth for the renderer; every edit produces a new document
 * so the renderer never holds mutable state. The screen reads it and passes it to the preview.
 */
@HiltViewModel
class StudioViewModel @Inject constructor(
	@ApplicationContext private val context: Context,
	private val imageLoader: ImageLoader,
) : ViewModel() {

	private val _doc = MutableStateFlow(StudioDoc())
	val doc: StateFlow<StudioDoc> = _doc.asStateFlow()

	private val _selectedSlot = MutableStateFlow<Int?>(null)
	val selectedSlot: StateFlow<Int?> = _selectedSlot.asStateFlow()

	// ---- shape & mode ---------------------------------------------------

	fun setShape(shape: StudioShape) {
		_doc.update { it.copy(shape = shape) }
	}

	fun setMode(mode: RenderMode) {
		_doc.update { it.copy(mode = mode) }
	}

	// ---- comics -------------------------------------------------------

	fun addComics(new: List<StudioComic>) {
		_doc.update { doc ->
			val comics = doc.comics.toMutableList()
			val queue = new.toMutableList()
			for (i in comics.indices) {
				if (queue.isEmpty()) break
				if (comics[i] === StudioComic.EMPTY) {
					comics[i] = queue.removeAt(0)
				}
			}
			// More than the four slots: the extra comics still count in POSTER mode.
			while (queue.isNotEmpty() && comics.size < StudioDoc.MAX_COMICS) {
				comics += queue.removeAt(0)
			}
			doc.copy(comics = comics)
		}
	}

	fun removeComic(index: Int) {
		_doc.update { doc ->
			val comics = doc.comics.toMutableList()
			if (index in comics.indices) {
				comics[index] = StudioComic.EMPTY
			}
			doc.copy(comics = comics)
		}
	}

	fun replaceComic(index: Int, comic: StudioComic) {
		_doc.update { doc ->
			val comics = doc.comics.toMutableList()
			if (index in comics.indices) {
				comics[index] = comic
			}
			doc.copy(comics = comics)
		}
	}

	fun prefillSlot1(comic: StudioComic) {
		_doc.update { doc ->
			val comics = doc.comics.toMutableList()
			if (comics.isNotEmpty()) {
				comics[0] = comic
			}
			doc.copy(comics = comics)
		}
	}

	// ---- media ---------------------------------------------------------

	fun setBgUri(uri: android.net.Uri?) {
		_doc.update { it.copy(bgUri = uri) }
	}

	fun setCutoutUri(uri: android.net.Uri?) {
		_doc.update { it.copy(cutoutUri = uri) }
	}

	fun setAudioUri(uri: android.net.Uri?) {
		_doc.update { it.copy(audioUri = uri) }
	}

	fun setCutoutScale(scale: Float) {
		_doc.update { it.copy(cutoutScale = scale.coerceIn(0.2f, 3f)) }
	}

	fun setCutoutOffset(x: Float, y: Float) {
		_doc.update { it.copy(cutoutOffsetX = x, cutoutOffsetY = y) }
	}

	fun setHeadline(text: String) {
		_doc.update { it.copy(headline = text.take(80)) }
	}

	fun setSubheadline(text: String) {
		_doc.update { it.copy(subheadline = text.take(80)) }
	}

	// ---- settings ------------------------------------------------------

	fun setDuration(sec: Int) {
		_doc.update { it.copy(durationSec = sec.coerceIn(StudioDoc.MIN_DURATION_SEC, StudioDoc.MAX_DURATION_SEC)) }
	}

	fun setGlassWash(wash: Float) {
		_doc.update { it.copy(glass = it.glass.copy(wash = wash.coerceIn(0f, 2f))) }
	}

	fun setGlassGlare(glare: Float) {
		_doc.update { it.copy(glass = it.glass.copy(glare = glare.coerceIn(0f, 2f))) }
	}

	fun setGlassBlur(radius: Int) {
		_doc.update { it.copy(glass = it.glass.copy(blurRadius = radius.coerceIn(0, 48))) }
	}

	fun setGlassBrightness(b: Float) {
		_doc.update { it.copy(glass = it.glass.copy(brightness = b.coerceIn(0.5f, 2f))) }
	}

	fun setGlassSaturation(s: Float) {
		_doc.update { it.copy(glass = it.glass.copy(saturation = s.coerceIn(0f, 3f))) }
	}

	fun setMotionAmplitude(a: Float) {
		_doc.update { it.copy(motion = it.motion.copy(cameraAmplitude = a.coerceIn(0f, 2f))) }
	}

	fun setMotionSway(a: Float) {
		_doc.update { it.copy(motion = it.motion.copy(swayAmplitude = a.coerceIn(0f, 2f))) }
	}

	fun setMotionGlare(enabled: Boolean) {
		_doc.update { it.copy(motion = it.motion.copy(glareEnabled = enabled)) }
	}

	fun setMotionBokeh(count: Int) {
		_doc.update { it.copy(motion = it.motion.copy(bokehCount = count.coerceIn(0, 32))) }
	}

	// ---- selection ----------------------------------------------------

	fun selectSlot(index: Int?) {
		_selectedSlot.value = index
	}

	// ---- drag ---------------------------------------------------------

	fun moveSelectedCard(dx: Float, dy: Float) {
		val index = _selectedSlot.value ?: return
		_doc.update { doc ->
			val offsets = doc.cardOffsets.toMutableMap()
			val current = offsets[index] ?: CardOffset()
			offsets[index] = current.copy(
				dx = current.dx + dx,
				dy = current.dy + dy,
			)
			doc.copy(cardOffsets = offsets)
		}
	}

	fun dropSelectedCard() {
		_selectedSlot.value = null
	}

	// ---- cover loading -------------------------------------------------

	/**
	 * Loads one comic's cover into a software bitmap using the app's [ImageLoader].
	 * Returns null when [StudioComic.coverUrl] is null or loading fails.
	 */
	suspend fun loadCover(comic: StudioComic): Bitmap? {
		val url = comic.coverUrl ?: return null
		val request = ImageRequest.Builder(context)
			.data(url)
			.size(Size(COVER_WIDTH, COVER_HEIGHT))
			.allowHardware(false)
			.build()
		return (runCatching { imageLoader.execute(request) }.getOrNull() as? SuccessResult)
			?.let { runCatching { it.image.toBitmap() }.getOrNull() }
	}

	/**
	 * Loads all current comics' covers in parallel, returning a list in the same order as [doc].
	 */
	suspend fun loadCovers(doc: StudioDoc): List<Bitmap?> {
		return doc.comics.map { comic ->
			runCatching { loadCover(comic) }.getOrNull()
		}
	}

	companion object {
		const val COVER_WIDTH = 720
		const val COVER_HEIGHT = 1080
	}
}
