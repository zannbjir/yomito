package org.koitharu.kotatsu.studio.export

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koitharu.kotatsu.BuildConfig
import java.io.File
import java.io.IOException

/**
 * Saves a rendered studio PNG to the user's gallery and hands it to the share sheet.
 *
 * API 29+: inserted into [MediaStore.Images] under `Pictures/Yomito` (with the pending flag so a
 * half-written file never shows up), and shared as the content Uri directly.
 * Below 29: written to the app's cache and announced to the gallery through
 * [MediaScannerConnection], shared through the app's FileProvider.
 */
object PngExporter {

	private const val RELATIVE_DIR = "Pictures/Yomito"
	private const val MIME_PNG = "image/png"

	/**
	 * Saves [bitmap] and returns the Uri it landed on. The bitmap is not recycled here: the
	 * caller owns it (the preview may still be using it).
	 */
	suspend fun export(context: Context, bitmap: Bitmap, displayName: String = "yomito_studio"): Uri =
		withContext(Dispatchers.IO) {
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
				exportToMediaStore(context, bitmap, displayName)
			} else {
				exportLegacy(context, bitmap, displayName)
			}
		}

	private fun exportToMediaStore(context: Context, bitmap: Bitmap, displayName: String): Uri {
		val resolver = context.contentResolver
		val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
		val values = ContentValues().apply {
			put(MediaStore.Images.Media.DISPLAY_NAME, "$displayName.png")
			put(MediaStore.Images.Media.MIME_TYPE, MIME_PNG)
			put(MediaStore.Images.Media.RELATIVE_PATH, RELATIVE_DIR)
			put(MediaStore.Images.Media.IS_PENDING, 1)
		}
		val uri = resolver.insert(collection, values)
			?: throw IOException("Could not create the gallery entry")
		try {
			resolver.openOutputStream(uri)?.use { out ->
				if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
					throw IOException("PNG encoding failed")
				}
			} ?: throw IOException("Could not open $uri")
			values.clear()
			values.put(MediaStore.Images.Media.IS_PENDING, 0)
			resolver.update(uri, values, null, null)
		} catch (e: Throwable) {
			runCatching { resolver.delete(uri, null, null) }
			throw e
		}
		return uri
	}

	@Suppress("DEPRECATION")
	private fun exportLegacy(context: Context, bitmap: Bitmap, displayName: String): Uri {
		val picturesDir = File(
			Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
			"Yomito",
		)
		val dir = if (picturesDir.exists() || picturesDir.mkdirs()) {
			picturesDir
		} else {
			File(context.cacheDir, "share").apply { mkdirs() }
		}
		val file = File(dir, "$displayName.png")
		file.outputStream().use { out ->
			if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
				throw IOException("PNG encoding failed")
			}
		}
		if (dir != File(context.cacheDir, "share")) {
			MediaScannerConnection.scanFile(
				context,
				arrayOf(file.absolutePath),
				arrayOf(MIME_PNG),
				null,
			)
		}
		return fileUri(context, file)
	}

	/** The FileProvider Uri for a cache file, as the app's `.files` authority exposes them. */
	fun fileUri(context: Context, file: File): Uri =
		FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.files", file)

	/** Share sheet for an exported PNG. */
	fun shareIntent(context: Context, uri: Uri, title: String): Intent {
		val send = Intent(Intent.ACTION_SEND)
			.setType(MIME_PNG)
			.putExtra(Intent.EXTRA_STREAM, uri)
			.putExtra(Intent.EXTRA_TITLE, title)
			.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
		send.clipData = ClipData.newRawUri(title, uri)
		return Intent.createChooser(send, title).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
	}
}
