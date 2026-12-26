package eu.kanade.tachiyomi.extension.all.pixivplus

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptivePagerTest {

    @Test
    fun `filtered results fill a page and keep leftovers for the next page`() = runBlocking {
        val pages = listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7))
        var calls = 0
        val pager = AdaptivePager<Int>(perPage = 2, maxScanPages = 12)
        val fetch: suspend (Int) -> List<Int>? = { page ->
            calls++
            pages.getOrNull(page - 1)
        }

        val first = pager.getPage(1, "key", { it.toString() }, { it % 2 == 0 }, fetch)
        assertEquals(listOf(2, 4), first.items)
        assertTrue(first.hasNext)
        assertEquals(2, calls)

        val second = pager.getPage(2, "key", { it.toString() }, { it % 2 == 0 }, fetch)
        assertEquals(listOf(6), second.items)
        assertFalse(second.hasNext)
        assertEquals(4, calls)
    }

    @Test
    fun `jumping forward rebuilds skipped pages and page one resets the session`() = runBlocking {
        val pager = AdaptivePager<Int>(perPage = 2, maxScanPages = 12)
        var calls = 0
        val fetch: suspend (Int) -> List<Int>? = { page ->
            calls++
            if (page <= 5) listOf(page * 10 + 1, page * 10 + 2) else null
        }

        val page2 = pager.getPage(2, "key", { it.toString() }, fetch = fetch)
        assertEquals(listOf(21, 22), page2.items)
        assertTrue(page2.hasNext)
        assertEquals(2, calls) // page 1 was skipped, then page 2 was read

        val page3 = pager.getPage(3, "key", { it.toString() }, fetch = fetch)
        assertEquals(listOf(31, 32), page3.items)
        assertEquals(3, calls)

        val page1 = pager.getPage(1, "key", { it.toString() }, fetch = fetch)
        assertEquals(listOf(11, 12), page1.items)
        assertEquals(4, calls)
        assertTrue(page1.hasNext)
    }

    @Test
    fun `changing key starts from the first raw page and duplicates are removed`() = runBlocking {
        val pager = AdaptivePager<Int>(perPage = 5, maxScanPages = 12)
        val pages = listOf(listOf(1, 2), listOf(2, 3), null)
        var calls = 0
        val fetch: suspend (Int) -> List<Int>? = { page ->
            calls++
            pages.getOrNull(page - 1)
        }

        val first = pager.getPage(1, "a", { it.toString() }, fetch = fetch)
        assertEquals(listOf(1, 2, 3), first.items)
        assertFalse(first.hasNext)
        assertEquals(3, calls)

        val other = pager.getPage(1, "b", { it.toString() }, fetch = fetch)
        assertEquals(listOf(1, 2, 3), other.items)
        assertEquals(6, calls)
    }

    @Test
    fun `a filter that matches nothing stops after maxScanPages`() = runBlocking {
        val pager = AdaptivePager<Int>(perPage = 1, maxScanPages = 2)
        var calls = 0
        val fetch: suspend (Int) -> List<Int>? = { page ->
            calls++
            listOf(page)
        }

        val result = pager.getPage(1, "strong", { it.toString() }, { false }, fetch)
        assertTrue(result.items.isEmpty())
        assertFalse(result.hasNext)
        assertEquals(2, calls)
    }

    @Test
    fun `raw page that is null means end of results`() = runBlocking {
        val pager = AdaptivePager<Int>(perPage = 2, maxScanPages = 2)
        val first = pager.getPage(1, "end", { it.toString() }) { page ->
            if (page == 1) listOf(1) else null
        }
        assertEquals(listOf(1), first.items)
        assertFalse(first.hasNext)
        val second = pager.getPage(2, "end", { it.toString() }) { page ->
            if (page == 1) listOf(1) else null
        }
        assertTrue(second.items.isEmpty())
        assertFalse(second.hasNext)
    }

    @Test
    fun `page number below one is rejected`() = runBlocking {
        val pager = AdaptivePager<Int>()
        try {
            pager.getPage(0, "x", { it.toString() }) { emptyList() }
            throw AssertionError("expected IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
            // expected
        }
    }
}
