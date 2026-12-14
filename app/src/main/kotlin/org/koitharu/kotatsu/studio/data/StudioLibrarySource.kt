package org.koitharu.kotatsu.studio.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koitharu.kotatsu.core.db.MangaDatabase
import org.koitharu.kotatsu.core.db.entity.MangaEntity
import org.koitharu.kotatsu.core.db.entity.TagEntity
import org.koitharu.kotatsu.core.db.entity.toManga
import org.koitharu.kotatsu.core.db.entity.toMangaTags
import org.koitharu.kotatsu.core.model.getTitle
import org.koitharu.kotatsu.parsers.model.MangaState
import org.koitharu.kotatsu.studio.model.ComicFilter
import org.koitharu.kotatsu.studio.model.ComicStatus
import org.koitharu.kotatsu.studio.model.StudioComic
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/**
 * Builds the comic picker's list from the user's own library: history first (most recently read
 * first), then favourites the history does not cover, deduplicated by manga id. Filtering by
 * [ComicFilter] and a title query happens in memory, over lists small enough to hold.
 */
@Singleton
class StudioLibrarySource @Inject constructor(
	@ApplicationContext private val context: Context,
	private val db: MangaDatabase,
) {

	/** The combined, ordered library list. */
	suspend fun load(query: String = "", filter: ComicFilter = ComicFilter.ALL): List<StudioComic> =
		withContext(Dispatchers.IO) {
			val historyEntries = db.getHistoryDao().findAll(offset = 0, limit = HISTORY_LIMIT)
			val favouriteEntries = db.getFavouritesDao().findAll()
			val historyIds = historyEntries.mapTo(HashSet()) { it.manga.id }
			val favouriteIds = favouriteEntries.mapTo(HashSet()) { it.manga.id }

			val byId = LinkedHashMap<Long, StudioComic>(historyEntries.size + favouriteEntries.size)
			for (entry in historyEntries) {
				byId[entry.manga.id] = entry.manga.toStudioComic(
					tags = entry.tags,
					read = (entry.history.percent.coerceIn(0f, 1f) * entry.history.chaptersCount).roundToInt(),
					total = entry.history.chaptersCount,
				)
			}
			for (entry in favouriteEntries) {
				byId.getOrPut(entry.manga.id) {
					entry.manga.toStudioComic(tags = entry.tags, read = 0, total = 0)
				}
			}

			val needle = query.trim()
			byId.values.filter { comic ->
				val matchesFilter = when (filter) {
					ComicFilter.ALL -> true
					ComicFilter.HISTORY -> comic.id in historyIds
					ComicFilter.FAVOURITES -> comic.id in favouriteIds
				}
				matchesFilter && (needle.isEmpty() || comic.title.contains(needle, ignoreCase = true))
			}
		}

	private fun MangaEntity.toStudioComic(tags: List<TagEntity>, read: Int, total: Int): StudioComic {
		val manga = toManga(tags.toMangaTags(), chapters = null)
		val status = when (manga.state) {
			MangaState.FINISHED -> ComicStatus.COMPLETED
			MangaState.ONGOING, MangaState.PAUSED, MangaState.ABANDONED -> ComicStatus.ONGOING
			else -> ComicStatus.UNKNOWN
		}
		return StudioComic(
			id = manga.id,
			title = manga.title,
			author = manga.authors.firstOrNull().orEmpty(),
			sourceName = runCatching { manga.source.getTitle(context) }.getOrDefault(manga.source.name),
			status = status,
			readChapters = read.coerceAtLeast(0),
			totalChapters = total.coerceAtLeast(0),
			coverUrl = manga.coverUrl,
		)
	}

	private companion object {
		const val HISTORY_LIMIT = 200
	}
}
