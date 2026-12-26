package eu.kanade.tachiyomi.extension.all.pixivplus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PixivSessionTest {

    @Test
    fun `session parser accepts bare value pair and full cookie`() {
        assertEquals("12345_abcdef-789", parsePixivSessionId("12345_abcdef-789"))
        assertEquals("abcdef", parsePixivSessionId("PHPSESSID=abcdef"))
        assertEquals("abcdef", parsePixivSessionId("Cookie: foo=bar; PHPSESSID=abcdef; other=1"))
        assertEquals("quoted", parsePixivSessionId("PHPSESSID=\"quoted\"; extra=1"))
        assertEquals("", parsePixivSessionId("foo=bar; baz=qux"))
        assertEquals("", parsePixivSessionId(""))
        assertEquals("", parsePixivSessionId("   "))
        assertEquals("", parsePixivSessionId("foo=bar"))
    }

    @Test
    fun `owner id is read from the common session prefix`() {
        assertEquals("12345", pixivSessionOwnerId("12345_abcdef"))
        assertNull(pixivSessionOwnerId("abcdef"))
        assertNull(pixivSessionOwnerId("abc_123"))
        assertNull(pixivSessionOwnerId(""))
    }
}
