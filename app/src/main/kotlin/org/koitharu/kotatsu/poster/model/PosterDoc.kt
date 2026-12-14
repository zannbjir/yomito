package org.koitharu.kotatsu.poster.model

/**
 * The whole poster as one immutable value: the ratio, the pages, where their cards sit, and the
 * frame, light, film and backdrop numbers. Every edit produces a new copy, which is what makes
 * undo/redo a list of documents.
 */
data class PosterDoc(
	val version: Int = CURRENT_VERSION,
	val shape: PosterShape = PosterShape.R9X16,
	val panels: List<ComicPanelSource> = emptyList(),
	val cards: List<PanelSpot> = emptyList(),
	val layout: PosterLayout = PosterLayout.PILE,
	val frame: Frame = Frame.DEFAULT,
	val light: Lighting = Lighting.DEFAULT,
	val film: Film = Film.DEFAULT,
	val backdrop: Backdrop = Backdrop.DEFAULT,
) {

	val width: Float
		get() = shape.width

	val height: Float
		get() = shape.height

	companion object {

		const val CURRENT_VERSION = 1

		/** A document with one card per panel, piled by the golden-angle spiral. */
		fun of(panels: List<ComicPanelSource>, shape: PosterShape = PosterShape.R9X16): PosterDoc =
			PosterDoc(shape = shape, panels = panels)
	}
}

/** The nine arrangements the LayoutEngine can generate. */
enum class PosterLayout {
	GRID,
	SHELF,
	TOWER,
	HERO,
	HALO,
	CAROUSEL,
	PILE,
	STEPS,
	RIBBON,
}
