package eu.kanade.tachiyomi.extension.all.pixivplus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PixivTargetsTest {

    @Test
    fun `pixiv links become typed lookups`() {
        assertEquals(
            PixivLookup.Illustration("12345"),
            parseQueryLookup("https://www.pixiv.net/artworks/12345"),
        )
        assertEquals(
            PixivLookup.Illustration("12345"),
            parseQueryLookup("https://www.pixiv.net/en/artworks/12345?foo=bar"),
        )
        assertEquals(
            PixivLookup.UserId("42"),
            parseQueryLookup("https://www.pixiv.net/en/users/42/artworks"),
        )
        assertEquals(
            PixivLookup.Series("82799", "30612000"),
            parseQueryLookup("https://www.pixiv.net/user/30612000/series/82799"),
        )
        assertEquals(
            PixivLookup.UserAccount("mikapikazo"),
            parseQueryLookup("https://pixiv.me/mikapikazo"),
        )
        assertEquals(
            PixivLookup.UserAccount("mikapikazo"),
            parseQueryLookup("@mikapikazo"),
        )
        assertEquals(
            PixivLookup.Illustration("9"),
            parseQueryLookup("https://www.pixiv.net/member_illust.php?mode=medium&illust_id=9"),
        )
        assertEquals(
            PixivLookup.UserId("7"),
            parseQueryLookup("https://www.pixiv.net/member.php?id=7"),
        )
        assertEquals(PixivLookup.Illustration("5"), parseQueryLookup("pixiv:https://www.pixiv.net/artworks/5"))
        assertEquals(
            PixivLookup.ArtistBook(userId = "1039353"),
            parseQueryLookup("artistbook:1039353"),
        )
        assertEquals(
            PixivLookup.ArtistBook(account = "mikapikazo"),
            parseQueryLookup("artistbook:@mikapikazo"),
        )
        assertEquals(
            PixivLookup.ArtistBook(userId = "1039353"),
            parseQueryLookup("https://www.pixiv.net/artist-book/1039353"),
        )
        assertNull(parseQueryLookup("初音ミク"))
        assertNull(parseQueryLookup("12345"))
        assertNull(parseQueryLookup("https://example.com/artworks/5"))
        assertNull(parseQueryLookup("foo:bar"))
    }

    @Test
    fun `command prefixes and mode specific bare values are accepted`() {
        assertEquals(PixivLookup.Illustration("101"), parseQueryLookup("aid:101"))
        assertEquals(PixivLookup.Illustration("101"), parseQueryLookup("illust:101"))
        assertEquals(PixivLookup.Illustration("101"), parseQueryLookup(" artwork:101 "))
        assertEquals(PixivLookup.UserId("202"), parseQueryLookup("user:202"))
        assertEquals(PixivLookup.UserAccount("alice"), parseQueryLookup("user:alice"))
        assertEquals(PixivLookup.Series("303", null), parseQueryLookup("series:303"))
        assertEquals(PixivLookup.Series("303", null), parseQueryLookup("sid:303"))
        assertNull(parseQueryLookup("aid:abc"))

        assertEquals(PixivLookup.Illustration("55"), parseArtworkSelector("55"))
        assertEquals(PixivLookup.UserId("55"), parseUserSelector("55"))
        assertEquals(PixivLookup.UserAccount("alice"), parseUserSelector("@alice"))
        assertEquals(PixivLookup.UserAccount("alice_01"), parseUserSelector("alice_01"))
        assertEquals(PixivLookup.Series("66", null), parseSeriesSelector("66"))
        assertEquals(
            PixivLookup.Series("66", "77"),
            parseSeriesSelector("https://www.pixiv.net/user/77/series/66"),
        )
        assertNull(parseArtworkSelector("not-an-id"))
        assertNull(parseUserSelector("not a user"))
    }

    @Test
    fun `explicit user selectors are distinguished from plain nicknames`() {
        assertTrue(isExplicitUserSelector("https://www.pixiv.net/users/77563167"))
        assertTrue(isExplicitUserSelector("@Mirarei"))
        assertTrue(isExplicitUserSelector("77563167"))
        assertTrue(isExplicitUserSelector("user:Mirarei"))
        assertFalse(isExplicitUserSelector("Mirarei"))
        assertFalse(isExplicitUserSelector("Mirarei 🎶"))
        assertFalse(isExplicitUserSelector(""))
    }

    @Test
    fun `stored paths are parsed without treating arbitrary hosts as pixiv`() {
        assertEquals(PixivTarget.Illustration("1"), PixivTarget.fromStoredUrl("/artworks/1"))
        assertEquals(PixivTarget.User("2"), PixivTarget.fromStoredUrl("/users/2"))
        assertEquals(
            PixivTarget.Series("3", "4"),
            PixivTarget.fromStoredUrl("/user/4/series/3"),
        )
        assertEquals(PixivTarget.Series("3", null), PixivTarget.fromStoredUrl("/series/3"))
        assertEquals(PixivTarget.ArtistBook("1039353"), PixivTarget.fromStoredUrl("/artist-book/1039353"))
        assertNull(PixivTarget.fromStoredUrl("https://example.com/artworks/1"))
        assertEquals("1", storedArtworkId("/artworks/1"))
        assertNull(storedArtworkId("/users/2"))
        assertEquals("/artworks/9", PixivTarget.Illustration("9").storedUrl)
    }
}
