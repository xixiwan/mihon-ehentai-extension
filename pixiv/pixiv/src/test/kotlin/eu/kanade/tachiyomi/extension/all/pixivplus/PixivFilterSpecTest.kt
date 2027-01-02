package eu.kanade.tachiyomi.extension.all.pixivplus

import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PixivFilterSpecTest {

    private fun PixivFilters.select(prefix: String, value: Enum<*>) {
        @Suppress("UNCHECKED_CAST")
        val filter = first { it.name.startsWith(prefix) } as Filter<Int>
        filter.state = value.ordinal
    }

    private fun PixivFilters.text(prefix: String, value: String) {
        @Suppress("UNCHECKED_CAST")
        val filter = first { it.name.startsWith(prefix) } as Filter<String>
        filter.state = value
    }

    @Test
    fun `default search spec builds a sane all-artworks request`() {
        val filters = PixivFilters()
        assertTrue(filters.isDefaultSearch())
        assertEquals(BrowseMode.SEARCH, filters.browseMode)
        assertEquals(ContentType.ALL, filters.contentType)
        assertEquals(MatchMode.EXACT_TAG, filters.matchMode)
        assertEquals(RatingFilter.ALL, filters.rating)

        val spec = filters.toSearchSpec("初音ミク")
        assertEquals("初音ミク", spec.word)
        assertEquals("illustManga", spec.bodyKey)
        assertEquals("artworks", spec.searchPath)
        assertEquals(ArtworkFilter(), spec.filter)
        assertFalse(spec.rating.requiresLogin)
        assertTrue(spec.matches(PixivArtwork(id = "1", title = "t")))

        val url = spec.buildUrl(2)
        assertEquals(listOf("ajax", "search", "artworks", "初音ミク"), url.pathSegments)
        assertEquals("初音ミク", url.queryParameter("word"))
        assertEquals("s_tag_full", url.queryParameter("s_mode"))
        assertEquals("date_d", url.queryParameter("order"))
        assertEquals("all", url.queryParameter("mode"))
        assertEquals("2", url.queryParameter("p"))
        assertEquals("zh", url.queryParameter("lang"))
        assertEquals("all", url.queryParameter("type"))
        assertNull(url.queryParameter("ai_type"))
        assertNull(url.queryParameter("scd"))
        assertNull(url.queryParameter("work_lang"))
        assertNull(url.queryParameter("blt"))
    }

    @Test
    fun `tag based searches append excluded tags to the word`() {
        val filters = PixivFilters()
        filters.select("关键词匹配", MatchMode.PARTIAL_TAG)
        filters.text("排除标签", "R-18 漫画")
        assertFalse(filters.isDefaultSearch())

        val spec = filters.toSearchSpec("初音ミク")
        assertEquals("初音ミク -R-18 -漫画", spec.word)
        assertEquals(MatchMode.PARTIAL_TAG, spec.matchMode)
        assertEquals(listOf("R-18", "漫画"), spec.filter.excludeTags)
        val url = spec.buildUrl(1)
        assertEquals("初音ミク -R-18 -漫画", url.queryParameter("word"))
        assertEquals("s_tag", url.queryParameter("s_mode"))
    }

    @Test
    fun `title searches keep excluded tags local instead of changing the query`() {
        val filters = PixivFilters()
        filters.select("关键词匹配", MatchMode.TITLE_CAPTION)
        filters.text("排除标签", "R-18 漫画")
        val spec = filters.toSearchSpec("初音ミク")
        assertEquals("初音ミク", spec.word)
        assertEquals("s_tc", spec.buildUrl(1).queryParameter("s_mode"))
        assertEquals(listOf("R-18", "漫画"), spec.filter.excludeTags)
    }

    @Test
    fun `visible search filters build a manga request`() {
        val filters = PixivFilters()
        filters.select("作品类型", ContentType.MANGA)
        filters.select("排序", SortOrder.POPULAR)
        filters.select("内容分级", RatingFilter.R18)
        filters.select("AI 作品", AiFilter.EXCLUDE_GENERATED)
        filters.text("排除标签", "R-18")

        val spec = filters.toSearchSpec("miku")
        assertEquals("miku -R-18", spec.word)
        assertEquals("manga", spec.bodyKey)
        assertEquals("manga", spec.searchPath)
        assertTrue(spec.rating.requiresLogin)
        assertEquals(listOf("R-18"), spec.filter.excludeTags)

        val url = spec.buildUrl(3)
        assertEquals(listOf("ajax", "search", "manga", "miku -R-18"), url.pathSegments)
        assertEquals("s_tag_full", url.queryParameter("s_mode"))
        assertEquals("popular_d", url.queryParameter("order"))
        assertEquals("r18", url.queryParameter("mode"))
        assertEquals("1", url.queryParameter("ai_type"))
        assertEquals("zh", url.queryParameter("lang"))
        assertEquals("3", url.queryParameter("p"))
        assertNull(url.queryParameter("scd"))
        assertNull(url.queryParameter("wlt"))
        assertNull(url.queryParameter("ratio"))
        assertNull(url.queryParameter("tool"))
        assertNull(url.queryParameter("work_lang"))
        assertNull(url.queryParameter("blt"))
        assertNull(url.queryParameter("type"))

        val matching = PixivArtwork(
            id = "1", title = "t", kind = 1, xRestrict = 1, aiType = 1,
            tags = listOf("miku"), pageCount = 3,
        )
        assertTrue(spec.matches(matching))
        assertFalse(spec.matches(matching.copy(aiType = 2)))
        assertTrue(spec.matches(matching.copy(xRestrict = 2)))
        assertFalse(spec.matches(matching.copy(kind = 0)))
        assertFalse(spec.matches(matching.copy(tags = listOf("R-18"))))
    }

    @Test
    fun `content type selects the right search endpoint`() {
        val filters = PixivFilters()

        filters.select("作品类型", ContentType.ILLUST)
        val illust = filters.toSearchSpec("miku").buildUrl(1)
        assertEquals("illustrations", illust.pathSegments[2])
        assertEquals("illust", illust.queryParameter("type"))

        filters.select("作品类型", ContentType.UGOIRA)
        val ugoira = filters.toSearchSpec("miku").buildUrl(1)
        assertEquals("illustrations", ugoira.pathSegments[2])
        assertEquals("ugoira", ugoira.queryParameter("type"))

        filters.select("作品类型", ContentType.ILLUST_AND_UGOIRA)
        val both = filters.toSearchSpec("miku").buildUrl(1)
        assertEquals("illustrations", both.pathSegments[2])
        assertEquals("illust_and_ugoira", both.queryParameter("type"))
    }

    @Test
    fun `date ranges are resolved in JST from a fixed clock`() {
        val now = 1_798_254_000_000L // 2026-12-26 12:00 JST
        assertEquals(null to null, resolveDateRange(DateRangeFilter.ANY, "2026-01-01", "2026-02-01", now))
        assertEquals("2026-12-24" to "2026-12-26", resolveDateRange(DateRangeFilter.LAST_3_DAYS, "", "", now))
        assertEquals("2026-12-20" to "2026-12-26", resolveDateRange(DateRangeFilter.LAST_7_DAYS, "", "", now))
        assertEquals("2026-11-27" to "2026-12-26", resolveDateRange(DateRangeFilter.LAST_30_DAYS, "", "", now))
        assertEquals("2026-09-28" to "2026-12-26", resolveDateRange(DateRangeFilter.LAST_90_DAYS, "", "", now))
        assertEquals("2026-01-01" to "2026-12-26", resolveDateRange(DateRangeFilter.THIS_YEAR, "", "", now))
        assertEquals("2025-01-01" to "2025-12-31", resolveDateRange(DateRangeFilter.LAST_YEAR, "", "", now))
        assertEquals(
            "2026-02-01" to "2026-02-28",
            resolveDateRange(DateRangeFilter.CUSTOM, "2026-02-01", "2026-02-28", now),
        )
        assertEquals(
            "2026-02-01" to null,
            resolveDateRange(DateRangeFilter.CUSTOM, "2026-02-01", "", now),
        )
    }

    @Test
    fun `empty search keyword fails with a readable message`() {
        val error = assertThrows(IllegalArgumentException::class.java) { PixivFilters().toSearchSpec("") }
        assertTrue(error.message.orEmpty().contains("搜索关键词"))
    }

    @Test
    fun `ranking dates are validated and the filter list keeps its instance`() {
        assertEquals("20261225", normalizeRankingDate(" 20261225 "))
        assertNull(normalizeRankingDate(""))
        assertThrows(IllegalArgumentException::class.java) { normalizeRankingDate("2026-12-25") }
        assertThrows(IllegalArgumentException::class.java) { normalizeRankingDate("20260230") }

        val filters = PixivFilters()
        val list = FilterList(filters)
        assertSame(filters, list.asPixivFilters())
        assertEquals(
            listOf(
                "SEARCH", "RANKING", "LATEST", "USER", "BOOKMARKS", "FOLLOWING", "SERIES", "ARTIST_BOOK",
                "FOLLOWING_ARTISTS",
            ),
            BrowseMode.entries.map { it.name },
        )
        assertEquals(BrowseMode.entries.size, (list.first { it.name == "浏览方式" } as Filter.Select<*>).values.size)
        assertEquals(
            listOf("浏览方式", "作品类型", "关键词匹配", "排序", "内容分级", "AI 作品", "排除标签（空格分隔）", "排行榜类型"),
            list.map { it.name },
        )
        assertTrue(list.none { it is Filter.Header || it is Filter.Separator })
    }
}
