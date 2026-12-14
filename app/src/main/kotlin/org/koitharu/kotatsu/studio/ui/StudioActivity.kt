package org.koitharu.kotatsu.studio.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.model.parcelable.ParcelableManga
import org.koitharu.kotatsu.core.nav.AppRouter.Companion.KEY_MANGA
import org.koitharu.kotatsu.core.ui.BaseActivityEntryPoint
import org.koitharu.kotatsu.core.util.ext.getParcelableExtraCompat
import org.koitharu.kotatsu.main.ui.nav.composeColorSchemeFromTheme
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.studio.data.StudioLibrarySource
import org.koitharu.kotatsu.studio.export.PngExporter
import org.koitharu.kotatsu.studio.export.VideoExporter
import org.koitharu.kotatsu.studio.model.ComicStatus
import org.koitharu.kotatsu.studio.model.StudioComic
import org.koitharu.kotatsu.studio.motion.StudioClock
import org.koitharu.kotatsu.studio.render.YomitoGlassRenderer
import java.io.File
import javax.inject.Inject

/**
 * Host of the Yomito Poster Studio, following [org.koitharu.kotatsu.poster.ui.PosterEditorActivity]:
 * themed Compose content over the studio document, with the renderer constructed here and the
 * covers loaded through [StudioViewModel].
 *
 * Export runs in [lifecycleScope] so a rotation does not kill a half-written video; the progress
 * dialog is driven by the same state.
 */
@AndroidEntryPoint
class StudioActivity : AppCompatActivity() {

	private val viewModel: StudioViewModel by viewModels()

	@Inject
	lateinit var librarySource: StudioLibrarySource

