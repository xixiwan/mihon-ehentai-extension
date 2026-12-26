package eu.kanade.tachiyomi.extension.all.pixivplus

import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga

/**
 * extensions-lib 1.6's SMangaUpdate does not exist in 1.4, so the shared core
 * returns this small holder and the 1.6 wrapper converts it.
 */
internal data class PixivMangaUpdate(
    val manga: SManga,
    val chapters: List<SChapter>,
)
