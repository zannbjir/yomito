package org.koitharu.kotatsu.studio.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.studio.data.StudioLibrarySource
import org.koitharu.kotatsu.studio.model.ComicFilter
import org.koitharu.kotatsu.studio.model.StudioComic
import org.koitharu.kotatsu.studio.model.StudioDoc
import org.koitharu.kotatsu.studio.render.GlassCardPainter

/**
 * Full-screen picker over the user's own library (history + favourites). One search field, three
 * filter chips, a multi-select list capped at [maxSelection], and an apply button. The list is
 * loaded from [source] whenever the query or the filter changes.
 */
@Composable
fun ComicPicker(
	source: StudioLibrarySource,
	selectedIds: Set<Long>,
	maxSelection: Int = StudioDoc.MAX_COMICS,
	loadCover: suspend (StudioComic) -> Bitmap?,
	onPick: (List<StudioComic>) -> Unit,
	onDismiss: () -> Unit,
) {
	var query by remember { mutableStateOf("") }
	var filter by remember { mutableStateOf(ComicFilter.ALL) }
	var comics by remember { mutableStateOf<List<StudioComic>>(emptyList()) }
	var selection by remember { mutableStateOf(selectedIds) }
	var loading by remember { mutableStateOf(true) }
	var loaded by remember { mutableStateOf<List<StudioComic>>(emptyList()) }

	LaunchedEffect(query, filter) {
		loading = true
		loaded = source.load(query, filter)
		comics = loaded
		loading = false
	}

	Dialog(
		onDismissRequest = onDismiss,
		properties = DialogProperties(usePlatformDefaultWidth = false),
	) {
		Surface(modifier = Modifier.fillMaxSize()) {
			Column(modifier = Modifier.fillMaxSize()) {
				Row(
					modifier = Modifier
						.fillMaxWidth()
						.padding(horizontal = 16.dp, vertical = 8.dp),
					verticalAlignment = Alignment.CenterVertically,
				) {
					Text(
						text = stringResource(R.string.studio_pick_comics),
						style = MaterialTheme.typography.titleLarge,
						modifier = Modifier.weight(1f),
					)
					TextButton(onClick = onDismiss) {
						Text(stringResource(R.string.close))
					}
				}
				OutlinedTextField(
					value = query,
					onValueChange = { query = it },
					label = { Text(stringResource(R.string.studio_search_comics)) },
					singleLine = true,
					modifier = Modifier
						.fillMaxWidth()
						.padding(horizontal = 16.dp),
				)
				Row(
					modifier = Modifier
						.fillMaxWidth()
						.padding(horizontal = 16.dp, vertical = 8.dp),
					horizontalArrangement = Arrangement.spacedBy(8.dp),
				) {
					ComicFilter.entries.forEach { entry ->
						FilterChip(
							selected = filter == entry,
							onClick = { filter = entry },
							label = {
								Text(
									when (entry) {
										ComicFilter.ALL -> stringResource(R.string.studio_filter_all)
										ComicFilter.HISTORY -> stringResource(R.string.studio_filter_history)
										ComicFilter.FAVOURITES -> stringResource(R.string.studio_filter_favourites)
									},
								)
							},
						)
					}
				}
				if (loading) {
					Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
						CircularProgressIndicator()
					}
				} else {
					LazyColumn(modifier = Modifier.weight(1f)) {
						items(comics, key = { it.id }) { comic ->
							val checked = comic.id in selection
							PickerRow(
								comic = comic,
								checked = checked,
								loadCover = loadCover,
								onToggle = {
									selection = if (checked) {
										selection - comic.id
									} else if (selection.size < maxSelection) {
										selection + comic.id
									} else {
										selection
									}
								},
							)
						}
					}
				}
				Row(
					modifier = Modifier
						.fillMaxWidth()
						.padding(16.dp),
					horizontalArrangement = Arrangement.End,
				) {
					TextButton(onClick = onDismiss) {
						Text(stringResource(R.string.studio_clear))
					}
					Spacer(Modifier.width(8.dp))
					TextButton(
						enabled = selection.isNotEmpty(),
						onClick = { onPick(comics.filter { it.id in selection }) },
					) {
						Text(stringResource(R.string.studio_apply))
					}
				}
			}
		}
	}
}

@Composable
private fun PickerRow(
	comic: StudioComic,
	checked: Boolean,
	loadCover: suspend (StudioComic) -> Bitmap?,
	onToggle: () -> Unit,
) {
	val cover by produceState<Bitmap?>(initialValue = null, comic.id) {
		value = runCatching { loadCover(comic) }.getOrNull()
	}
	Row(
		modifier = Modifier
			.fillMaxWidth()
			.padding(horizontal = 16.dp, vertical = 6.dp),
		verticalAlignment = Alignment.CenterVertically,
	) {
		Checkbox(checked = checked, onCheckedChange = { onToggle() })
		if (cover != null) {
			Image(
				bitmap = cover!!.asImageBitmap(),
				contentDescription = null,
				modifier = Modifier
					.size(width = 40.dp, height = 56.dp)
					.clip(RoundedCornerShape(8.dp)),
			)
		} else {
			Box(
				modifier = Modifier
					.size(width = 40.dp, height = 56.dp)
					.clip(RoundedCornerShape(8.dp))
					.background(
						Brush.linearGradient(
							listOf(Color(0xFF6E5B9F), Color(0xFF2B1B4A)),
						),
					),
				contentAlignment = Alignment.Center,
			) {
				Text(
					text = GlassCardPainter.initials(comic.title),
					color = Color.White,
					style = MaterialTheme.typography.titleMedium,
				)
			}
		}
		Column(
			modifier = Modifier
				.weight(1f)
				.padding(start = 12.dp),
		) {
			Text(
				text = comic.title,
				style = MaterialTheme.typography.titleSmall,
				fontWeight = FontWeight.SemiBold,
				maxLines = 1,
			)
			Text(
				text = listOf(comic.author, comic.sourceName).filter { it.isNotBlank() }.joinToString(" · "),
				style = MaterialTheme.typography.bodySmall,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
				maxLines = 1,
			)
		}
	}
}
