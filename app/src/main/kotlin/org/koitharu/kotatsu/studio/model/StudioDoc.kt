package org.koitharu.kotatsu.studio.model

import android.net.Uri

/** How a comic's reading state is shown on the card's status badge. */
enum class ComicStatus {
	ONGOING,
	COMPLETED,
	UNKNOWN,
}

/** Where the comic picker's list comes from. */
enum class ComicFilter {
	ALL,
	HISTORY,
	FAVOURITES,
}

/**
 * One comic the studio can put on a card. [coverUrl] is loaded through the app's image
 * loader; [coverBitmap] (a software bitmap, already loaded) short-circuits that for the
 * manually-edited case.
 */
data class StudioComic(
	val id: Long,
	val title: String,
	val author: String,
	val sourceName: String,
	val status: ComicStatus,
	val readChapters: Int,
	val totalChapters: Int,
	val coverUrl: String? = null,
	val coverBitmap: android.graphics.Bitmap? = null,
) {

	val progress: Float
		get() = if (totalChapters > 0) {
			(readChapters.toFloat() / totalChapters).coerceIn(0f, 1f)
		} else {
			0f
		}

	companion object {

		/** A placeholder comic used when the user has not picked one for a slot yet. */
		val EMPTY = StudioComic(
			id = -1L,
			title = "Yomito",
			author = "Pick a comic",
			sourceName = "Yomito",
			status = ComicStatus.UNKNOWN,
			readChapters = 0,
			totalChapters = 0,
		)
	}
}

/** The studio's render mode: floating cards or the editorial poster. */
enum class RenderMode {
	CARDS,
	POSTER,
}

/**
 * The whole studio document as one immutable value: what is on the canvas and how it
 * moves. Every edit produces a new copy, which keeps the renderer a pure function of
 * (doc, media, frame).
 */
data class StudioDoc(
	val shape: StudioShape = StudioShape.R9X16,
	val mode: RenderMode = RenderMode.CARDS,
	val comics: List<StudioComic> = listOf(StudioComic.EMPTY, StudioComic.EMPTY, StudioComic.EMPTY, StudioComic.EMPTY),
	val bgUri: Uri? = null,
	val cutoutUri: Uri? = null,
	val audioUri: Uri? = null,
	val cutoutScale: Float = 1f,
	val cutoutOffsetX: Float = 0f,
	val cutoutOffsetY: Float = 0f,
	val durationSec: Int = 6,
	val glass: GlassSettings = GlassSettings.DEFAULT,
	val motion: MotionSettings = MotionSettings.DEFAULT,
	val headline: String = "",
	val subheadline: String = "",
	/** Per-slot user drag offsets from the preview, added on top of the animated sway. */
	val cardOffsets: Map<Int, CardOffset> = emptyMap(),
) {

	companion object {

		const val MAX_COMICS = 5
		const val MIN_DURATION_SEC = 3
		const val MAX_DURATION_SEC = 15
	}
}
