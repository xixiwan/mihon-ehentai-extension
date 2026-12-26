package eu.kanade.tachiyomi.extension.all.pixivplus.v14

import android.app.Application
import android.content.Context
import androidx.preference.PreferenceScreen
import eu.kanade.tachiyomi.extension.all.pixivplus.PixivConstants.BASE_URL
import eu.kanade.tachiyomi.extension.all.pixivplus.PixivConstants.DEFAULT_USER_AGENT
import eu.kanade.tachiyomi.extension.all.pixivplus.PixivConstants.REFERER
import eu.kanade.tachiyomi.extension.all.pixivplus.PixivCookieNetworkInterceptor
import eu.kanade.tachiyomi.extension.all.pixivplus.PixivCore
import eu.kanade.tachiyomi.extension.all.pixivplus.PixivInterceptor
import eu.kanade.tachiyomi.extension.all.pixivplus.PixivPreferences
import eu.kanade.tachiyomi.extension.all.pixivplus.pixivFilterList
import eu.kanade.tachiyomi.source.ConfigurableSource
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import rx.Observable
import rx.schedulers.Schedulers
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Pixiv+ compatibility build for apps that only understand extensions-lib 1.4
 * (classic RxJava 1 Observable API): Tachimanga and older Tachiyomi forks.
 *
 * It uses the exact same [PixivCore] as the 1.6 build. Each 1.4 Observable runs
 * the suspend core on RxJava's IO scheduler, so the site logic is not duplicated.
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
            .addInterceptor(PixivInterceptor(prefs, DEFAULT_USER_AGENT))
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

    private fun <T> async(block: suspend () -> T): Observable<T> =
        Observable.fromCallable { runBlocking { block() } }
            .subscribeOn(Schedulers.io())

    override fun fetchPopularManga(page: Int): Observable<MangasPage> =
        async { core.getPopularManga(page) }

    override fun fetchLatestUpdates(page: Int): Observable<MangasPage> =
        async { core.getLatestUpdates(page) }

    override fun fetchSearchManga(page: Int, query: String, filters: FilterList): Observable<MangasPage> =
        async { core.getSearchManga(page, query, filters) }

    override fun fetchMangaDetails(manga: SManga): Observable<SManga> =
        async { core.getMangaUpdate(manga, emptyList(), fetchDetails = true, fetchChapters = false).manga }

    override fun fetchChapterList(manga: SManga): Observable<List<SChapter>> =
        async { core.getMangaUpdate(manga, emptyList(), fetchDetails = false, fetchChapters = true).chapters }

    override fun fetchPageList(chapter: SChapter): Observable<List<Page>> =
        async { core.getPageList(chapter) }

    override fun fetchImageUrl(page: Page): Observable<String> =
        async { core.getImageUrl(page) }

    override fun imageRequest(page: Page): Request = core.imageRequest(page)

    override fun getMangaUrl(manga: SManga): String = core.getMangaUrl(manga)

    override fun getChapterUrl(chapter: SChapter): String = core.getChapterUrl(chapter)

    override fun getFilterList(): FilterList = pixivFilterList()

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        prefs.setupPreferenceScreen(screen)
    }

    // The 1.4 HttpSource requires the request/parse pairs at compile time even
    // though every fetch* method above is overridden and uses PixivCore instead.
    // They are never called.
    private fun unusedRequest(): Request =
        throw UnsupportedOperationException("Pixiv+ uses its JSON API through PixivCore")

    private fun unusedPage(): MangasPage =
        throw UnsupportedOperationException("Pixiv+ uses its JSON API through PixivCore")

    override fun popularMangaRequest(page: Int): Request = unusedRequest()

    override fun popularMangaParse(response: Response): MangasPage = unusedPage()

    override fun searchMangaRequest(page: Int, query: String, filters: FilterList): Request = unusedRequest()

    override fun searchMangaParse(response: Response): MangasPage = unusedPage()

    override fun latestUpdatesRequest(page: Int): Request = unusedRequest()

    override fun latestUpdatesParse(response: Response): MangasPage = unusedPage()

    override fun mangaDetailsParse(response: Response): SManga =
        throw UnsupportedOperationException("Pixiv+ uses its JSON API through PixivCore")

    override fun chapterListParse(response: Response): List<SChapter> =
        throw UnsupportedOperationException("Pixiv+ uses its JSON API through PixivCore")

    override fun pageListParse(response: Response): List<Page> =
        throw UnsupportedOperationException("Pixiv+ uses its JSON API through PixivCore")

    override fun imageUrlParse(response: Response): String =
        throw UnsupportedOperationException("Pixiv+ uses its JSON API through PixivCore")
}
