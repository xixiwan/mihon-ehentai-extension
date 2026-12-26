package eu.kanade.tachiyomi.extension.all.pixivplus

import androidx.preference.PreferenceScreen
import eu.kanade.tachiyomi.extension.all.pixivplus.PixivConstants.BASE_URL
import eu.kanade.tachiyomi.extension.all.pixivplus.PixivConstants.MAX_RETRIES
import eu.kanade.tachiyomi.extension.all.pixivplus.PixivConstants.SEARCH_RESULTS_PER_PAGE
import eu.kanade.tachiyomi.extension.all.pixivplus.PixivConstants.SERIES_HARD_PAGE_CAP
import eu.kanade.tachiyomi.extension.all.pixivplus.PixivConstants.USER_WORKS_HARD_PAGE_CAP
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Shared Pixiv+ site logic, independent of whether the host app speaks the 1.6
 * suspend API or the classic 1.4 RxJava API. The two thin wrapper sources live
 * in :pixiv (1.6) and :pixiv-v14 (1.4); this file must not reference types that
 * only exist in one of the two extensions-lib versions.
 */
internal class PixivCore(
    private val prefs: PixivPreferences,
    private val client: OkHttpClient,
    private val apiHeaders: Headers,
    private val htmlHeaders: Headers,
    private val imageHeaders: Headers,
) {
    private val baseUrl = BASE_URL

    private val pager = AdaptivePager<PixivArtwork>()
    private val pagerMutex = Mutex()

    private val selfUserIdCache = ConcurrentHashMap<String, String>()
    private val latestLastPages = ConcurrentHashMap<String, Int>()
    private val userLastPages = ConcurrentHashMap<String, Int>()
    private var followingLastPage = Int.MAX_VALUE
    private var followingSession = ""
    private var relatedSeed: String? = null
    private var relatedNextIds: List<String> = emptyList()

    private data class FeedKey(
        val mode: BrowseMode,
        val target: String? = null,
        val tag: String? = null,
        val order: String? = null,
        val rest: String? = null,
        val filter: ArtworkFilter? = null,
    )

    private data class FetchResult(val text: String, val finalUrl: HttpUrl)

    // ------------------------------------------------------------------
    // Catalogue methods
    // ------------------------------------------------------------------

    suspend fun getPopularManga(page: Int): MangasPage = withContext(Dispatchers.IO) {
        rankingPage(
            page = page.coerceAtLeast(1),
            mode = prefs.rankingMode,
            content = prefs.rankingContent,
            date = null,
        )
    }

    suspend fun getLatestUpdates(page: Int): MangasPage = withContext(Dispatchers.IO) {
        val pageNo = page.coerceAtLeast(1)
        val types = latestTypesForSetting(prefs.latestType)
        val items = fetchLatestRawPage(pageNo, types)
            ?: return@withContext MangasPage(emptyList(), false)
        val hasNext = types.any { (latestLastPages[it] ?: (pageNo + 1)) > pageNo }
        MangasPage(items.map { it.toSManga() }, hasNext)
    }

    suspend fun getSearchManga(page: Int, query: String, filters: FilterList): MangasPage =
        withContext(Dispatchers.IO) {
            val f = filters.asPixivFilters()
            val pageNo = page.coerceAtLeast(1)
            when (f.browseMode) {
                BrowseMode.SEARCH -> searchPage(pageNo, query, f)
                BrowseMode.RANKING -> rankingFromFilters(pageNo, f)
                BrowseMode.LATEST -> latestFromFilters(pageNo, f)
                BrowseMode.USER -> userFromFilters(pageNo, query, f)
                BrowseMode.BOOKMARKS -> bookmarksFromFilters(pageNo, query, f)
                BrowseMode.FOLLOWING -> followingFromFilters(pageNo, f)
                BrowseMode.DISCOVERY -> discoveryFromFilters(pageNo, f)
                BrowseMode.SERIES -> seriesFromFilters(query, f)
                BrowseMode.USER_SEARCH -> userSearchFromFilters(pageNo, query, f)
                BrowseMode.RELATED -> relatedFromFilters(pageNo, query, f)
                BrowseMode.ARTIST_BOOK -> artistBookFromFilters(query, f)
            }
        }

    private suspend fun searchPage(page: Int, query: String, f: PixivFilters): MangasPage {
        parseQueryLookup(query.trim())?.let { lookup ->
            return lookupSearchPage(page, lookup)
        }

        if (query.isBlank() && f.isDefaultSearch()) {
            return rankingPage(page, prefs.rankingMode, prefs.rankingContent, null)
        }

        val spec = f.toSearchSpec(query)
        val loginContext = if (spec.rating.requiresLogin) {
            requireR18("R-18 搜索")
            "R-18 搜索"
        } else {
            null
        }

        val result = pagedArtworks(
            page = page,
            key = spec,
            accept = { spec.matches(it) },
        ) { serverPage ->
            val body = apiObject(spec.buildUrl(serverPage), loginContext)
            val container = body.obj(spec.bodyKey)
                ?: throw PixivException("Pixiv 搜索响应缺少 ${spec.bodyKey} 数据。")
            val rows = container.objects("data")
            if (rows.isEmpty()) {
                null
            } else {
                rows.mapNotNull(::parseArtwork)
            }
        }
        val items = result.items.map { it.toSManga() }
        if (items.isEmpty() && page == 1 && query.isNotBlank() && prefs.hasSession) {
            // A name like "Mirarei" is not a tag/title, so the artwork search
            // returns nothing. Fall back to the artist search once before
            // telling the user there are no results.
            val artists = try {
                searchUsers(query.trim(), 1).users
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            if (artists.isNotEmpty()) return MangasPage(artists.map { it.toSManga() }, false)
        }
        return MangasPage(items, result.hasNext)
    }

    /**
     * Pasting an artist URL is a request to browse that artist, not just to
     * create one book. Return both the artist entry (all works as chapters) and
     * the first page's individual artworks; scrolling fills more artworks.
     */
    private suspend fun lookupSearchPage(page: Int, lookup: PixivLookup): MangasPage = when (lookup) {
        is PixivLookup.UserId -> userLinkSearchPage(page, lookup.id)
        is PixivLookup.UserAccount -> userLinkSearchPage(page, resolveAccount(lookup.account))
        else -> MangasPage(listOf(resolveLookup(lookup)), false)
    }

    private suspend fun userLinkSearchPage(page: Int, userId: String): MangasPage {
        val user = fetchUser(userId)
        val result = pagedArtworks(
            page = page,
            key = FeedKey(BrowseMode.SEARCH, target = "user-link:$userId"),
            accept = { true },
        ) { serverPage ->
            fetchUserWorksRawPage(userId, serverPage)
        }
        val works = result.items.map { it.toSManga() }
        val items = if (page == 1) listOf(user.toSManga()) + works else works
        return MangasPage(items, result.hasNext)
    }

    private suspend fun rankingFromFilters(page: Int, f: PixivFilters): MangasPage {
        val date = normalizeRankingDate(f.rankingDate)
        val accept: (PixivArtwork) -> Boolean = if (f.contentType == ContentType.ILLUST_AND_UGOIRA) {
            { it.kind != 1 }
        } else {
            { true }
        }
        return rankingPage(
            page = page,
            mode = f.rankingMode.value,
            content = f.contentType.rankingContent(),
            date = date,
            accept = accept,
        )
    }

    private suspend fun rankingPage(
        page: Int,
        mode: String,
        content: String,
        date: String?,
        accept: (PixivArtwork) -> Boolean = { true },
    ): MangasPage {
        if (mode.contains("r18")) requireR18("R-18 排行榜")
        val builder = baseUrl.toHttpUrl().newBuilder()
            .addPathSegment("ranking.php")
            .addQueryParameter("format", "json")
            .addQueryParameter("mode", mode)
            .addQueryParameter("content", content)
            .addQueryParameter("p", page.toString())
            .addQueryParameter("lang", "zh")
        date?.let { builder.addQueryParameter("date", it) }

        val root = parseJsonObject(fetchText(builder.build(), apiHeaders).text)
        if (root.bool("error") == true) {
            throw apiError(root.str("message").orEmpty(), if (mode.contains("r18")) "R-18 排行榜" else null)
        }

        val items = root.objects("contents").mapNotNull(::parseArtwork).filter(accept)
        if (page == 1 && items.isEmpty() && mode.contains("r18")) {
            throw PixivException(
                "R-18 排行榜为空。请确认 Pixiv 账号设置中已开启「浏览 R-18 作品」，且 PHPSESSID 未过期。",
            )
        }

        val next = root["next"] as? JsonPrimitive
        val hasNext = next != null && next !is JsonNull && next.content.toIntOrNull() != null
        return MangasPage(items.map { it.toSManga() }, hasNext)
    }

    private suspend fun latestFromFilters(page: Int, f: PixivFilters): MangasPage {
        val local = f.localArtworkFilter()
        if (local.rating.requiresLogin) requireR18("按 R-18 筛选最新投稿")
        val types = f.contentType.latestTypes()
        val result = pagedArtworks(
            page = page,
            key = FeedKey(BrowseMode.LATEST, filter = local),
            accept = { local.matches(it) },
        ) { serverPage ->
            fetchLatestRawPage(serverPage, types)
        }
        return MangasPage(result.items.map { it.toSManga() }, result.hasNext)
    }

    private suspend fun userFromFilters(page: Int, query: String, f: PixivFilters): MangasPage {
        val raw = f.userTarget.ifBlank { query.trim() }
        if (raw.isBlank()) {
            throw PixivException(
                "画师作品：请在顶部搜索框填画师昵称、UID、@账号或主页链接。",
            )
        }
        val userId = if (isExplicitUserSelector(raw)) {
            val lookup = parseUserSelector(raw) ?: throw PixivException(
                "画师作品：无法识别「$raw」。请填画师昵称、UID、@账号或主页链接。",
            )
            resolveUserLookup(lookup)
        } else {
            resolveBareUser(raw)
        }
        val local = f.localArtworkFilter()
        if (local.rating.requiresLogin) requireR18("按 R-18 筛选画师作品")
        val result = pagedArtworks(
            page = page,
            key = FeedKey(BrowseMode.USER, target = userId, filter = local),
            accept = { local.matches(it) },
        ) { serverPage ->
            fetchUserWorksRawPage(userId, serverPage)
        }
        return MangasPage(result.items.map { it.toSManga() }, result.hasNext)
    }

    private suspend fun bookmarksFromFilters(page: Int, query: String, f: PixivFilters): MangasPage {
        requireSession("用户收藏")
        val queryTrim = query.trim()
        val queryUser = queryTrim.takeIf { it.isNotBlank() && isExplicitUserSelector(it) }?.let(::parseUserSelector)
        val rawTarget = f.userTarget.ifBlank { if (queryUser != null) queryTrim else "" }
        val targetId = if (rawTarget.isBlank()) {
            resolveSelfUserId()
        } else {
            val lookup = parseUserSelector(rawTarget) ?: throw PixivException(
                "用户收藏：无法识别用户「$rawTarget」。请填数字 UID、@账号 或主页链接。",
            )
            resolveUserLookup(lookup)
        }

        if (f.bookmarkRest == BookmarkRestFilter.PRIVATE) {
            val selfId = resolveSelfUserId()
            if (targetId != selfId) {
                throw PixivException("私密收藏只能查看自己的账号。请在搜索框填自己的主页链接，或改用「公开收藏」。")
            }
        }

        val tag = if (queryUser != null) "" else queryTrim
        val local = f.localArtworkFilter()
        val result = pagedArtworks(
            page = page,
            key = FeedKey(
                mode = BrowseMode.BOOKMARKS,
                target = targetId,
                tag = tag,
                order = f.bookmarkOrder.value,
                rest = f.bookmarkRest.value,
                filter = local,
            ),
            accept = { local.matches(it) },
        ) { serverPage ->
            fetchBookmarksRawPage(
                userId = targetId,
                tag = tag,
                order = f.bookmarkOrder.value,
                rest = f.bookmarkRest.value,
                serverPage = serverPage,
            )
        }
        return MangasPage(result.items.map { it.toSManga() }, result.hasNext)
    }

    private suspend fun followingFromFilters(page: Int, f: PixivFilters): MangasPage {
        requireSession("关注动态")
        val local = f.localArtworkFilter()
        val result = pagedArtworks(
            page = page,
            key = FeedKey(BrowseMode.FOLLOWING, filter = local),
            accept = { local.matches(it) },
        ) { serverPage ->
            fetchFollowingRawPage(serverPage)
        }
        return MangasPage(result.items.map { it.toSManga() }, result.hasNext)
    }

    private suspend fun discoveryFromFilters(page: Int, f: PixivFilters): MangasPage {
        val local = f.localArtworkFilter()
        if (local.rating.requiresLogin) requireR18("R-18 发现推荐")
        val result = pagedArtworks(
            page = page,
            key = FeedKey(BrowseMode.DISCOVERY, filter = local),
            accept = { local.matches(it) },
        ) {
            fetchDiscoveryRawPage(local.rating)
        }
        return MangasPage(result.items.map { it.toSManga() }, result.hasNext)
    }

    private suspend fun seriesFromFilters(query: String, f: PixivFilters): MangasPage {
        val raw = f.seriesTarget.ifBlank { query.trim() }
        if (raw.isBlank()) {
            throw PixivException(
                "合集系列：请在顶部搜索框填系列 ID，或 https://www.pixiv.net/user/画师ID/series/系列ID 链接。",
            )
        }
        val lookup = parseSeriesSelector(raw) ?: throw PixivException(
            "合集系列：无法识别「$raw」。请填系列数字 ID 或 pixiv 合集链接。",
        )
        return MangasPage(listOf(fetchSeriesInfo(lookup.id).toSManga()), false)
    }

    private data class UserSearchResult(val users: List<PixivUser>, val hasNext: Boolean)

    /**
     * Preferred artist search: the JSON endpoint behind the desktop search page.
     * Returns null when the request/shape fails so the caller can use HTML.
     */
    private suspend fun fetchUserSearchApi(term: String, page: Int): UserSearchResult? {
        val url = baseUrl.toHttpUrl().newBuilder()
            .addPathSegment("ajax")
            .addPathSegment("search")
            .addPathSegment("users")
            .addQueryParameter("nick", term)
            .addQueryParameter("s_mode", "s_usr")
            .addQueryParameter("i", "1")
            .addQueryParameter("p", page.toString())
            .addQueryParameter("lang", "zh")
            .build()
        return try {
            val body = apiObject(url, "画师搜索")
            val hasShape = body.arr("users") != null || body.obj("page")?.arr("userIds") != null
            if (!hasShape) return null
            val users = parseUserSearchApi(body)
            val total = body.obj("page")?.int("total")
            val hasNext = users.size >= 10 && (total == null || page * 10 < total)
            UserSearchResult(users, hasNext)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            // Fall back to the HTML page below; it also gives the login hint.
            null
        }
    }

    private suspend fun fetchUserSearchHtml(term: String, page: Int): UserSearchResult {
        val url = baseUrl.toHttpUrl().newBuilder()
            .addPathSegment("search")
            .addPathSegment("users")
            .addQueryParameter("s_mode", "s_usr")
            .addQueryParameter("nick", term)
            .addQueryParameter("i", "1")
            .addQueryParameter("comment", "")
            .addQueryParameter("p", page.toString())
            .addQueryParameter("lang", "zh")
            .build()
        val response = fetchText(url, htmlHeaders, "画师搜索")
        if (!response.finalUrl.encodedPath.contains("/search/users")) {
            throw PixivException(
                "画师搜索需要有效的 Pixiv 登录，站点把请求跳转到了登录页。请在设置里更新 PHPSESSID 后重试。",
            )
        }
        val users = parseUserSearchPage(response.text)
        return UserSearchResult(users, users.size >= 10)
    }

    private suspend fun searchUsers(term: String, page: Int): UserSearchResult =
        fetchUserSearchApi(term, page) ?: fetchUserSearchHtml(term, page)

    private suspend fun userSearchFromFilters(page: Int, query: String, f: PixivFilters): MangasPage {
        requireSession("画师搜索")
        val term = query.trim().ifBlank { f.userTarget }
        if (term.isBlank()) {
            throw PixivException("搜索画师：请在顶部搜索框输入画师昵称、主页链接、UID 或 @账号。")
        }
        if (isExplicitUserSelector(term)) {
            val lookup = parseUserSelector(term) ?: throw PixivException(
                "搜索画师：无法识别「$term」。请填画师昵称、主页链接、UID 或 @账号。",
            )
            val user = fetchUser(resolveUserLookup(lookup))
            return MangasPage(listOf(user.toSManga()), false)
        }
        val result = searchUsers(term, page)
        if (result.users.isEmpty() && page == 1) {
            tryResolveAccount(term)?.let { userId ->
                return MangasPage(listOf(fetchUser(userId).toSManga()), false)
            }
        }
        return MangasPage(result.users.map { it.toSManga() }, result.hasNext)
    }

    private suspend fun relatedFromFilters(page: Int, query: String, f: PixivFilters): MangasPage {
        val raw = f.artworkTarget.ifBlank { query.trim() }
        if (raw.isBlank()) {
            throw PixivException(
                "相关推荐：请在顶部搜索框填一个 pixiv 作品 ID（如 153607983），或粘贴作品链接。",
            )
        }
        val lookup = parseArtworkSelector(raw) ?: throw PixivException(
            "相关推荐：无法识别「$raw」。请填作品数字 ID 或 https://www.pixiv.net/artworks/数字 链接。",
        )
        val local = f.localArtworkFilter()
        if (local.rating.requiresLogin) requireR18("按 R-18 筛选相关推荐")
        val result = pagedArtworks(
            page = page,
            key = FeedKey(BrowseMode.RELATED, target = lookup.id, filter = local),
            accept = { local.matches(it) },
        ) { serverPage ->
            fetchRelatedRawPage(lookup.id, serverPage)
        }
        return MangasPage(result.items.map { it.toSManga() }, result.hasNext)
    }

    /**
     * Creates a standalone "complete works" manga entry. It deliberately uses
     * /artist-book/{uid} instead of the normal /users/{uid} artist page URL, so
     * Mihon treats the two library items independently.
     */
    private suspend fun artistBookFromFilters(query: String, f: PixivFilters): MangasPage {
        val raw = f.userTarget.ifBlank { query.trim() }
        if (raw.isBlank()) {
            throw PixivException(
                "画师全集：请在顶部搜索框填画师昵称、UID、@账号或主页链接；" +
                    "也可以输入 artistbook:1039353 或 artistbook:@账号。",
            )
        }
        val artistBookLookup = parseQueryLookup(raw) as? PixivLookup.ArtistBook
        val userId = when {
            artistBookLookup != null -> artistBookLookup.userId
                ?: artistBookLookup.account?.let { resolveAccount(it) }
                ?: throw PixivException("画师全集：无法识别用户「$raw」。")
            isExplicitUserSelector(raw) -> {
                val userLookup = parseUserSelector(raw) ?: throw PixivException(
                    "画师全集：无法识别「$raw」。请填画师昵称、UID、@账号、主页链接或 artistbook:用户ID。",
                )
                resolveUserLookup(userLookup)
            }
            else -> resolveBareUser(raw)
        }
        val user = fetchUser(userId)
        return MangasPage(listOf(user.toArtistBookSManga(prefs.maxUserWorks)), false)
    }

    private suspend fun pagedArtworks(
        page: Int,
        key: Any?,
        accept: (PixivArtwork) -> Boolean,
        fetch: suspend (Int) -> List<PixivArtwork>?,
    ): AdaptivePager.Result<PixivArtwork> = pagerMutex.withLock {
        pager.getPage(
            page = page,
            key = key,
            idOf = { it.id },
            accept = accept,
            fetch = fetch,
        )
    }

    // ------------------------------------------------------------------
    // Details and chapters
    // ------------------------------------------------------------------

    suspend fun getMangaUpdate(
        manga: SManga,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): PixivMangaUpdate = withContext(Dispatchers.IO) {
        if (!fetchDetails && !fetchChapters) {
            return@withContext PixivMangaUpdate(manga, chapters)
        }
        val target = PixivTarget.fromStoredUrl(manga.url)
            ?: throw PixivException("无法识别的 Pixiv 链接：${manga.url}")

        var updatedManga = manga
        var updatedChapters = chapters

        when (target) {
            is PixivTarget.Illustration -> {
                val artwork = fetchArtwork(target.id)
                if (fetchDetails) {
                    val ugoira = if (artwork.kind == 2) fetchUgoiraMeta(artwork.id) else null
                    updatedManga = applyArtworkDetails(manga, artwork, ugoira)
                }
                if (fetchChapters) {
                    updatedChapters = listOf(artwork.toDetailChapter())
                }
            }

            is PixivTarget.User -> {
                if (fetchDetails) {
                    updatedManga = applyUserDetails(manga, fetchUser(target.id))
                }
                if (fetchChapters) {
                    updatedChapters = fetchArtistChapters(target.id)
                }
            }

            is PixivTarget.ArtistBook -> {
                val user = fetchUser(target.userId)
                updatedManga.url = "/artist-book/${user.id}"
                if (fetchDetails) {
                    updatedManga = applyArtistBookDetails(updatedManga, user)
                }
                if (fetchChapters) {
                    updatedChapters = fetchArtistChapters(user.id)
                }
            }

            is PixivTarget.Series -> {
                val info = fetchSeriesInfo(target.id)
                val works = if (fetchChapters) fetchSeriesWorks(target.id) else emptyList()
                updatedManga.url = info.toSManga().url
                if (fetchDetails) {
                    updatedManga = applySeriesDetails(updatedManga, info, works)
                }
                if (fetchChapters) {
                    updatedChapters = works.map { it.toSeriesChapter() }
                }
            }
        }

        if (fetchDetails) updatedManga.initialized = true
        PixivMangaUpdate(updatedManga, updatedChapters)
    }

    private fun applyArtworkDetails(
        manga: SManga,
        artwork: PixivArtwork,
        ugoira: PixivUgoiraMeta?,
    ): SManga = manga.apply {
        title = artwork.displayTitle()
        thumbnail_url = artwork.thumbnailUrl ?: thumbnail_url
        author = artwork.authorName ?: author
        artist = artwork.authorName ?: artist
        description = buildArtworkDescription(artwork, artworkSourceUrl(artwork.id), ugoira)
        genre = artwork.tags.joinToString(", ").ifBlank { null }
        status = SManga.UNKNOWN
        initialized = true
    }

    private fun applyUserDetails(manga: SManga, user: PixivUser): SManga = manga.apply {
        title = user.name.ifBlank { "用户 ${user.id}" }
        thumbnail_url = user.avatarBig ?: user.avatar ?: thumbnail_url
        author = user.name
        artist = user.name
        description = buildUserDescription(user)
        status = SManga.UNKNOWN
        initialized = true
    }

    private fun applyArtistBookDetails(manga: SManga, user: PixivUser): SManga = manga.apply {
        url = "/artist-book/${user.id}"
        title = "画师全集 · ${user.name.ifBlank { "用户 ${user.id}" }}"
        thumbnail_url = user.avatarBig ?: user.avatar ?: thumbnail_url
        author = user.name
        artist = user.name
        description = buildArtistBookDescription(user, prefs.maxUserWorks)
        status = SManga.UNKNOWN
        initialized = true
    }

    private suspend fun fetchArtistChapters(userId: String): List<SChapter> {
        val works = fetchAllUserWorks(userId, prefs.maxUserWorks)
        return works.mapIndexed { index, artwork ->
            artwork.toUserChapter((works.size - index).toFloat())
        }
    }

    private fun applySeriesDetails(
        manga: SManga,
        info: PixivSeriesInfo,
        works: List<PixivSeriesWork>,
    ): SManga = manga.apply {
        url = info.toSManga().url
        title = info.title.ifBlank { "合集 #${info.id}" }
        (info.coverUrl ?: works.firstOrNull()?.artwork?.thumbnailUrl)?.let { thumbnail_url = it }
        works.firstOrNull()?.artwork?.authorName?.takeIf { it.isNotBlank() }?.let {
            author = it
            artist = it
        }
        val allTags = works.flatMap { it.artwork.tags }.distinct()
        if (allTags.isNotEmpty()) genre = allTags.joinToString(", ")
        description = buildSeriesDescription(info)
        status = SManga.UNKNOWN
        initialized = true
    }

    // ------------------------------------------------------------------
    // Reading
    // ------------------------------------------------------------------

    suspend fun getPageList(chapter: SChapter): List<Page> = withContext(Dispatchers.IO) {
        val id = storedArtworkId(chapter.url)
            ?: throw PixivException("无法从章节链接解析作品 ID：${chapter.url}")
        val url = baseUrl.toHttpUrl().newBuilder()
            .addPathSegment("ajax")
            .addPathSegment("illust")
            .addPathSegment(id)
            .addPathSegment("pages")
            .addQueryParameter("lang", "zh")
            .build()
        val array = apiArray(url, loginContext = "读取作品 $id 的图片")
        val pages = parsePageUrls(array)
        if (pages.isEmpty()) {
            throw PixivException("作品 $id 没有可用页面（可能已删除、仅登录可见，或该 R-18 作品需要登录 Cookie）。")
        }
        val quality = prefs.imageQuality
        pages.mapIndexed { index, urls ->
            val imageUrl = urls.pick(quality)
                ?: throw PixivException("作品 $id 第 ${index + 1} 页没有可用的图片地址。")
            Page(index = index, url = artworkSourceUrl(id), imageUrl = imageUrl)
        }
    }

    suspend fun getImageUrl(page: Page): String =
        page.imageUrl ?: throw PixivException("该页面没有已解析的图片地址，请重新打开章节。")

    fun imageRequest(page: Page): Request {
        val url = page.imageUrl ?: throw PixivException("该页面没有已解析的图片地址，请重新打开章节。")
        return GET(url, imageHeaders)
    }

    // ------------------------------------------------------------------
    // URLs, filters and preferences
    // ------------------------------------------------------------------

    fun getMangaUrl(manga: SManga): String {
        val target = PixivTarget.fromStoredUrl(manga.url)
        if (target is PixivTarget.ArtistBook) {
            // /artist-book is an extension-only storage key; open the real artist page in a browser.
            return "$BASE_URL/users/${target.userId}"
        }
        return absoluteUrl(manga.url)
    }

    fun getChapterUrl(chapter: SChapter): String = absoluteUrl(chapter.url)

    private fun absoluteUrl(value: String): String =
        if (value.startsWith("http://") || value.startsWith("https://")) {
            value
        } else {
            baseUrl + if (value.startsWith("/")) value else "/$value"
        }

    fun getFilterList(): FilterList = pixivFilterList()

    fun setupPreferenceScreen(screen: PreferenceScreen) {
        prefs.setupPreferenceScreen(screen)
    }

    // ------------------------------------------------------------------
    // Pixiv API helpers
    // ------------------------------------------------------------------

    private suspend fun fetchText(
        url: HttpUrl,
        requestHeaders: Headers = apiHeaders,
        loginContext: String? = null,
    ): FetchResult {
        var attempt = 0
        while (true) {
            var waitMs = 0L
            try {
                client.newCall(GET(url, requestHeaders)).execute().use { response ->
                    if (response.isSuccessful) {
                        return FetchResult(response.body.string(), response.request.url)
                    }
                    val bodyText = response.body.string()
                    val code = response.code
                    if ((code == 429 || code == 500 || code == 502 || code == 503 || code == 504) &&
                        attempt < MAX_RETRIES
                    ) {
                        waitMs = retryDelayMillis(response.header("Retry-After"), attempt)
                    } else {
                        throw httpError(code, url, bodyText, loginContext)
                    }
                }
            } catch (e: IOException) {
                if (attempt >= MAX_RETRIES) {
                    throw PixivException(
                        "连接 Pixiv 失败：${e.message ?: e.javaClass.simpleName}。请检查网络后重试。",
                        e,
                    )
                }
                waitMs = 1000L * (attempt + 1)
            }
            attempt++
            delay(waitMs.coerceAtLeast(250L))
        }
    }

    private fun retryDelayMillis(retryAfter: String?, attempt: Int): Long {
        val seconds = retryAfter?.trim()?.toLongOrNull()
        return if (seconds != null) {
            (seconds * 1000L).coerceIn(500L, 15_000L)
        } else {
            1000L * (attempt + 1)
        }
    }

    private fun httpError(code: Int, url: HttpUrl, body: String, loginContext: String?): PixivException {
        val siteMessage = try {
            parseJsonObject(body).str("message")
        } catch (_: Exception) {
            null
        }
        val base = when (code) {
            401 -> "Pixiv 登录无效或已过期（HTTP 401）"
            403 -> "Pixiv 拒绝了请求（HTTP 403）"
            404 -> "Pixiv 未找到内容（HTTP 404，${url.encodedPath}）"
            429 -> "Pixiv 请求过于频繁（HTTP 429）。请稍后重试，并在扩展设置里调大「站点请求间隔」。"
            in 500..599 -> "Pixiv 服务暂时不可用（HTTP $code）"
            else -> "Pixiv 请求失败（HTTP $code，${url.encodedPath}）"
        }
        val loginHint = if (loginContext != null && (code == 401 || code == 403 || code == 404 ||
                siteMessage.orEmpty().contains("不正确") || siteMessage.orEmpty().contains("请求"))
        ) {
            " 若使用 R-18、收藏、关注、画师搜索或相关功能，请确认设置中的 PHPSESSID 有效且未过期。"
        } else if (code == 404) {
            " 作品可能已删除，或该 R-18 作品需要登录 Cookie 才能查看。"
        } else {
            ""
        }
        val site = siteMessage?.takeIf { it.isNotBlank() }?.let { " 站点消息：$it" }.orEmpty()
        return PixivException(base + site + loginHint)
    }

    private fun apiError(message: String, loginContext: String?): PixivException {
        val msg = message.ifBlank { "未知错误" }
        val lower = msg.lowercase(Locale.ROOT)
        val premiumHint = if (lower.contains("premium") || msg.contains("プレミアム")) {
            " 该条件可能是 pixiv Premium 专属。"
        } else {
            ""
        }
        val loginHint = if (loginContext != null) {
            " 请确认 PHPSESSID 有效且账号设置允许访问对应内容（R-18 需要单独开启）。"
        } else {
            ""
        }
        return PixivException("Pixiv API：$msg$premiumHint$loginHint")
    }

    private suspend fun apiCall(url: HttpUrl, loginContext: String? = null): JsonElement {
        val response = fetchText(url, apiHeaders, loginContext)
        val envelope = parsePixivEnvelope(response.text)
        if (envelope.error) throw apiError(envelope.message, loginContext)
        return envelope.body ?: throw PixivException("Pixiv 返回了空响应（${url.encodedPath}）。")
    }

    private suspend fun apiObject(url: HttpUrl, loginContext: String? = null): JsonObject =
        apiCall(url, loginContext) as? JsonObject
            ?: throw PixivException("Pixiv 返回了意外的 JSON 结构（${url.encodedPath}）。")

    private suspend fun apiArray(url: HttpUrl, loginContext: String? = null): JsonArray =
        apiCall(url, loginContext) as? JsonArray
            ?: throw PixivException("Pixiv 返回了意外的 JSON 结构（${url.encodedPath}）。")

    // ------------------------------------------------------------------
    // Entity fetchers
    // ------------------------------------------------------------------

    private suspend fun fetchArtwork(id: String): PixivArtwork {
        val url = baseUrl.toHttpUrl().newBuilder()
            .addPathSegment("ajax")
            .addPathSegment("illust")
            .addPathSegment(id)
            .addQueryParameter("lang", "zh")
            .build()
        val body = apiObject(url, loginContext = "读取作品 $id")
        return parseArtwork(body)
            ?: throw PixivException("Pixiv 未返回作品 $id 的资料（可能已删除或仅登录可见）。")
    }

    private suspend fun fetchUgoiraMeta(id: String): PixivUgoiraMeta? {
        val url = baseUrl.toHttpUrl().newBuilder()
            .addPathSegment("ajax")
            .addPathSegment("illust")
            .addPathSegment(id)
            .addPathSegment("ugoira_meta")
            .addQueryParameter("lang", "zh")
            .build()
        return try {
            parseUgoiraMeta(apiObject(url))
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun fetchUser(id: String): PixivUser {
        val url = baseUrl.toHttpUrl().newBuilder()
            .addPathSegment("ajax")
            .addPathSegment("user")
            .addPathSegment(id)
            .addQueryParameter("full", "1")
            .addQueryParameter("lang", "zh")
            .build()
        val body = apiObject(url)
        return parseUser(body) ?: throw PixivException("无法解析用户 $id 的资料。")
    }

    private suspend fun fetchSeriesInfo(seriesId: String): PixivSeriesInfo {
        val url = baseUrl.toHttpUrl().newBuilder()
            .addPathSegment("touch")
            .addPathSegment("ajax")
            .addPathSegment("illust")
            .addPathSegment("series")
            .addPathSegment(seriesId)
            .addQueryParameter("lang", "zh")
            .build()
        val body = apiObject(url)
        val series = body.obj("series")
            ?: throw PixivException("Pixiv 未返回合集 $seriesId 的资料（可能已删除）。")
        return parseSeriesInfo(series)
            ?: throw PixivException("无法解析合集 $seriesId 的资料。")
    }

    private fun bestUserMatch(term: String, users: List<PixivUser>): PixivUser? {
        val wanted = term.trim().removePrefix("@").lowercase()
        return users.firstOrNull { it.account?.lowercase() == wanted || it.name.lowercase() == wanted }
            ?: users.firstOrNull {
                it.name.lowercase().startsWith(wanted) || it.account?.lowercase()?.startsWith(wanted) == true
            }
            ?: users.firstOrNull()
    }

    private suspend fun tryResolveAccount(account: String): String? {
        val url = "https://pixiv.me".toHttpUrl().newBuilder()
            .addPathSegment(account)
            .build()
        return try {
            val response = fetchText(url, htmlHeaders)
            pixivUserIdFromPath(response.finalUrl.encodedPath)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    /**
     * A plain word can be either a display nickname or a pixiv account id.
     * Prefer the artist-name search (logged in), then fall back to pixiv.me.
     */
    private suspend fun resolveBareUser(raw: String): String {
        val term = raw.trim()
        if (prefs.hasSession) {
            val users = searchUsers(term, 1).users
            bestUserMatch(term, users)?.let { return it.id }
        }
        tryResolveAccount(term)?.let { return it }
        if (!prefs.hasSession) {
            throw PixivException(
                "找不到画师「$term」。按昵称查找需要先登录 pixiv（在设置里同步内置浏览器登录），" +
                    "也可以直接填画师主页链接或 UID。",
            )
        }
        throw PixivException("没有找到昵称为「$term」的画师。可以试试完整昵称，或直接填画师主页链接/UID。")
    }

    private suspend fun resolveAccount(account: String): String {
        tryResolveAccount(account)?.let { return it }
        if (prefs.hasSession) {
            val term = account.trim().removePrefix("@")
            if (term.isNotEmpty()) {
                val users = searchUsers(term, 1).users
                bestUserMatch(term, users)?.let { return it.id }
            }
        }
        throw PixivException("找不到 pixiv 用户「$account」。请检查拼写，或直接粘贴画师主页链接。")
    }

    private suspend fun resolveUserLookup(lookup: PixivLookup): String = when (lookup) {
        is PixivLookup.UserId -> lookup.id
        is PixivLookup.UserAccount -> resolveAccount(lookup.account)
        else -> throw PixivException("这不是一个 pixiv 用户。")
    }

    private suspend fun resolveLookup(lookup: PixivLookup): SManga = when (lookup) {
        is PixivLookup.Illustration -> fetchArtwork(lookup.id).toSManga()
        is PixivLookup.UserId -> fetchUser(lookup.id).toSManga()
        is PixivLookup.UserAccount -> fetchUser(resolveAccount(lookup.account)).toSManga()
        is PixivLookup.Series -> fetchSeriesInfo(lookup.id).toSManga()
        is PixivLookup.ArtistBook -> {
            val userId = lookup.userId ?: lookup.account?.let { resolveAccount(it) }
                ?: throw PixivException("画师全集需要一个用户 ID 或 @账号。")
            fetchUser(userId).toArtistBookSManga(prefs.maxUserWorks)
        }
    }

    private suspend fun resolveSelfUserId(): String {
        val session = prefs.activeSessionId
        if (session.isEmpty()) throw PixivException(loginRequiredMessage("我的收藏"))
        prefs.sessionOwnerId?.let {
            selfUserIdCache[session] = it
            return it
        }
        selfUserIdCache[session]?.let { return it }

        val response = fetchText(baseUrl.toHttpUrl(), htmlHeaders, "我的收藏")
        val document = Jsoup.parse(response.text)
        val nextData = document.selectFirst("script#__NEXT_DATA__")?.data()
        var self: JsonObject? = null
        if (nextData != null) {
            val root = try {
                parseJsonObject(nextData)
            } catch (_: Exception) {
                null
            }
            val pageProps = root?.obj("props")?.obj("pageProps")
            self = pageProps?.obj("userData")?.obj("self")
            if (self == null) {
                val stateText = pageProps?.str("serverSerializedPreloadedState")
                if (stateText != null) {
                    val state = try {
                        parseJsonObject(stateText)
                    } catch (_: Exception) {
                        null
                    }
                    self = state?.obj("userData")?.obj("self")
                }
            }
        }
        val id = self?.str("id") ?: self?.str("userId") ?: self?.str("user_id")
        if (id.isNullOrBlank()) {
            throw PixivException(
                "无法从登录 Cookie 自动识别你的 pixiv 用户 ID。请在搜索框填自己的 pixiv 主页链接" +
                    "（https://www.pixiv.net/users/你的UID）后再试，或改用公开收藏。",
            )
        }
        selfUserIdCache[session] = id
        return id
    }

    // ------------------------------------------------------------------
    // Page fetchers used by the adaptive pager
    // ------------------------------------------------------------------

    private fun latestTypesForSetting(value: String): List<String> = when (value) {
        "illust" -> listOf("illust")
        "manga" -> listOf("manga")
        "ugoira" -> listOf("ugoira")
        else -> listOf("illust", "manga", "ugoira")
    }

    private suspend fun fetchLatestRawPage(page: Int, types: List<String>): List<PixivArtwork>? {
        val fetchTypes = types.filter { type ->
            val known = latestLastPages[type]
            known == null || page <= known
        }
        if (fetchTypes.isEmpty()) return null

        val merged = LinkedHashMap<String, PixivArtwork>()
        for (type in fetchTypes) {
            val url = baseUrl.toHttpUrl().newBuilder()
                .addPathSegment("touch")
                .addPathSegment("ajax")
                .addPathSegment("latest")
                .addQueryParameter("type", type)
                .addQueryParameter("p", page.toString())
                .addQueryParameter("lang", "zh")
                .build()
            val body = apiObject(url)
            val lastPage = body.int("lastPage")
            if (lastPage != null && lastPage > 0) latestLastPages[type] = lastPage
            if (lastPage != null && page > lastPage) continue
            val rows = body.objects("illusts")
            if (rows.isEmpty()) {
                if (lastPage == null || lastPage >= page) latestLastPages[type] = page - 1
                continue
            }
            rows.mapNotNull(::parseArtwork).forEach { merged.putIfAbsent(it.id, it) }
        }

        if (merged.isEmpty()) return null
        return merged.values.sortedWith(
            compareByDescending<PixivArtwork> { it.uploadTimeMs }
                .thenByDescending { it.id.toLongOrNull() ?: 0L },
        )
    }

    private suspend fun fetchUserWorksRawPage(userId: String, page: Int): List<PixivArtwork>? {
        val knownLast = userLastPages[userId]
        if (knownLast != null && page > knownLast) return null
        val url = baseUrl.toHttpUrl().newBuilder()
            .addPathSegment("touch")
            .addPathSegment("ajax")
            .addPathSegment("user")
            .addPathSegment("illusts")
            .addQueryParameter("id", userId)
            .addQueryParameter("p", page.toString())
            .addQueryParameter("lang", "zh")
            .build()
        val body = apiObject(url)
        val lastPage = body.int("lastPage")
        if (lastPage != null && lastPage > 0) userLastPages[userId] = lastPage
        if (lastPage != null && page > lastPage) return null
        val rows = body.objects("illusts")
        if (rows.isEmpty()) {
            if (lastPage == null || lastPage >= page) userLastPages[userId] = page - 1
            return null
        }
        return rows.mapNotNull(::parseArtwork).ifEmpty { null }
    }

    private suspend fun fetchAllUserWorks(userId: String, limit: Int): List<PixivArtwork> {
        val all = LinkedHashMap<String, PixivArtwork>()
        var page = 1
        while (page <= USER_WORKS_HARD_PAGE_CAP) {
            val rows = fetchUserWorksRawPage(userId, page) ?: break
            rows.forEach { all.putIfAbsent(it.id, it) }
            if (limit > 0 && all.size >= limit) break
            page++
        }
        val list = all.values.toList()
        return if (limit > 0) list.take(limit) else list
    }

    private suspend fun fetchBookmarksRawPage(
        userId: String,
        tag: String,
        order: String,
        rest: String,
        serverPage: Int,
    ): List<PixivArtwork>? {
        val offset = (serverPage - 1) * SEARCH_RESULTS_PER_PAGE
        val url = baseUrl.toHttpUrl().newBuilder()
            .addPathSegment("ajax")
            .addPathSegment("user")
            .addPathSegment(userId)
            .addPathSegment("illusts")
            .addPathSegment("bookmarks")
            .addQueryParameter("tag", tag)
            .addQueryParameter("offset", offset.toString())
            .addQueryParameter("limit", SEARCH_RESULTS_PER_PAGE.toString())
            .addQueryParameter("rest", rest)
            .addQueryParameter("order", order)
            .addQueryParameter("mode", "all")
            .addQueryParameter("lang", "zh")
            .build()
        val body = apiObject(url, loginContext = "用户收藏")
        val rows = body.objects("works")
        if (rows.isEmpty()) return null
        return rows.mapNotNull(::parseArtwork).ifEmpty { null }
    }

    private suspend fun fetchFollowingRawPage(page: Int): List<PixivArtwork>? {
        val session = prefs.activeSessionId
        if (followingSession != session) {
            followingSession = session
            followingLastPage = Int.MAX_VALUE
        }
        if (page > followingLastPage) return null
        val url = baseUrl.toHttpUrl().newBuilder()
            .addPathSegment("ajax")
            .addPathSegment("follow_latest")
            .addPathSegment("illust")
            .addQueryParameter("p", page.toString())
            .addQueryParameter("mode", "all")
            .addQueryParameter("lang", "zh")
            .build()
        val body = apiObject(url, loginContext = "关注动态")
        val pageInfo = body.obj("page")
        if (pageInfo?.bool("isLastPage") == true) followingLastPage = page
        val rows = body.obj("thumbnails")?.objects("illust") ?: body.objects("illusts")
        if (rows.isEmpty()) return null
        return rows.mapNotNull(::parseArtwork).ifEmpty { null }
    }

    private suspend fun fetchDiscoveryRawPage(rating: RatingFilter): List<PixivArtwork>? {
        if (prefs.hasSession) {
            val newUrl = baseUrl.toHttpUrl().newBuilder()
                .addPathSegment("ajax")
                .addPathSegment("discovery")
                .addPathSegment("artworks")
                .addQueryParameter("mode", rating.apiMode)
                .addQueryParameter("limit", "60")
                .addQueryParameter("lang", "zh")
                .build()
            try {
                val body = apiObject(newUrl, loginContext = if (rating.requiresLogin) "发现推荐" else null)
                val rows = body.obj("thumbnails")?.objects("illust").orEmpty()
                if (rows.isNotEmpty()) {
                    return rows.mapNotNull(::parseArtwork).ifEmpty { null }
                }
                if (rating.requiresLogin) {
                    throw PixivException(
                        "R-18 发现推荐为空。请确认 Pixiv 账号设置已开启「浏览 R-18 作品」，且 PHPSESSID 未过期。",
                    )
                }
            } catch (e: PixivException) {
                if (rating.requiresLogin) throw e
                // The authenticated discovery endpoint has changed several times;
                // keep anonymous-style discovery working as a fallback.
            } catch (_: Exception) {
                if (rating.requiresLogin) {
                    throw PixivException("R-18 发现推荐请求失败，请稍后重试。")
                }
            }
        } else if (rating.requiresLogin) {
            throw PixivException(r18LoginMessage("发现推荐"))
        }

        val legacyMode = if (rating == RatingFilter.SAFE) "safe" else "all"
        val legacyUrl = baseUrl.toHttpUrl().newBuilder()
            .addPathSegment("ajax")
            .addPathSegment("illust")
            .addPathSegment("discovery")
            .addQueryParameter("mode", legacyMode)
            .addQueryParameter("max", "18")
            .addQueryParameter("lang", "zh")
            .build()
        val legacyBody = apiObject(legacyUrl)
        val rows = legacyBody.objects("illusts")
        if (rows.isEmpty()) return null
        return rows.mapNotNull(::parseArtwork).ifEmpty { null }
    }

    private suspend fun fetchRelatedRawPage(seedId: String, serverPage: Int): List<PixivArtwork>? {
        if (serverPage <= 1) {
            val initUrl = baseUrl.toHttpUrl().newBuilder()
                .addPathSegment("ajax")
                .addPathSegment("illust")
                .addPathSegment(seedId)
                .addPathSegment("recommend")
                .addPathSegment("init")
                .addQueryParameter("limit", SEARCH_RESULTS_PER_PAGE.toString())
                .addQueryParameter("lang", "zh")
                .build()
            val body = apiObject(initUrl)
            relatedSeed = seedId
            relatedNextIds = body.arr("nextIds")?.mapNotNull { it.primitiveText() }.orEmpty()
            val rows = body.objects("illusts")
            if (rows.isEmpty()) return null
            return rows.mapNotNull(::parseArtwork).ifEmpty { null }
        }

        if (relatedSeed != seedId) {
            val initUrl = baseUrl.toHttpUrl().newBuilder()
                .addPathSegment("ajax")
                .addPathSegment("illust")
                .addPathSegment(seedId)
                .addPathSegment("recommend")
                .addPathSegment("init")
                .addQueryParameter("limit", SEARCH_RESULTS_PER_PAGE.toString())
                .addQueryParameter("lang", "zh")
                .build()
            val body = apiObject(initUrl)
            relatedSeed = seedId
            relatedNextIds = body.arr("nextIds")?.mapNotNull { it.primitiveText() }.orEmpty()
        }

        val offset = (serverPage - 2) * SEARCH_RESULTS_PER_PAGE
        if (offset < 0 || offset >= relatedNextIds.size) return null
        val chunk = relatedNextIds.drop(offset).take(SEARCH_RESULTS_PER_PAGE)
        if (chunk.isEmpty()) return null

        val builder = baseUrl.toHttpUrl().newBuilder()
            .addPathSegment("ajax")
            .addPathSegment("illust")
            .addPathSegment("recommend")
            .addPathSegment("illusts")
            .addQueryParameter("lang", "zh")
        for (id in chunk) {
            builder.addEncodedQueryParameter("illust_ids[]", id)
        }
        val body = apiObject(builder.build())
        val rows = body.objects("illusts")
        if (rows.isEmpty()) return null
        return rows.mapNotNull(::parseArtwork).ifEmpty { null }
    }

    private suspend fun fetchSeriesWorks(seriesId: String): List<PixivSeriesWork> {
        val collected = LinkedHashMap<String, PixivSeriesWork>()
        var cursor = 0
        var pages = 0
        while (pages < SERIES_HARD_PAGE_CAP) {
            val url = baseUrl.toHttpUrl().newBuilder()
                .addPathSegment("touch")
                .addPathSegment("ajax")
                .addPathSegment("illust")
                .addPathSegment("series_content")
                .addPathSegment(seriesId)
                .addQueryParameter("last_order", cursor.toString())
                .addQueryParameter("lang", "zh")
                .build()
            val body = apiObject(url)
            val rows = body.objects("series_contents")
            if (rows.isEmpty()) break

            var minOrder = Int.MAX_VALUE
            for (row in rows) {
                val series = row.obj("series")
                val effectiveOrder = series?.int("content_order") ?: series?.int("order")
                val work = parseSeriesWork(row) ?: continue
                collected.putIfAbsent(work.artwork.id, work)
                if (effectiveOrder != null && effectiveOrder > 0 && effectiveOrder < minOrder) {
                    minOrder = effectiveOrder
                }
            }
            pages++
            if (minOrder == Int.MAX_VALUE || minOrder <= 1 || minOrder == cursor) break
            cursor = minOrder
        }
        return collected.values.sortedWith(
            compareBy<PixivSeriesWork> { it.order }.thenBy { it.artwork.uploadTimeMs },
        )
    }

    // ------------------------------------------------------------------
    // Small policy helpers
    // ------------------------------------------------------------------

    private fun requireSession(feature: String) {
        if (!prefs.hasSession) throw PixivException(loginRequiredMessage(feature))
    }

    private fun requireR18(feature: String) {
        if (!prefs.hasSession) throw PixivException(r18LoginMessage(feature))
    }

    private fun PixivFilters.localArtworkFilter(): ArtworkFilter = buildLocalArtworkFilter(
        contentType = contentType,
        rating = rating,
        ai = ai,
        includeTags = includeTags,
        excludeTags = excludeTags,
        authorInclude = authorInclude,
        authorExclude = authorExclude,
        authorId = authorId,
        minPages = minPages,
        maxPages = maxPages,
    )
}
