package eu.kanade.tachiyomi.extension.all.pixivplus

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PixivModelsTest {

    private fun readResource(name: String): String =
        requireNotNull(javaClass.classLoader?.getResource(name)) { "missing test resource $name" }.readText()

    private fun fixtureObject(name: String): JsonObject = parseJsonObject(readResource(name))

    private fun fixtureArray(name: String): JsonArray =
        PixivJson.parseToJsonElement(readResource(name)) as JsonArray

    @Test
    fun `desktop artwork detail is parsed with stats tags and UTC date`() {
        val artwork = parseArtwork(fixtureObject("artwork_detail.json"))!!
        assertEquals("153607983", artwork.id)
        assertEquals("ファム・スール", artwork.title)
        assertEquals(0, artwork.kind)
        assertEquals(0, artwork.xRestrict)
        assertEquals("Mika Pikazo", artwork.authorName)
        assertEquals("igix", artwork.authorAccount)
        assertEquals("1039353", artwork.authorId)
        assertEquals(1, artwork.pageCount)
        assertEquals(1627, artwork.width)
        assertEquals(2337, artwork.height)
        assertEquals(1, artwork.aiType)
        assertEquals(false, artwork.isOriginal)
        assertEquals(10988, artwork.bookmarkCount)
        assertEquals(8769, artwork.likeCount)
        assertEquals(54182, artwork.viewCount)
        assertEquals(24, artwork.commentCount)
        assertTrue(artwork.tags.contains("ファム・スール"))
        assertEquals("梵·醺儿", artwork.tagTranslations["ファム・スール"])
        assertTrue(abs(artwork.uploadTimeMs - 1_798_038_000_000L) < 2_000L)
        assertTrue(artwork.thumbnailUrl.orEmpty().startsWith("https://i.pximg.net/"))
    }

    @Test
    fun `desktop search ranking touch and discovery rows share one model`() {
        val search = parseArtwork(fixtureObject("artwork_search_item.json"))!!
        assertEquals("153755277", search.id)
        assertEquals(2, search.pageCount)
        assertEquals(1775, search.width)
        assertEquals(2088, search.height)
        assertEquals(1, search.aiType)
        assertEquals(false, search.isOriginal)
        assertEquals("63443447", search.authorId)
        assertTrue(search.tags.contains("初音ミク"))
        assertTrue(search.uploadTimeMs > 1_798_000_000_000L)

        val touch = parseArtwork(fixtureObject("artwork_touch_item.json"))!!
        assertEquals("153755277", touch.id)
        assertEquals("63443447", touch.authorId)
        assertEquals("しろぬ", touch.authorName)
        assertEquals("shirodog_283p", touch.authorAccount)
        assertEquals(1_798_290_480_000L, touch.uploadTimeMs)
        assertEquals(2, touch.pageCount)
        assertFalse(touch.isOriginal == true)

        val ranking = parseArtwork(fixtureObject("artwork_ranking_item.json"))!!
        assertEquals("153607983", ranking.id)
        assertEquals(0, ranking.kind)
        assertEquals("Mika Pikazo", ranking.authorName)
        assertEquals("1039353", ranking.authorId)
        assertEquals(1_798_038_049_000L, ranking.uploadTimeMs)
        assertTrue(ranking.tags.contains("PGST"))
        assertEquals(0, ranking.xRestrict)

        val discovery = parseArtwork(fixtureObject("discovery_item.json"))!!
        assertEquals("153693908", discovery.id)
        assertEquals(0, discovery.kind)
        assertEquals("2397074", discovery.authorId)
        assertTrue(discovery.pageCount >= 1)
        assertNotNull(discovery.thumbnailUrl)
    }

    @Test
    fun `artwork filter matches local conditions`() {
        val artwork = parseArtwork(fixtureObject("artwork_touch_item.json"))!!
        val defaults = ArtworkFilter()
        assertTrue(defaults.matches(artwork))

        assertTrue(defaults.copy(includeTags = listOf("初音ミク", "VOCALOID")).matches(artwork))
        assertFalse(defaults.copy(includeTags = listOf("初音ミク", "不存在")).matches(artwork))
        assertFalse(defaults.copy(excludeTags = listOf("初音ミク")).matches(artwork))
        assertTrue(defaults.copy(excludeTags = listOf("不存在")).matches(artwork))

        assertTrue(defaults.copy(authorInclude = listOf("SHIRODOG")).matches(artwork))
        assertTrue(defaults.copy(authorInclude = listOf("しろぬ")).matches(artwork))
        assertFalse(defaults.copy(authorInclude = listOf("mika")).matches(artwork))
        assertFalse(defaults.copy(authorExclude = listOf("しろ")).matches(artwork))
        assertTrue(defaults.copy(authorId = "63443447").matches(artwork))
        assertFalse(defaults.copy(authorId = "1").matches(artwork))

        assertTrue(defaults.copy(minPages = 2, maxPages = 2).matches(artwork))
        assertFalse(defaults.copy(minPages = 3).matches(artwork))
        assertFalse(defaults.copy(maxPages = 1).matches(artwork))
        assertTrue(defaults.copy(rating = RatingFilter.SAFE).matches(artwork))
        assertFalse(defaults.copy(rating = RatingFilter.R18_ONLY).matches(artwork))
        assertTrue(defaults.copy(ai = AiFilter.NON_AI_ONLY).matches(artwork))
        assertFalse(defaults.copy(ai = AiFilter.AI_ONLY).matches(artwork))
        assertTrue(defaults.copy(ai = AiFilter.EXCLUDE_GENERATED).matches(artwork))
        assertTrue(defaults.copy(contentType = ContentType.ILLUST).matches(artwork))
        assertFalse(defaults.copy(contentType = ContentType.MANGA).matches(artwork))
        assertTrue(defaults.copy(contentType = ContentType.ILLUST_AND_UGOIRA).matches(artwork))
    }

    @Test
    fun `pages ugoira user and series payloads are parsed`() {
        val pages = parsePageUrls(fixtureArray("pages_detail.json"))
        assertEquals(1, pages.size)
        assertTrue(pages.first().pick("original")!!.endsWith(".png"))
        assertTrue(pages.first().pick("regular")!!.endsWith("_master1200.jpg"))
        assertTrue(pages.first().pick("small")!!.contains("/c/540x540_70/"))
        assertTrue(pages.first().pick("thumb_mini")!!.contains("/c/128x128/"))

        val ugoira = parseUgoiraMeta(fixtureObject("ugoira_meta.json"))!!
        assertEquals(34, ugoira.frameCount)
        assertEquals(3400L, ugoira.totalDurationMs)
        assertEquals("image/jpeg", ugoira.mimeType)

        val user = parseUser(fixtureObject("user_detail.json"))!!
        assertEquals("1039353", user.id)
        assertEquals("Mika Pikazo", user.name)
        assertEquals("igix", user.account)
        assertEquals(1548, user.following)
        assertTrue(user.premium)
        assertTrue(user.commentHtml.orEmpty().contains("Illustrator"))
        assertNotNull(user.avatarBig)

        val info = parseSeriesInfo(fixtureObject("series_info.json"))!!
        assertEquals("82799", info.id)
        assertEquals("合コンに行ったら女がいなかった", info.title)
        assertEquals("30612000", info.userId)
        assertEquals(30, info.workCount)
        assertNotNull(info.coverUrl)

        val rows = fixtureArray("series_content.json")
        val first = parseSeriesWork(rows.first() as JsonObject)!!
        val second = parseSeriesWork(rows.last() as JsonObject)!!
        assertEquals(30, first.order)
        assertEquals(29, second.order)
        assertEquals("153657118", first.artwork.id)
        assertTrue(first.artwork.pageCount > 1)
    }

    @Test
    fun `mappings build chapters and rich descriptions`() {
        val artwork = parseArtwork(fixtureObject("artwork_detail.json"))!!
        val manga = artwork.toSManga()
        assertEquals("/artworks/153607983", manga.url)
        assertEquals("ファム・スール", manga.title)
        assertEquals("Mika Pikazo", manga.author)
        assertEquals("Mika Pikazo", manga.artist)
        assertEquals("https://i.pximg.net/img-master/img/2026/12/24/00/00/49/153607983_p0_master1200.jpg", manga.thumbnail_url)

        val chapter = artwork.toDetailChapter()
        assertEquals("/artworks/153607983", chapter.url)
        assertEquals("全 1 页 · 插画", chapter.name)
        assertEquals(1f, chapter.chapter_number)
        assertEquals(artwork.uploadTimeMs, chapter.date_upload)
        assertEquals("插画", chapter.scanlator)

        val description = buildArtworkDescription(artwork)
        assertTrue(description.contains("画师：Mika Pikazo (@igix)"))
        assertTrue(description.contains("收藏 10988"))
        assertTrue(description.contains("梵·醺儿"))
        assertTrue(description.contains("链接：https://www.pixiv.net/artworks/153607983"))
        assertTruthy(description.contains("简介："))
        assertFalse(description.contains("Ugoira 是 pixiv 的逐帧动图"))

        val ugoiraDescription = buildArtworkDescription(
            artwork.copy(kind = 2),
            ugoira = PixivUgoiraMeta(34, 3400, "image/jpeg"),
        )
        assertTrue(ugoiraDescription.contains("Ugoira 是 pixiv 的逐帧动图"))
        assertTrue(ugoiraDescription.contains("共 34 帧，总时长 3.40 秒"))

        val blank = artwork.copy(title = "  ", id = "42")
        assertEquals("无题 #42", blank.displayTitle())

        val user = parseUser(fixtureObject("user_detail.json"))!!
        val userManga = user.toSManga()
        assertEquals("/users/1039353", userManga.url)
        assertEquals("Mika Pikazo", userManga.title)
        val userDescription = buildUserDescription(user)
        assertTrue(userDescription.contains("账号：@igix"))
        assertTrue(userDescription.contains("UID：1039353"))
        assertTrue(userDescription.contains("链接：https://www.pixiv.net/users/1039353"))

        val series = parseSeriesInfo(fixtureObject("series_info.json"))!!
        val seriesManga = series.toSManga()
        assertEquals("/user/30612000/series/82799", seriesManga.url)
        assertEquals("合コンに行ったら女がいなかった", seriesManga.title)
        assertTrue(buildSeriesDescription(series).contains("共 30 部作品"))
    }

    @Test
    fun `standalone artist book keeps its identity with the normal artist description`() {
        val user = parseUser(fixtureObject("user_detail.json"))!!
        val normalArtist = user.toSManga()
        val book = user.toArtistBookSManga()

        assertEquals("/users/1039353", normalArtist.url)
        assertEquals("/artist-book/1039353", book.url)
        assertFalse(normalArtist.url == book.url)
        assertEquals("画师全集 · Mika Pikazo", book.title)
        assertFalse(normalArtist.title == book.title)
        assertEquals("Mika Pikazo", book.author)
        assertEquals("Mika Pikazo", book.artist)
        assertEquals(user.avatarBig, book.thumbnail_url)

        val note = book.description.orEmpty()
        assertEquals(buildUserDescription(user), note)
        assertFalse(note.contains("【画师全集"))
        assertFalse(note.contains("/artist-book/"))
        assertTrue(note.contains("账号：@igix"))
        assertTrue(note.contains("UID：1039353"))

        val target = PixivTarget.fromStoredUrl(book.url)
        assertEquals(PixivTarget.ArtistBook("1039353"), target)
    }

    @Test
    fun `artist works cache round trips and rejects malformed data`() {
        val works = listOf(
            PixivArtwork(id = "1", title = "Alpha", kind = 1, pageCount = 3, uploadTimeMs = 1_234L),
            PixivArtwork(id = "2", title = "", kind = 0, pageCount = 1, uploadTimeMs = 5_678L),
        )
        val cache = ArtistWorksCache(works, updatedAtMs = 10_000L, fullAtMs = 9_000L, maxWorks = 300)
        val decoded = decodeArtistWorksCache(encodeArtistWorksCache(cache))
        assertEquals(cache, decoded)
        assertNull(decodeArtistWorksCache("not json"))
        assertNull(decodeArtistWorksCache("""{"version":99}"""))
        assertNull(decodeArtistWorksCache("""{"version":1}"""))
    }

    @Test
    fun `followed artists json maps to artist-book entries`() {
        val body = parseJsonObject(
            """
            {
              "users":[
                {"userId":"101","userName":"Alice","profileImageUrl":"https://i.pximg.net/a.jpg","userComment":"hello"},
                {"userId":"202","userName":"Bob"}
              ],
              "total":25
            }
            """.trimIndent(),
        )
        val users = body.objects("users").mapNotNull(::parseUser)
        assertEquals(listOf("101", "202"), users.map { it.id })
        assertEquals("Alice", users[0].name)
        assertEquals("https://i.pximg.net/a.jpg", users[0].avatar)
        assertEquals("hello", users[0].commentHtml)
        val books = users.map { it.toArtistBookSManga() }
        assertEquals("/artist-book/101", books[0].url)
        assertEquals("画师全集 · Alice", books[0].title)
        assertTrue(books[0].description.orEmpty().contains("hello"))
    }

    @Test
    fun `user-search next data parsing tolerates missing users and missing ids`() {
        val html = """
            <html><body>
              <script id="__NEXT_DATA__" type="application/json">
              {"props":{"pageProps":{
                "userIds":["101","999"],
                "userData":{"users":{
                  "101":{"userId":"101","name":"Alice","imageBig":"https://i.pximg.net/a.png","pixivId":"alice"}
                }}
              }}}
              </script>
            </body></html>
        """.trimIndent()
        val users = parseUserSearchPage(html)
        assertEquals(listOf("101", "999"), users.map { it.id })
        assertEquals("101", users.first().id)
        assertEquals("Alice", users.first().name)
        assertEquals("alice", users.first().account)
        assertEquals("用户 999", users.last().name)

        val withoutIdsJson = """{"props":{"pageProps":{"userData":{"users":{"2":{"userId":"2","name":"Bob"},"1":{"userId":"1","name":"Ann"}}}}}}"""
        val withoutIds = """<html><body><script id="__NEXT_DATA__" type="application/json">$withoutIdsJson</script></body></html>"""
        val mapped = parseUserSearchPage(withoutIds)
        assertEquals(listOf("2", "1"), mapped.map { it.id })
        assertEquals(emptyList<PixivUser>(), parseUserSearchPage("<html></html>"))
    }

    @Test
    fun `artist search api response keeps page order and tolerates missing user fields`() {
        val body = parseJsonObject(
            """
            {
              "users":[
                {"userId":"101","name":"Alice","imageBig":"https://i.pximg.net/a.png"},
                {"name":"Bob"}
              ],
              "page":{"userIds":[101,202],"total":2}
            }
            """.trimIndent(),
        )
        val users = parseUserSearchApi(body)
        assertEquals(listOf("101", "202"), users.map { it.id })
        assertEquals("Alice", users[0].name)
        assertEquals("Bob", users[1].name)

        val idsOnly = parseJsonObject("""{"page":{"userIds":[303,404],"total":2}}""")
        assertEquals(listOf("303", "404"), parseUserSearchApi(idsOnly).map { it.id })
        assertEquals("用户 303", parseUserSearchApi(idsOnly).first().name)
        assertEquals(emptyList<PixivUser>(), parseUserSearchApi(parseJsonObject("{}")))
    }

    @Test
    fun `timezone offsets and html are handled`() {
        assertEquals(1_798_038_000_000L, parsePixivDateToMillis("2026-12-23T15:00:00+00:00"))
        assertEquals(1_798_038_000_000L, parsePixivDateToMillis("2026-12-24T00:00:00+09:00"))
        assertEquals(1_798_038_000_000L, parsePixivDateToMillis("2026-12-23T15:00:00Z"))
        assertEquals(1_798_290_530_000L, parsePixivDateToMillis("2026-12-26T22:08:50+09:00"))
        assertEquals(0L, parsePixivDateToMillis("not a date"))
        assertEquals(0L, parsePixivDateToMillis(null))
        assertEquals("2026-12-24 00:00", formatPixivDate(1_798_038_000_000L))

        val text = cleanHtmlToText("Hello <b>world</b><br>line2 &amp; more")
        assertTrue(text.contains("Hello"))
        assertTrue(text.contains("world"))
        assertTrue(text.contains("line2 & more"))
    }

    private fun assertTruthy(value: Boolean) = assertTrue(value)
}
