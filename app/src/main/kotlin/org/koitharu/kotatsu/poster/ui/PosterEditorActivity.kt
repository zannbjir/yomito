package org.koitharu.kotatsu.poster.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import coil3.ImageLoader
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.EntryPointAccessors
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.model.parcelable.ParcelableManga
import org.koitharu.kotatsu.core.nav.AppRouter.Companion.KEY_MANGA
import org.koitharu.kotatsu.core.ui.BaseActivityEntryPoint
import org.koitharu.kotatsu.main.ui.nav.composeColorSchemeFromTheme
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.poster.render.PosterCanvasRenderer
import javax.inject.Inject

/**
 * The Poster Komik editor: a Compose canvas over the poster document, driven by
 * [PosterViewModel]. Covers are loaded through Coil into software bitmaps because the poster is
 * drawn on a plain [android.graphics.Canvas].
 */
@AndroidEntryPoint
class PosterEditorActivity : AppCompatActivity() {

	private val viewModel: PosterViewModel by viewModels()

	@Inject
	lateinit var imageLoader: ImageLoader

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

		val renderer = PosterCanvasRenderer(applicationContext, imageLoader)

		setContent {
			val isDark = isSystemInDarkTheme()
			val colorScheme = remember(this, isDark) { composeColorSchemeFromTheme(this, isDark) }
			val doc by viewModel.doc.collectAsState()
			val selection by viewModel.selection.collectAsState()
			val canUndo by viewModel.canUndo.collectAsState()
			val canRedo by viewModel.canRedo.collectAsState()

			MaterialTheme(colorScheme = colorScheme) {
				PosterEditorScreen(
					doc = doc,
					selection = selection,
					renderer = renderer,
					canUndo = canUndo,
					canRedo = canRedo,
					onSelect = viewModel::selectCard,
					onDragBy = viewModel::translateSelectedCard,
					onDragEnd = viewModel::endEdit,
					onEditSelected = viewModel::editSelectedCard,
					onRemoveSelected = viewModel::removeSelectedCard,
					onShuffle = viewModel::shuffle,
					onRearrange = viewModel::rearrange,
					onUndo = viewModel::undo,
					onRedo = viewModel::redo,
					onBack = { finish() },
				)
			}
		}
	}

	companion object {

		fun newIntent(context: Context, manga: Manga): Intent =
			Intent(context, PosterEditorActivity::class.java)
				.putExtra(KEY_MANGA, ParcelableManga(manga))
	}
}
