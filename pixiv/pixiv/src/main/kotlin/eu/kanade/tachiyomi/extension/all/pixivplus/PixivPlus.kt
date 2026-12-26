package eu.kanade.tachiyomi.extension.all.pixivplus

import android.app.Application
import android.content.Context
import androidx.preference.PreferenceScreen
import eu.kanade.tachiyomi.extension.all.pixivplus.PixivConstants.BASE_URL
import eu.kanade.tachiyomi.extension.all.pixivplus.PixivConstants.REFERER
import eu.kanade.tachiyomi.source.ConfigurableSource
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.SMangaUpdate
import eu.kanade.tachiyomi.source.online.HttpSource
import okhttp3.OkHttpClient
import okhttp3.Request
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Pixiv+ source for Mihon 0.20+ / 0.21+ (extensions-lib 1.6, suspend API).
 *
 * All site logic lives in [PixivCore]. The 1.4 compatibility build uses the
 * exact same core through a thin RxJava Observable wrapper.
 */
class PixivPlus : HttpSource(), ConfigurableSource {

    override val name = "Pixiv+"
    override val lang = "all"
    override val supportsLatest = true
    override val versionId = 1
    override val baseUrl = BASE_URL

    private val preferences: android.content.SharedPreferences by lazy {
        Injekt.get<Application>().getSharedPreferences("source_$id", Context.MODE_PRIVATE)
    }

    private val prefs by lazy { PixivPreferences(preferences) }

    override val client: OkHttpClient by lazy {
        network.client.newBuilder()
            .addInterceptor(PixivInterceptor(prefs, network.defaultUserAgentProvider()))
            // Network-level so it runs after OkHttp's cookie jar (Mihon shares
            // its in-app WebView cookies with that jar).
            .addNetworkInterceptor(PixivCookieNetworkInterceptor(prefs))
            .build()
    }

    private val core: PixivCore by lazy {
        val base = headers
        PixivCore(
            prefs = prefs,
            client = client,
            apiHeaders = base.newBuilder()
                .set("Accept", "application/json, text/plain, */*")
                .build(),
            htmlHeaders = base.newBuilder()
                .set("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .build(),
            imageHeaders = base.newBuilder()
                .set("Referer", REFERER)
                .set("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
                .build(),
        )
    }

    override suspend fun getPopularManga(page: Int): MangasPage = core.getPopularManga(page)

    override suspend fun getLatestUpdates(page: Int): MangasPage = core.getLatestUpdates(page)

    override suspend fun getSearchManga(page: Int, query: String, filters: FilterList): MangasPage =
        core.getSearchManga(page, query, filters)

    override suspend fun getMangaUpdate(
        manga: SManga,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SMangaUpdate {
        val update = core.getMangaUpdate(manga, chapters, fetchDetails, fetchChapters)
        return SMangaUpdate(update.manga, update.chapters)
    }

    override suspend fun getPageList(chapter: SChapter): List<Page> = core.getPageList(chapter)

    override suspend fun getImageUrl(page: Page): String = core.getImageUrl(page)

    override fun imageRequest(page: Page): Request = core.imageRequest(page)

    override fun getMangaUrl(manga: SManga): String = core.getMangaUrl(manga)

    override fun getChapterUrl(chapter: SChapter): String = core.getChapterUrl(chapter)

    override fun getFilterList(): FilterList = pixivFilterList()

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        prefs.setupPreferenceScreen(screen)
    }
}
