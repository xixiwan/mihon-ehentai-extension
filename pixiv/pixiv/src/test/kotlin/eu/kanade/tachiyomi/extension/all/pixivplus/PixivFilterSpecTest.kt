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

    private fun PixivFilters.check(prefix: String, value: Boolean) {
        @Suppress("UNCHECKED_CAST")
        val filter = first { it.name.startsWith(prefix) } as Filter<Boolean>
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
    fun `tag based searches append included and excluded tags to the word`() {
        val filters = PixivFilters()
        filters.select("关键词匹配", MatchMode.PARTIAL_TAG)
        filters.text("必须包含标签", "VOCALOID ボカロ")
        filters.text("排除标签", "R-18 漫画")
        assertFalse(filters.isDefaultSearch())

        val spec = filters.toSearchSpec("初音ミク")
        assertEquals("初音ミク VOCALOID ボカロ -R-18 -漫画", spec.word)
        assertEquals(MatchMode.PARTIAL_TAG, spec.matchMode)
        assertEquals(listOf("VOCALOID", "ボカロ"), spec.filter.includeTags)
        assertEquals(listOf("R-18", "漫画"), spec.filter.excludeTags)
        val url = spec.buildUrl(1)
        assertEquals("初音ミク VOCALOID ボカロ -R-18 -漫画", url.queryParameter("word"))
        assertEquals("s_tag", url.queryParameter("s_mode"))
    }

    @Test
    fun `title searches keep included tags local instead of changing the query`() {
        val filters = PixivFilters()
        filters.select("关键词匹配", MatchMode.TITLE_CAPTION)
        filters.text("必须包含标签", "VOCALOID ボカロ")
        filters.text("排除标签", "R-18 漫画")
        val spec = filters.toSearchSpec("初音ミク")
        assertEquals("初音ミク", spec.word)
        assertEquals("s_tc", spec.buildUrl(1).queryParameter("s_mode"))
        assertEquals(listOf("VOCALOID", "ボカロ"), spec.filter.includeTags)
        assertEquals(listOf("R-18", "漫画"), spec.filter.excludeTags)
    }

    @Test
    fun `empty keyword can be supplied by must-have tags`() {
        val filters = PixivFilters()
        filters.text("必须包含标签", "初音ミク VOCALOID")
        val spec = filters.toSearchSpec("")
        assertEquals("初音ミク VOCALOID", spec.word)
    }

    @Test
    fun `manga search passes every server side search parameter`() {
        val filters = PixivFilters()
        filters.select("作品类型", ContentType.MANGA)
        filters.select("排序", SortOrder.POPULAR)
        filters.select("内容分级", RatingFilter.R18)
        filters.select("AI 作品", AiFilter.EXCLUDE_GENERATED)
        filters.select("漫画语言", WorkLangFilter.JA)
        filters.text("制作工具", "Photoshop")
        filters.select("发布时间", DateRangeFilter.CUSTOM)
        filters.text("自定义起始日期", "2026-01-02")
        filters.text("自定义结束日期", "2026-02-03")
        filters.text("最小宽度", "1000")
        filters.text("最大宽度", "4000")
        filters.text("最小高度", "500")
        filters.text("最大高度", "3000")
        filters.select("画幅", AspectFilter.LANDSCAPE)
        filters.text("最少收藏数", "100")
        filters.text("最多收藏数", "5000")
        filters.check("仅原创作品", true)
        filters.text("必须包含标签", "foo")
        filters.text("最少页数", "2")
        filters.text("最多页数", "5")
        filters.text("包含作者", "alice")
        filters.text("排除作者", "bob")
        filters.text("限定作者", "123")

        val spec = filters.toSearchSpec("miku")
        assertEquals("miku foo", spec.word)
        assertEquals("manga", spec.bodyKey)
        assertEquals("manga", spec.searchPath)
        assertTrue(spec.rating.requiresLogin)
        assertTrue(spec.onlyOriginal)
        assertEquals("Photoshop", spec.tool)
        assertEquals("ja", spec.workLang)
        assertEquals("2026-01-02", spec.dateStart)
        assertEquals("2026-02-03", spec.dateEnd)
        assertEquals(1000, spec.widthMin)
        assertEquals(4000, spec.widthMax)
        assertEquals(500, spec.heightMin)
        assertEquals(3000, spec.heightMax)
        assertEquals("0.5", spec.aspect.ratio)
        assertEquals(100, spec.minBookmarks)
        assertEquals(5000, spec.maxBookmarks)
        assertEquals(listOf("foo"), spec.filter.includeTags)
        assertEquals(listOf("alice"), spec.filter.authorInclude)
        assertEquals(listOf("bob"), spec.filter.authorExclude)
        assertEquals("123", spec.filter.authorId)
        assertEquals(2, spec.filter.minPages)
        assertEquals(5, spec.filter.maxPages)

        val url = spec.buildUrl(3)
        assertEquals(listOf("ajax", "search", "manga", "miku foo"), url.pathSegments)
        assertEquals("s_tag_full", url.queryParameter("s_mode"))
        assertEquals("popular_d", url.queryParameter("order"))
        assertEquals("r18", url.queryParameter("mode"))
        assertEquals("1", url.queryParameter("ai_type"))
        assertEquals("zh", url.queryParameter("lang"))
        assertEquals("3", url.queryParameter("p"))
        assertEquals("2026-01-02", url.queryParameter("scd"))
        assertEquals("2026-02-03", url.queryParameter("ecd"))
        assertEquals("1000", url.queryParameter("wlt"))
        assertEquals("4000", url.queryParameter("wgt"))
        assertEquals("500", url.queryParameter("hlt"))
        assertEquals("3000", url.queryParameter("hgt"))
        assertEquals("0.5", url.queryParameter("ratio"))
        assertEquals("Photoshop", url.queryParameter("tool"))
        assertEquals("ja", url.queryParameter("work_lang"))
        assertEquals("100", url.queryParameter("blt"))
        assertEquals("5000", url.queryParameter("bgt"))
        assertNull(url.queryParameter("type"))

        val matching = PixivArtwork(
            id = "1", title = "t", kind = 1, xRestrict = 1, aiType = 1,
            tags = listOf("miku", "foo"), authorName = "alice", authorAccount = "alice",
            authorId = "123", pageCount = 3, isOriginal = true,
        )
        assertTrue(spec.matches(matching))
        assertFalse(spec.matches(matching.copy(isOriginal = false)))
        assertFalse(spec.matches(matching.copy(aiType = 2)))
        assertTrue(spec.matches(matching.copy(xRestrict = 2)))
        assertFalse(spec.matches(matching.copy(kind = 0)))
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
    fun `invalid filter input fails with readable messages instead of silently searching`() {
        val filters = PixivFilters()
        assertThrows(IllegalArgumentException::class.java) { filters.toSearchSpec("") }

        filters.text("最小宽度", "abc")
        val badWidth = assertThrows(IllegalArgumentException::class.java) { filters.toSearchSpec("miku") }
        assertTrue(badWidth.message.orEmpty().contains("最小宽度"))

        val fresh = PixivFilters()
        fresh.text("最少页数", "5")
        fresh.text("最多页数", "2")
        val badPages = assertThrows(IllegalArgumentException::class.java) { fresh.toSearchSpec("miku") }
        assertTrue(badPages.message.orEmpty().contains("页数"))

        val badDate = PixivFilters()
        badDate.select("发布时间", DateRangeFilter.CUSTOM)
        badDate.text("自定义起始日期", "2026-02-30")
        assertThrows(IllegalArgumentException::class.java) { badDate.toSearchSpec("miku") }

        val reversedDate = PixivFilters()
        reversedDate.select("发布时间", DateRangeFilter.CUSTOM)
        reversedDate.text("自定义起始日期", "2026-03-01")
        reversedDate.text("自定义结束日期", "2026-02-01")
        assertThrows(IllegalArgumentException::class.java) { reversedDate.toSearchSpec("miku") }

        val badAuthor = PixivFilters()
        badAuthor.text("限定作者", "abc")
        assertThrows(IllegalArgumentException::class.java) { badAuthor.toSearchSpec("miku") }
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
        assertEquals(BrowseMode.entries.size, (list.first { it.name == "浏览方式" } as Filter.Select<*>).values.size)
        assertEquals(1, list.count { it is Filter.Header && it.name.startsWith("Pixiv+ ·") })
    }
}
