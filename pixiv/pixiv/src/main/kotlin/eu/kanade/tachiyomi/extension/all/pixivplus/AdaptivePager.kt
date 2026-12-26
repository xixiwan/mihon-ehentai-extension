package eu.kanade.tachiyomi.extension.all.pixivplus

/**
 * Turns numbered raw pages into filtered, numbered result pages.
 *
 * Server-side filters (tags, AI, date, ...) usually do the heavy lifting. A few
 * conditions (author name, exclusion tags, page count, R-18G-only, ...) can
 * only be applied after the listing arrives. Those conditions would otherwise
 * leave holes in the page list. This pager fills each result page from as many
 * raw pages as needed and keeps leftovers for the next page.
 *
 * State is in memory and keyed by [getPage]'s `key`; a new search (or page 1)
 * starts from scratch. Jumping forward or backward is deterministic because
 * the pager rebuilds skipped pages from the same raw page sequence.
 */
internal class AdaptivePager<T>(
    private val perPage: Int = PixivConstants.SEARCH_RESULTS_PER_PAGE,
    private val maxScanPages: Int = PixivConstants.SEARCH_MAX_SCAN_PAGES,
) {
    data class Result<T>(val items: List<T>, val hasNext: Boolean)

    private val buffer = ArrayDeque<T>()
    private val seen = HashSet<String>()
    private var nextServerPage = 1
    private var currentPage = 0
    private var exhausted = false
    private var sessionKey: Any? = null
    private var hasSession = false

    private fun reset(key: Any?) {
        buffer.clear()
        seen.clear()
        nextServerPage = 1
        currentPage = 0
        exhausted = false
        sessionKey = key
        hasSession = true
    }

    suspend fun getPage(
        page: Int,
        key: Any?,
        idOf: (T) -> String,
        accept: (T) -> Boolean = { true },
        fetch: suspend (Int) -> List<T>?,
    ): Result<T> {
        require(page >= 1) { "页码必须从 1 开始" }

        // A new key, page 1, or a jump backwards always starts a fresh scan.
        if (!hasSession || sessionKey != key || page <= currentPage) {
            reset(key)
        }

        while (currentPage < page - 1) {
            takeBatch(idOf, accept, fetch)
            currentPage++
        }
        val items = takeBatch(idOf, accept, fetch)
        currentPage = page
        return Result(items, hasNext = buffer.isNotEmpty() || !exhausted)
    }

    private suspend fun takeBatch(
        idOf: (T) -> String,
        accept: (T) -> Boolean,
        fetch: suspend (Int) -> List<T>?,
    ): List<T> {
        var scans = 0
        while (buffer.size < perPage && !exhausted && scans < maxScanPages) {
            val raw = fetch(nextServerPage)
            nextServerPage++
            scans++
            if (raw == null) {
                exhausted = true
                break
            }
            if (raw.isEmpty()) {
                exhausted = true
                break
            }
            for (item in raw) {
                if (accept(item) && seen.add(idOf(item))) {
                    buffer.addLast(item)
                }
            }
        }

        // A condition so selective that 12 raw pages contain no accepted entry:
        // stop here instead of walking the entire search result set.
        if (scans >= maxScanPages && buffer.isEmpty() && !exhausted) {
            exhausted = true
        }

        val result = ArrayList<T>(minOf(perPage, buffer.size))
        while (result.size < perPage && buffer.isNotEmpty()) {
            result.add(buffer.removeFirst())
        }
        return result
    }
}
