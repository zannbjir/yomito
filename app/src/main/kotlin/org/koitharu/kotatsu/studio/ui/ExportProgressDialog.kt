package org.koitharu.kotatsu.studio.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.koitharu.kotatsu.R

/**
 * Blocking progress dialog for exports: a determinate bar with a percentage and a cancel button.
 * Shown while [progress] is not null; cancelling sets the exporter's cancel flag through
 * [onCancel] (the export itself stops at the next frame boundary).
 */
@Composable
fun ExportProgressDialog(progress: Float?, onCancel: () -> Unit) {
	if (progress == null) {
		return
	}
	Dialog(
		onDismissRequest = {},
		properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
	) {
		Surface(
			shape = MaterialTheme.shapes.large,
			tonalElevation = 6.dp,
		) {
			Column(modifier = Modifier.padding(24.dp)) {
				Text(
					text = stringResource(R.string.studio_progress_export, (progress * 100).toInt()),
					style = MaterialTheme.typography.titleMedium,
				)
				LinearProgressIndicator(
					progress = { progress },
					modifier = Modifier.padding(vertical = 16.dp),
				)
				Row {
					TextButton(onClick = onCancel) {
						Text(stringResource(R.string.studio_export_cancel))
					}
				}
			}
		}
	}
}
