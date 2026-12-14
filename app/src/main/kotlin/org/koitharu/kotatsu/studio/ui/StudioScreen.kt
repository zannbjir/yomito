package org.koitharu.kotatsu.studio.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.studio.data.StudioLibrarySource
import org.koitharu.kotatsu.studio.model.RenderMode
import org.koitharu.kotatsu.studio.model.StudioComic
import org.koitharu.kotatsu.studio.model.StudioDoc
import org.koitharu.kotatsu.studio.model.StudioShape
import org.koitharu.kotatsu.studio.render.YomitoGlassRenderer
import java.util.Locale

/**
 * The studio: preview on top, the inspector as a bottom sheet with four tabs, and the export
 * actions in the top bar. All state lives in [StudioViewModel]; this screen is a pure view of
 * [doc] plus the export controller.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioScreen(
	doc: StudioDoc,
	selectedSlot: Int?,
	scene: YomitoGlassRenderer.PreparedScene?,
	librarySource: StudioLibrarySource,
	loadCover: suspend (StudioComic) -> Bitmap?,
	exportProgress: Float?,
	onSelectSlot: (Int?) -> Unit,
	onDragBy: (Float, Float) -> Unit,
	onDragEnd: () -> Unit,
	onShape: (StudioShape) -> Unit,
	onMode: (RenderMode) -> Unit,
	onAddComics: (List<StudioComic>) -> Unit,
	onRemoveComic: (Int) -> Unit,
	onBg: (android.net.Uri?) -> Unit,
	onCutout: (android.net.Uri?) -> Unit,
	onAudio: (android.net.Uri?) -> Unit,
	onCutoutScale: (Float) -> Unit,
	onCutoutOffsetX: (Float) -> Unit,
	onCutoutOffsetY: (Float) -> Unit,
	onWash: (Float) -> Unit,
	onGlare: (Float) -> Unit,
	onBlur: (Int) -> Unit,
	onBrightness: (Float) -> Unit,
	onSaturation: (Float) -> Unit,
	onCamera: (Float) -> Unit,
	onSway: (Float) -> Unit,
	onBokeh: (Int) -> Unit,
	onGlareToggle: (Boolean) -> Unit,
	onDuration: (Int) -> Unit,
	onHeadline: (String) -> Unit,
	onSubheadline: (String) -> Unit,
	onExportPng: () -> Unit,
	onExportVideo: () -> Unit,
	onCancelExport: () -> Unit,
	onBack: () -> Unit,
) {
	var showPicker by remember { mutableStateOf(false) }
	var showInspector by remember { mutableStateOf(true) }
	var inspectorTab by remember { mutableStateOf(0) }
	val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

	val bgPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
		onBg(uri)
	}
	val cutoutPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
		onCutout(uri)
	}
	val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
		onAudio(uri)
	}

	Column(modifier = Modifier.fillMaxSize()) {
		TopBar(
			doc = doc,
			onShape = onShape,
			onMode = onMode,
			onBack = onBack,
			onExportPng = onExportPng,
			onExportVideo = onExportVideo,
		)
		StudioPreview(
			doc = doc,
			scene = scene,
			fpsVisible = false,
			onSelect = { x, y -> onSelectSlot(nearestSlot(doc, x, y)) },
			onDragBy = onDragBy,
			onDragEnd = onDragEnd,
			modifier = Modifier
				.weight(1f)
				.fillMaxWidth(),
		)
		if (!showInspector) {
			Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
				Row(
					modifier = Modifier
						.fillMaxWidth()
						.padding(8.dp),
					horizontalArrangement = Arrangement.Center,
				) {
					TextButton(onClick = { showInspector = true }) {
						Text(stringResource(R.string.studio_tab_comics))
					}
				}
			}
		}
	}

	if (showInspector) {
		ModalBottomSheet(
			onDismissRequest = { showInspector = false },
			sheetState = sheetState,
		) {
			TabRow(selectedTabIndex = inspectorTab) {
				val tabs = listOf(
					R.string.studio_tab_comics,
					R.string.studio_tab_3d,
					R.string.studio_tab_glass,
					R.string.studio_tab_motion,
				)
				tabs.forEachIndexed { index, label ->
					Tab(
						selected = inspectorTab == index,
						onClick = { inspectorTab = index },
						text = { Text(stringResource(label)) },
					)
				}
			}
			Column(
				modifier = Modifier
					.fillMaxWidth()
					.heightIn(max = 380.dp)
					.verticalScroll(rememberScrollState())
					.padding(horizontal = 16.dp, vertical = 8.dp),
			) {
				when (inspectorTab) {
					0 -> ComicsTab(
						doc = doc,
						selectedSlot = selectedSlot,
						onPickComics = { showPicker = true },
						onRemoveComic = onRemoveComic,
						onPickBg = {
							bgPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
						},
						onPickCutout = {
							cutoutPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
						},
						onPickAudio = {
							audioPicker.launch(arrayOf("audio/*"))
						},
						onClearBg = { onBg(null) },
						onClearCutout = { onCutout(null) },
						onClearAudio = { onAudio(null) },
						onHeadline = onHeadline,
						onSubheadline = onSubheadline,
					)
					1 -> TransformTab(
						doc = doc,
						onCutoutScale = onCutoutScale,
						onCutoutOffsetX = onCutoutOffsetX,
						onCutoutOffsetY = onCutoutOffsetY,
					)
					2 -> GlassTab(
						doc = doc,
						onWash = onWash,
						onGlare = onGlare,
						onBlur = onBlur,
						onBrightness = onBrightness,
						onSaturation = onSaturation,
					)
					3 -> MotionTab(
						doc = doc,
						onCamera = onCamera,
						onSway = onSway,
						onBokeh = onBokeh,
						onGlareToggle = onGlareToggle,
						onDuration = onDuration,
					)
				}
			}
		}
	}

	if (showPicker) {
		ComicPicker(
			source = librarySource,
			selectedIds = doc.comics.filter { it !== StudioComic.EMPTY }.map { it.id }.toSet(),
			loadCover = loadCover,
			onPick = { picked ->
				showPicker = false
				onAddComics(picked)
			},
			onDismiss = { showPicker = false },
		)
	}

	ExportProgressDialog(progress = exportProgress, onCancel = onCancelExport)
}

@Composable
private fun TopBar(
	doc: StudioDoc,
	onShape: (StudioShape) -> Unit,
	onMode: (RenderMode) -> Unit,
	onBack: () -> Unit,
	onExportPng: () -> Unit,
	onExportVideo: () -> Unit,
) {
	Surface(color = MaterialTheme.colorScheme.surface) {
		Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
			Row(verticalAlignment = Alignment.CenterVertically) {
				IconButton(onClick = onBack) {
					Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close))
				}
				Text(
					text = stringResource(R.string.studio_title),
					style = MaterialTheme.typography.titleMedium,
					modifier = Modifier.weight(1f),
				)
				OutlinedButton(onClick = onExportPng) {
					Text(stringResource(R.string.studio_export_png))
				}
				Spacer(Modifier.width(8.dp))
				Button(onClick = onExportVideo) {
					Text(stringResource(R.string.studio_export_mp4))
				}
			}
			Row(
				modifier = Modifier
					.fillMaxWidth()
					.padding(horizontal = 4.dp),
				horizontalArrangement = Arrangement.spacedBy(8.dp),
			) {
				FilterChip(
					selected = doc.shape == StudioShape.R9X16,
					onClick = { onShape(StudioShape.R9X16) },
					label = { Text(stringResource(R.string.studio_shape_story)) },
				)
				FilterChip(
					selected = doc.shape == StudioShape.R4X5,
					onClick = { onShape(StudioShape.R4X5) },
					label = { Text(stringResource(R.string.studio_shape_feed)) },
				)
				Spacer(Modifier.weight(1f))
				FilterChip(
					selected = doc.mode == RenderMode.CARDS,
					onClick = { onMode(RenderMode.CARDS) },
					label = { Text(stringResource(R.string.studio_mode_cards)) },
				)
				FilterChip(
					selected = doc.mode == RenderMode.POSTER,
					onClick = { onMode(RenderMode.POSTER) },
					label = { Text(stringResource(R.string.studio_mode_poster)) },
				)
			}
		}
	}
}

@Composable
private fun ComicsTab(
	doc: StudioDoc,
	selectedSlot: Int?,
	onPickComics: () -> Unit,
	onRemoveComic: (Int) -> Unit,
	onPickBg: () -> Unit,
	onPickCutout: () -> Unit,
	onPickAudio: () -> Unit,
	onClearBg: () -> Unit,
	onClearCutout: () -> Unit,
	onClearAudio: () -> Unit,
	onHeadline: (String) -> Unit,
	onSubheadline: (String) -> Unit,
) {
	Column {
		doc.comics.forEachIndexed { index, comic ->
			Row(
				modifier = Modifier
					.fillMaxWidth()
					.padding(vertical = 2.dp),
				verticalAlignment = Alignment.CenterVertically,
			) {
				Text(
					text = "#${index + 1}",
					style = MaterialTheme.typography.labelMedium,
					modifier = Modifier.width(28.dp),
				)
				Text(
					text = if (comic === StudioComic.EMPTY) {
						stringResource(R.string.studio_slot_empty)
					} else {
						comic.title
					},
					style = MaterialTheme.typography.bodyMedium,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
					modifier = Modifier.weight(1f),
				)
				if (selectedSlot == index) {
					Text(
						text = "●",
						color = MaterialTheme.colorScheme.primary,
						modifier = Modifier.padding(end = 8.dp),
					)
				}
				if (comic !== StudioComic.EMPTY) {
					TextButton(onClick = { onRemoveComic(index) }) {
						Text(stringResource(R.string.studio_clear))
					}
				}
			}
		}
		TextButton(onClick = onPickComics) {
			Text(stringResource(R.string.studio_pick_comics))
		}
		Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
			TextButton(onClick = onPickBg) { Text(stringResource(R.string.studio_pick_bg)) }
			if (doc.bgUri != null) {
				TextButton(onClick = onClearBg) { Text("×") }
			}
			TextButton(onClick = onPickCutout) { Text(stringResource(R.string.studio_pick_cutout)) }
			if (doc.cutoutUri != null) {
				TextButton(onClick = onClearCutout) { Text("×") }
			}
			TextButton(onClick = onPickAudio) { Text(stringResource(R.string.studio_pick_audio)) }
			if (doc.audioUri != null) {
				TextButton(onClick = onClearAudio) { Text("×") }
			}
		}
		OutlinedTextField(
			value = doc.headline,
			onValueChange = onHeadline,
			label = { Text(stringResource(R.string.studio_headline)) },
			singleLine = true,
			modifier = Modifier.fillMaxWidth(),
		)
		OutlinedTextField(
			value = doc.subheadline,
			onValueChange = onSubheadline,
			label = { Text(stringResource(R.string.studio_subheadline)) },
			singleLine = true,
			modifier = Modifier.fillMaxWidth(),
		)
	}
}

@Composable
private fun TransformTab(
	doc: StudioDoc,
	onCutoutScale: (Float) -> Unit,
	onCutoutOffsetX: (Float) -> Unit,
	onCutoutOffsetY: (Float) -> Unit,
) {
	Column {
		StudioSlider(
			label = stringResource(R.string.studio_cutout_scale),
			value = doc.cutoutScale,
			range = 0.2f..3f,
			onChange = onCutoutScale,
		)
		StudioSlider(
			label = stringResource(R.string.studio_cutout_offset_x),
			value = doc.cutoutOffsetX,
			range = -400f..400f,
			onChange = onCutoutOffsetX,
		)
		StudioSlider(
			label = stringResource(R.string.studio_cutout_offset_y),
			value = doc.cutoutOffsetY,
			range = -400f..400f,
			onChange = onCutoutOffsetY,
		)
	}
}

@Composable
private fun GlassTab(
	doc: StudioDoc,
	onWash: (Float) -> Unit,
	onGlare: (Float) -> Unit,
	onBlur: (Int) -> Unit,
	onBrightness: (Float) -> Unit,
	onSaturation: (Float) -> Unit,
) {
	Column {
		StudioSlider(stringResource(R.string.studio_wash), doc.glass.wash, 0f..2f, onWash)
		StudioSlider(stringResource(R.string.studio_glare), doc.glass.glare, 0f..2f, onGlare)
		StudioSlider(
			stringResource(R.string.studio_blur),
			doc.glass.blurRadius.toFloat(),
			0f..48f,
			{ onBlur(it.toInt()) },
		)
		StudioSlider(stringResource(R.string.studio_brightness), doc.glass.brightness, 0.5f..2f, onBrightness)
		StudioSlider(stringResource(R.string.studio_saturation), doc.glass.saturation, 0f..3f, onSaturation)
	}
}

@Composable
private fun MotionTab(
	doc: StudioDoc,
	onCamera: (Float) -> Unit,
	onSway: (Float) -> Unit,
	onBokeh: (Int) -> Unit,
	onGlareToggle: (Boolean) -> Unit,
	onDuration: (Int) -> Unit,
) {
	Column {
		StudioSlider(
			label = stringResource(R.string.studio_camera),
			value = doc.motion.cameraAmplitude,
			range = 0f..2f,
			onChange = onCamera,
		)
		StudioSlider(
			label = stringResource(R.string.studio_sway),
			value = doc.motion.swayAmplitude,
			range = 0f..2f,
			onChange = onSway,
		)
		StudioSlider(
			label = stringResource(R.string.studio_bokeh),
			value = doc.motion.bokehCount.toFloat(),
			range = 0f..32f,
			onChange = { onBokeh(it.toInt()) },
		)
		Row(
			modifier = Modifier.fillMaxWidth(),
			horizontalArrangement = Arrangement.SpaceBetween,
			verticalAlignment = Alignment.CenterVertically,
		) {
			Text(stringResource(R.string.studio_glare_toggle), style = MaterialTheme.typography.labelMedium)
			Switch(checked = doc.motion.glareEnabled, onCheckedChange = onGlareToggle)
		}
		StudioSlider(
			label = stringResource(R.string.studio_duration),
			value = doc.durationSec.toFloat(),
			range = StudioDoc.MIN_DURATION_SEC.toFloat()..StudioDoc.MAX_DURATION_SEC.toFloat(),
			onChange = { onDuration(it.toInt()) },
		)
	}
}

@Composable
private fun StudioSlider(
	label: String,
	value: Float,
	range: ClosedFloatingPointRange<Float>,
	onChange: (Float) -> Unit,
) {
	Column(modifier = Modifier.fillMaxWidth()) {
		Row(
			modifier = Modifier.fillMaxWidth(),
			horizontalArrangement = Arrangement.SpaceBetween,
		) {
			Text(text = label, style = MaterialTheme.typography.labelMedium)
			Text(
				text = String.format(Locale.ROOT, "%.1f", value),
				style = MaterialTheme.typography.labelMedium,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
			)
		}
		Slider(
			value = value.coerceIn(range.start, range.endInclusive),
			onValueChange = onChange,
			valueRange = range,
			modifier = Modifier.fillMaxWidth(),
		)
	}
}

/** The slot whose centre is nearest to a tap in design space, or null when nothing is close. */
internal fun nearestSlot(doc: StudioDoc, x: Float, y: Float): Int? {
	var best = -1
	var bestDistance = Float.MAX_VALUE
	doc.shape.cardSlots.forEachIndexed { i, slot ->
		val comic = doc.comics.getOrNull(i) ?: return@forEachIndexed
		if (comic === StudioComic.EMPTY) return@forEachIndexed
		val dx = slot.cx - x
		val dy = slot.cy - y
		val distance = dx * dx + dy * dy
		val reach = slot.cardW * 0.9f
		if (distance < reach * reach && distance < bestDistance) {
			bestDistance = distance
			best = i
		}
	}
	return best.takeIf { it >= 0 }
}