	override fun attachBaseContext(newBase: Context) {
		val settings = EntryPointAccessors.fromApplication<BaseActivityEntryPoint>(newBase.applicationContext).settings
		if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
			AppCompatDelegate.setApplicationLocales(settings.appLocales)
		}
		super.attachBaseContext(newBase)
	}

	override fun onCreate(savedInstanceState: Bundle?) {
		val settings = EntryPointAccessors.fromApplication<BaseActivityEntryPoint>(applicationContext).settings
		setTheme(settings.colorScheme.styleResId)
		if (settings.isAmoledTheme) {
			setTheme(R.style.ThemeOverlay_Kotatsu_Amoled)
		}
		enableEdgeToEdge(
			statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
			navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
		)
		super.onCreate(savedInstanceState)

		val renderer = YomitoGlassRenderer()
		// The Details menu passes the manga it was opened from; it fills slot #1.
		intent.getParcelableExtraCompat<ParcelableManga>(KEY_MANGA)?.manga?.let { manga ->
			viewModel.prefillSlot1(
				StudioComic(
					id = manga.id,
					title = manga.title,
					author = manga.authors.firstOrNull().orEmpty(),
					sourceName = manga.source.name,
					status = ComicStatus.UNKNOWN,
					readChapters = 0,
					totalChapters = 0,
					coverUrl = manga.coverUrl,
				),
			)
		}

		setContent {
			val isDark = isSystemInDarkTheme()
			val colorScheme = remember(this, isDark) { composeColorSchemeFromTheme(this, isDark) }
			val doc by viewModel.doc.collectAsState()
			val selectedSlot by viewModel.selectedSlot.collectAsState()
			var scene by remember { mutableStateOf<YomitoGlassRenderer.PreparedScene?>(null) }
			var exportProgress by remember { mutableStateOf<Float?>(null) }
			var exportJob by remember { mutableStateOf<Job?>(null) }
			var cancelRequested by remember { mutableStateOf(false) }

			// Re-bake only when what prepare() consumes changes. Drag offsets, motion,
			// cutout placement and duration are applied at draw time, so they must not
			// trigger a full re-bake on every gesture frame.
			LaunchedEffect(doc.shape, doc.comics, doc.bgUri, doc.cutoutUri, doc.glass) {
				val covers = withContext(Dispatchers.IO) { viewModel.loadCovers(doc) }
				val backdrop = withContext(Dispatchers.IO) {
					doc.bgUri?.let { decodeUri(it) }
				}
				val cutout = withContext(Dispatchers.IO) {
					doc.cutoutUri?.let { decodeUri(it) }
				}
				scene = withContext(Dispatchers.Default) {
					renderer.prepare(doc, covers, backdrop, cutout)
				}
			}

			MaterialTheme(colorScheme = colorScheme) {
				StudioScreen(
					doc = doc,
					selectedSlot = selectedSlot,
					scene = scene,
					librarySource = librarySource,
					loadCover = viewModel::loadCover,
					exportProgress = exportProgress,
					onSelectSlot = viewModel::selectSlot,
					onDragBy = viewModel::moveSelectedCard,
					onDragEnd = viewModel::dropSelectedCard,
					onShape = viewModel::setShape,
					onMode = viewModel::setMode,
					onAddComics = viewModel::addComics,
					onRemoveComic = viewModel::removeComic,
					onBg = viewModel::setBgUri,
					onCutout = viewModel::setCutoutUri,
					onAudio = viewModel::setAudioUri,
					onCutoutScale = viewModel::setCutoutScale,
					onCutoutOffsetX = { viewModel.setCutoutOffset(it, doc.cutoutOffsetY) },
					onCutoutOffsetY = { viewModel.setCutoutOffset(doc.cutoutOffsetX, it) },
					onWash = viewModel::setGlassWash,
					onGlare = viewModel::setGlassGlare,
					onBlur = viewModel::setGlassBlur,
					onBrightness = viewModel::setGlassBrightness,
					onSaturation = viewModel::setGlassSaturation,
					onCamera = viewModel::setMotionAmplitude,
					onSway = viewModel::setMotionSway,
					onBokeh = viewModel::setMotionBokeh,
					onGlareToggle = viewModel::setMotionGlare,
					onDuration = viewModel::setDuration,
					onHeadline = viewModel::setHeadline,
					onSubheadline = viewModel::setSubheadline,
					onExportPng = {
						lifecycleScope.launch {
							exportProgress = 0f
							try {
								// The live scene may be stale (or absent) when the user taps
								// export; bake one from the current document instead.
								val covers = withContext(Dispatchers.IO) { viewModel.loadCovers(doc) }
								val backdrop = withContext(Dispatchers.IO) {
									doc.bgUri?.let { decodeUri(it) }
								}
								val cutout = withContext(Dispatchers.IO) {
									doc.cutoutUri?.let { decodeUri(it) }
								}
								val bitmap = withContext(Dispatchers.Default) {
									val prepared = scene ?: renderer.prepare(doc, covers, backdrop, cutout)
									val bmp = android.graphics.Bitmap.createBitmap(
										doc.shape.width, doc.shape.height,
										android.graphics.Bitmap.Config.ARGB_8888,
									)
									prepared.draw(
										android.graphics.Canvas(bmp),
										StudioClock.frame(0f, doc.shape, doc.motion),
										doc,
										doc.cardOffsets,
									)
									bmp
								}
								val uri = PngExporter.export(this@StudioActivity, bitmap)
								bitmap.recycle()
								startActivity(
									PngExporter.shareIntent(
										this@StudioActivity, uri,
										getString(R.string.studio_title),
									),
								)
							} catch (e: Exception) {
								Toast.makeText(
									this@StudioActivity, R.string.studio_export_failed, Toast.LENGTH_SHORT,
								).show()
							} finally {
								exportProgress = null
							}
						}
					},
					onExportVideo = {
						cancelRequested = false
						exportProgress = 0f
						exportJob = lifecycleScope.launch {
							try {
								val prepared = scene ?: run {
									val covers = withContext(Dispatchers.IO) { viewModel.loadCovers(doc) }
									withContext(Dispatchers.Default) { renderer.prepare(doc, covers, null, null) }
								}
								val moviesDir = File(
									getExternalFilesDir(android.os.Environment.DIRECTORY_MOVIES)
										?: cacheDir,
									"Yomito",
								).apply { mkdirs() }
								val file = File(moviesDir, "yomito_${System.currentTimeMillis()}.mp4")
								val exporter = VideoExporter(
									doc = doc,
									scene = prepared,
									outputFile = file,
									audioUri = doc.audioUri,
									context = this@StudioActivity,
									onProgress = { exportProgress = it },
									isCancelled = { cancelRequested },
								)
								val result = exporter.export()
								// The file lives in the app's Movies folder; offer it through the share sheet.
								val uri = PngExporter.fileUri(this@StudioActivity, result)
								val send = Intent(Intent.ACTION_SEND)
									.setType("video/mp4")
									.putExtra(Intent.EXTRA_STREAM, uri)
									.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
								send.clipData = android.content.ClipData.newRawUri("Yomito", uri)
								startActivity(Intent.createChooser(send, getString(R.string.studio_title)))
								Toast.makeText(
									this@StudioActivity,
									R.string.studio_export_done,
									Toast.LENGTH_SHORT,
								).show()
							} catch (e: kotlinx.coroutines.CancellationException) {
								// User cancelled: nothing to report.
							} catch (e: Exception) {
								Toast.makeText(
									this@StudioActivity,
									R.string.studio_export_failed,
									Toast.LENGTH_SHORT,
								).show()
							} finally {
								exportProgress = null
								exportJob = null
							}
						}
					},
					onCancelExport = {
						cancelRequested = true
						exportJob?.cancel()
					},
					onBack = { finish() },
				)
			}
		}
	}

	/** Decodes a content Uri into a software bitmap (the renderer draws on a software Canvas). */
	private fun decodeUri(uri: android.net.Uri): Bitmap? = runCatching {
		contentResolver.openInputStream(uri)?.use { stream ->
			android.graphics.BitmapFactory.decodeStream(stream)
		}
	}.getOrNull()

	companion object {

		fun newIntent(context: Context): Intent = Intent(context, StudioActivity::class.java)

		fun newIntent(context: Context, manga: Manga): Intent =
			Intent(context, StudioActivity::class.java)
				.putExtra(KEY_MANGA, ParcelableManga(manga))
	}
}
