package org.koitharu.kotatsu.studio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.koitharu.kotatsu.studio.model.StudioDoc
import org.koitharu.kotatsu.studio.motion.StudioClock
import org.koitharu.kotatsu.studio.render.YomitoGlassRenderer
import kotlin.math.min

/**
 * The live preview: a Compose [Canvas] that re-draws the whole scene at the display's frame rate
 * through [withFrameNanos], using the pre-baked [scene]. One tap selects the nearest card, one
 * drag moves it; the drag delta is converted from device pixels to the 1080-wide design space.
 *
 * [fpsVisible] shows a small FPS counter (used while tuning the 30fps budget).
 */
@Composable
fun StudioPreview(
	doc: StudioDoc,
	scene: YomitoGlassRenderer.PreparedScene?,
	fpsVisible: Boolean,
	onSelect: (Float, Float) -> Unit,
	onDragBy: (Float, Float) -> Unit,
	onDragEnd: () -> Unit,
	modifier: Modifier = Modifier,
) {
	var t by remember { mutableFloatStateOf(0f) }
	var fpsText by remember { mutableStateOf("") }
	var canvasSize by remember { mutableStateOf(IntSize.Zero) }

	LaunchedEffect(Unit) {
		val start = withFrameNanos { it }
		var last = start
		var frames = 0
		while (true) {
			withFrameNanos { nanos ->
				t = (nanos - start) / 1_000_000_000f
				frames++
				if (nanos - last >= 1_000_000_000L) {
					fpsText = "$frames fps"
					frames = 0
					last = nanos
				}
			}
		}
	}

	Box(modifier = modifier.fillMaxSize()) {
		Canvas(
			modifier = Modifier
				.fillMaxSize()
				.onSizeChanged { canvasSize = it }
				.pointerInput(doc.shape, canvasSize) {
					detectTapGestures { offset ->
						val (scale, ox, oy) = fitParams(doc, canvasSize)
						onSelect((offset.x - ox) / scale, (offset.y - oy) / scale)
					}
				}
				.pointerInput(doc.shape, canvasSize) {
					var scale = 1f
					detectDragGestures(
						onDragStart = { offset ->
							val (s, ox, oy) = fitParams(doc, canvasSize)
							scale = s
							onSelect((offset.x - ox) / s, (offset.y - oy) / s)
						},
						onDragEnd = onDragEnd,
						onDragCancel = onDragEnd,
						onDrag = { change, amount ->
							change.consume()
							onDragBy(amount.x / scale, amount.y / scale)
						},
					)
				},
		) {
			drawRect(color = Color(0xFF101014), topLeft = Offset.Zero, size = size)
			val prepared = scene ?: return@Canvas
			val (scale, ox, oy) = fitParams(doc, canvasSize)
			val native = drawContext.canvas.nativeCanvas
			native.save()
			native.translate(ox, oy)
			native.scale(scale, scale)
			prepared.draw(
				native,
				StudioClock.frame(t, doc.shape, doc.motion),
				doc,
				doc.cardOffsets,
			)
			native.restore()
		}
		if (fpsVisible) {
			Text(
				text = fpsText,
				style = MaterialTheme.typography.labelSmall,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
				modifier = Modifier
					.align(Alignment.TopEnd)
					.padding(8.dp),
			)
		}
	}
}

/** The (scale, offsetX, offsetY) fitting the design canvas into the view. */
internal fun fitParams(doc: StudioDoc, viewSize: IntSize): Triple<Float, Float, Float> {
	if (viewSize.width == 0 || viewSize.height == 0) {
		return Triple(1f, 0f, 0f)
	}
	val scale = min(
		viewSize.width.toFloat() / doc.shape.width,
		viewSize.height.toFloat() / doc.shape.height,
	)
	val ox = (viewSize.width - doc.shape.width * scale) / 2f
	val oy = (viewSize.height - doc.shape.height * scale) / 2f
	return Triple(scale, ox, oy)
}
