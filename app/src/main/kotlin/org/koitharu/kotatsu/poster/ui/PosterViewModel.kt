package org.koitharu.kotatsu.poster.ui

import androidx.lifecycle.SavedStateHandle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.koitharu.kotatsu.core.nav.MangaIntent
import org.koitharu.kotatsu.core.ui.BaseViewModel
import org.koitharu.kotatsu.poster.layout.LayoutEngine
import org.koitharu.kotatsu.poster.layout.Shuffle
import org.koitharu.kotatsu.poster.model.ComicPanelSource
import org.koitharu.kotatsu.poster.model.PanelSpot
import org.koitharu.kotatsu.poster.model.PosterDoc
import org.koitharu.kotatsu.poster.model.PosterLayout
import org.koitharu.kotatsu.poster.model.PosterShape
import javax.inject.Inject

/**
 * Holds the poster document and its undo/redo history. Every edit produces a new document, which
 * is what makes undo a list of documents. Continuous gestures (a drag, a slider) open one edit
 * session so the whole gesture is a single history entry.
 */
@HiltViewModel
class PosterViewModel @Inject constructor(
	savedStateHandle: SavedStateHandle,
) : BaseViewModel() {

	private val manga = MangaIntent(savedStateHandle).manga

	private val _doc = MutableStateFlow(PosterDoc())
	val doc: StateFlow<PosterDoc>
		get() = _doc

	private val _selection = MutableStateFlow<Int?>(null)

	/** Index into [PosterDoc.cards] of the card being edited, or null when none. */
	val selection: StateFlow<Int?>
		get() = _selection

	/** Past documents, newest last. */
	private val undoStack = ArrayDeque<PosterDoc>()

	/** Future documents, oldest first. */
	private val redoStack = ArrayDeque<PosterDoc>()

	private val _canUndo = MutableStateFlow(false)
	val canUndo: StateFlow<Boolean>
		get() = _canUndo

	private val _canRedo = MutableStateFlow(false)
	val canRedo: StateFlow<Boolean>
		get() = _canRedo

	/** How many times Acak has been pressed: seeds every deterministic choice. */
	private var shuffleStep = 0

	/** True while a drag or slider gesture is in progress, so it stays one history entry. */
	private var editing = false

	init {
		val panels = buildInitialPanels()
		if (panels.isNotEmpty()) {
			val base = PosterDoc(panels = panels, layout = PosterLayout.PILE)
			_doc.value = base.copy(cards = spotsFor(base))
		}
	}

	/** The cover(s) this poster starts from: the manga cover first, chapters later. */
	private fun buildInitialPanels(): List<ComicPanelSource> {
		val m = manga ?: return emptyList()
		return listOf(
			ComicPanelSource(
				id = m.id,
				title = m.title,
				chapterTitle = null,
				coverUrl = m.largeCoverUrl ?: m.coverUrl,
				sourceUrl = m.source.name,
			),
		)
	}

	/** Replaces the whole document, pushing the previous one onto the undo stack. */
	fun commit(next: PosterDoc) {
		val current = _doc.value
		if (current == next) {
			return
		}
		undoStack.addLast(current)
		if (undoStack.size > HISTORY_LIMIT) {
			undoStack.removeFirst()
		}
		redoStack.clear()
		_doc.value = next
		publishHistoryFlags()
	}

	fun undo() {
		endEdit()
		val previous = undoStack.removeLastOrNull() ?: return
		redoStack.addFirst(_doc.value)
		_doc.value = previous
		_selection.value = null
		publishHistoryFlags()
	}

	fun redo() {
		endEdit()
		val next = redoStack.removeFirstOrNull() ?: return
		undoStack.addLast(_doc.value)
		_doc.value = next
		_selection.value = null
		publishHistoryFlags()
	}

	private fun publishHistoryFlags() {
		_canUndo.value = undoStack.isNotEmpty()
		_canRedo.value = redoStack.isNotEmpty()
	}

	/** Selects the card nearest to (x, y), or clears the selection when none is close. */
	fun selectCard(x: Float, y: Float) {
		endEdit()
		val cards = _doc.value.cards
		var best = -1
		var bestDistance = Float.MAX_VALUE
		for (i in cards.indices) {
			val card = cards[i]
			val dx = card.x - x
			val dy = card.y - y
			val distance = dx * dx + dy * dy
			val reach = card.width * 0.75f
			if (distance < reach * reach && distance < bestDistance) {
				bestDistance = distance
				best = i
			}
		}
		_selection.value = best.takeIf { it >= 0 }
	}

	/** Starts an edit session: the document before the gesture becomes one undo entry. */
	private fun beginEditIfNeeded() {
		if (editing) {
			return
		}
		editing = true
		undoStack.addLast(_doc.value)
		if (undoStack.size > HISTORY_LIMIT) {
			undoStack.removeFirst()
		}
		redoStack.clear()
	}

	/** Closes the current edit session, dropping it if nothing actually changed. */
	fun endEdit() {
		if (!editing) {
			return
		}
		editing = false
		if (undoStack.lastOrNull() == _doc.value) {
			undoStack.removeLast()
		}
		publishHistoryFlags()
	}

	/** Applies [transform] to the selected card live, as part of one undoable gesture. */
	fun editSelectedCard(transform: (PanelSpot) -> PanelSpot) {
		val index = _selection.value ?: return
		val doc = _doc.value
		val card = doc.cards.getOrNull(index) ?: return
		val next = transform(card)
		if (next == card) {
			return
		}
		beginEditIfNeeded()
		_doc.value = doc.copy(
			cards = doc.cards.toMutableList().also { it[index] = next },
		)
	}

	/** Moves the selected card by (dx, dy) in poster space, as part of the current gesture. */
	fun translateSelectedCard(dx: Float, dy: Float) {
		editSelectedCard { it.copy(x = it.x + dx, y = it.y + dy) }
	}

	/** Removes the selected card. */
	fun removeSelectedCard() {
		endEdit()
		val index = _selection.value ?: return
		val doc = _doc.value
		if (index >= doc.cards.size) {
			return
		}
		commit(doc.copy(cards = doc.cards.toMutableList().also { it.removeAt(index) }))
		_selection.value = null
	}

	/** Regenerates the arrangement for [layout], keeping each card's panel. */
	fun arrange(layout: PosterLayout) {
		endEdit()
		val next = _doc.value.copy(layout = layout)
		commit(next.copy(cards = spotsFor(next)))
	}

	/** "Susun ulang": re-run the current layout. */
	fun rearrange() = arrange(_doc.value.layout)

	/** "Acak": one deterministic shuffle step over layout, frame, light and grade. */
	fun shuffle() {
		endEdit()
		shuffleStep += 1
		val shuffled = Shuffle.apply(_doc.value, shuffleStep)
		commit(shuffled.copy(cards = spotsFor(shuffled)))
	}

	/** Sets the poster ratio and re-fits the arrangement. */
	fun setShape(shape: PosterShape) {
		endEdit()
		val resized = _doc.value.copy(shape = shape)
		commit(resized.copy(cards = spotsFor(resized)))
	}

	/** Fresh spots for every card of [doc], keeping each card's panel binding. */
	private fun spotsFor(doc: PosterDoc): List<PanelSpot> {
		val spots = LayoutEngine.arrange(doc.layout, doc.panels.size.coerceAtLeast(1), doc.shape)
		if (doc.cards.isEmpty()) {
			return spots.mapIndexed { i, spot -> spot.copy(panelId = doc.panels.getOrNull(i)?.id) }
		}
		return doc.cards.zip(spots) { card, spot -> spot.copy(panelId = card.panelId) }
	}

	companion object {

		private const val HISTORY_LIMIT = 50
	}
}
