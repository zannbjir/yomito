package org.koitharu.kotatsu.poster.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.poster.model.PanelSpot
import org.koitharu.kotatsu.poster.model.PosterDoc
import org.koitharu.kotatsu.poster.render.PosterCanvasRenderer
import java.util.Locale
import kotlin.math.min

/**
 * The editor: the poster canvas in the middle, a single "Susun" tab with the card sliders under it.
 * Tapping a card selects it, dragging moves it, and every slider drives one undoable gesture.
 */
@Composable
fun PosterEditorScreen(
	doc: PosterDoc,
	selection: Int?,
	renderer: PosterCanvasRenderer,
	canUndo: Boolean,
	canRedo: Boolean,
	onSelect: (Float, Float) -> Unit,
	onDragBy: (Float, Float) -> Unit,
	onDragEnd: () -> Unit,
	onEditSelected: ((PanelSpot) -> PanelSpot) -> Unit,
	onRemoveSelected: () -> Unit,
	onShuffle: () -> Unit,
	onRearrange: () -> Unit,
	onUndo: () -> Unit,
	onRedo: () -> Unit,
	onBack: () -> Unit,
) {
	var covers by remember { mutableStateOf<Map<Long, Bitmap>>(emptyMap()) }

	LaunchedEffect(doc.panels, doc.shape) {
		covers = renderer.loadCovers(doc)
	}

	val selectedCard = selection?.let { doc.cards.getOrNull(it) }

	Column(modifier = Modifier.fillMaxSize()) {
		Surface(color = MaterialTheme.colorScheme.surface) {
			Row(
				modifier = Modifier
					.fillMaxWidth()
					.padding(horizontal = 4.dp, vertical = 4.dp),
				verticalAlignment = Alignment.CenterVertically,
			) {
				IconButton(onClick = onBack) {
					Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close))
				}
				Text(
					text = stringResource(R.string.poster_title),
					style = MaterialTheme.typography.titleMedium,
					modifier = Modifier.weight(1f),
				)
				TextButton(onClick = onUndo, enabled = canUndo) {
					Text(stringResource(R.string.undo))
				}
				TextButton(onClick = onRedo, enabled = canRedo) {
					Text(stringResource(R.string.redo))
				}
			}
		}
		PosterCanvas(
			doc = doc,
			selection = selection,
			renderer = renderer,
			covers = covers,
			onSelect = onSelect,
			onDragBy = onDragBy,
			onDragEnd = onDragEnd,
			modifier = Modifier
				.weight(1f)
				.fillMaxWidth()
				.padding(12.dp),
		)
		Controls(
			doc = doc,
			selected = selectedCard,
			selection = selection,
			onEditSelected = onEditSelected,
			onRemoveSelected = onRemoveSelected,
			onShuffle = onShuffle,
			onRearrange = onRearrange,
			onEndEdit = onDragEnd,
		)
	}
}

@Composable
private fun PosterCanvas(
	doc: PosterDoc,
	selection: Int?,
	renderer: PosterCanvasRenderer,
	covers: Map<Long, Bitmap>,
	onSelect: (Float, Float) -> Unit,
	onDragBy: (Float, Float) -> Unit,
	onDragEnd: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val ringColor = MaterialTheme.colorScheme.primary
	Canvas(
		modifier = modifier
			.pointerInput(doc.width, doc.height) {
				detectTapGestures { offset ->
					val scale = min(size.width / doc.width, size.height / doc.height)
					val ox = (size.width - doc.width * scale) / 2f
					val oy = (size.height - doc.height * scale) / 2f
					onSelect((offset.x - ox) / scale, (offset.y - oy) / scale)
				}
			}
			.pointerInput(doc.width, doc.height) {
				var scale = 1f
				detectDragGestures(
					onDragStart = { offset ->
						scale = min(size.width / doc.width, size.height / doc.height)
						val ox = (size.width - doc.width * scale) / 2f
						val oy = (size.height - doc.height * scale) / 2f
						onSelect((offset.x - ox) / scale, (offset.y - oy) / scale)
					},
					onDragEnd = { onDragEnd() },
					onDragCancel = { onDragEnd() },
					onDrag = { change, amount ->
						change.consume()
						onDragBy(amount.x / scale, amount.y / scale)
					},
				)
			},
	) {
		val scale = min(size.width / doc.width, size.height / doc.height)
		val ox = (size.width - doc.width * scale) / 2f
		val oy = (size.height - doc.height * scale) / 2f
		val native = drawContext.canvas.nativeCanvas
		drawRect(color = Color(0xFF101014), topLeft = Offset.Zero, size = size)
		native.save()
		native.translate(ox, oy)
		native.scale(scale, scale)
		renderer.draw(native, doc, covers)
		native.restore()

		val card = selection?.let { doc.cards.getOrNull(it) }
		if (card != null) {
			drawCircle(
				color = ringColor,
				radius = card.width * 0.52f * scale,
				center = Offset(ox + card.x * scale, oy + card.y * scale),
				style = Stroke(width = 3f),
			)
		}
	}
}

