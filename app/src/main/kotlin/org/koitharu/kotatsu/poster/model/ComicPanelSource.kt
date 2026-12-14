package org.koitharu.kotatsu.poster.model

/**
 * One comic page (or cover) placed on a card. [coverUrl] is what Coil loads; the renderer always
 * asks for a 480×720 software bitmap because the card's local space is fixed at that size.
 */
data class ComicPanelSource(
	val id: Long,
	val title: String?,
	val chapterTitle: String?,
	val coverUrl: String?,
	val sourceUrl: String?,
	val dominantColor: Int? = null,
	val pageIndex: Int = 0,
)