@Composable
private fun Controls(
	doc: PosterDoc,
	selected: PanelSpot?,
	selection: Int?,
	onEditSelected: ((PanelSpot) -> PanelSpot) -> Unit,
	onRemoveSelected: () -> Unit,
	onShuffle: () -> Unit,
	onRearrange: () -> Unit,
	onEndEdit: () -> Unit,
) {
	Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
		Column {
			TabRow(selectedTabIndex = 0) {
				Tab(
					selected = true,
					onClick = {},
					text = { Text(stringResource(R.string.poster_tab_arrange)) },
				)
			}
			Column(
				modifier = Modifier
					.fillMaxWidth()
					.heightIn(max = 340.dp)
					.verticalScroll(rememberScrollState())
					.padding(horizontal = 16.dp, vertical = 8.dp),
			) {
				val enabled = selected != null
				ControlSlider(
					label = stringResource(R.string.poster_width),
					value = selected?.width ?: PanelSpot.DEFAULT_WIDTH,
					range = PanelSpot.MIN_WIDTH..PanelSpot.MAX_WIDTH,
					enabled = enabled,
					onChange = { value -> onEditSelected { it.copy(width = value) } },
					onChangeFinished = onEndEdit,
				)
				ControlSlider(
					label = stringResource(R.string.poster_rotate),
					value = selected?.roll ?: 0f,
					range = -180f..180f,
					enabled = enabled,
					onChange = { value -> onEditSelected { it.copy(roll = value) } },
					onChangeFinished = onEndEdit,
				)
				ControlSlider(
					label = stringResource(R.string.poster_tilt_horizontal),
					value = selected?.yaw ?: 0f,
					range = -PanelSpot.MAX_TILT..PanelSpot.MAX_TILT,
					enabled = enabled,
					onChange = { value -> onEditSelected { it.copy(yaw = value) } },
					onChangeFinished = onEndEdit,
				)
				ControlSlider(
					label = stringResource(R.string.poster_tilt_vertical),
					value = selected?.pitch ?: 0f,
					range = -PanelSpot.MAX_TILT..PanelSpot.MAX_TILT,
					enabled = enabled,
					onChange = { value -> onEditSelected { it.copy(pitch = value) } },
					onChangeFinished = onEndEdit,
				)
				ControlSlider(
					label = stringResource(R.string.poster_elevation),
					value = selected?.elevation ?: PanelSpot.DEFAULT_ELEVATION,
					range = 0f..PanelSpot.MAX_ELEVATION,
					enabled = enabled,
					onChange = { value -> onEditSelected { it.copy(elevation = value) } },
					onChangeFinished = onEndEdit,
				)
				Text(
					text = if (selection == null) {
						stringResource(R.string.poster_no_selection)
					} else {
						stringResource(R.string.poster_selected, selection + 1, doc.cards.size)
					},
					style = MaterialTheme.typography.bodySmall,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
				)
				Spacer(Modifier.height(4.dp))
				Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
					TextButton(onClick = onShuffle) {
						Text(stringResource(R.string.poster_shuffle))
					}
					TextButton(onClick = onRearrange) {
						Text(stringResource(R.string.poster_rearrange))
					}
					TextButton(onClick = onRemoveSelected, enabled = enabled) {
						Text(stringResource(R.string.poster_remove_card))
					}
				}
			}
		}
	}
}

@Composable
private fun ControlSlider(
	label: String,
	value: Float,
	range: ClosedFloatingPointRange<Float>,
	enabled: Boolean,
	onChange: (Float) -> Unit,
	onChangeFinished: () -> Unit,
) {
	Column(modifier = Modifier.fillMaxWidth()) {
		Row(
			modifier = Modifier.fillMaxWidth(),
			horizontalArrangement = Arrangement.SpaceBetween,
		) {
			Text(text = label, style = MaterialTheme.typography.labelMedium)
			Text(
				text = String.format(Locale.ROOT, "%.0f", value),
				style = MaterialTheme.typography.labelMedium,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
			)
		}
		Slider(
			value = value.coerceIn(range.start, range.endInclusive),
			onValueChange = onChange,
			onValueChangeFinished = onChangeFinished,
			valueRange = range,
			enabled = enabled,
			modifier = Modifier.fillMaxWidth(),
		)
	}
}
