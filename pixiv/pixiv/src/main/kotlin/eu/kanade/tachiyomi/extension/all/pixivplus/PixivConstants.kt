package eu.kanade.tachiyomi.extension.all.pixivplus

internal object PixivConstants {
    const val BASE_URL = "https://www.pixiv.net"
    const val REFERER = "https://www.pixiv.net/"

    const val DEFAULT_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    const val ACCEPT_LANGUAGE = "zh-CN,zh;q=0.9,en;q=0.8,ja;q=0.7"

    const val DEFAULT_REQUEST_INTERVAL_MS = 500L
    const val MAX_RETRIES = 2

    /** Number of filtered results a search page should contain. */
    const val SEARCH_RESULTS_PER_PAGE = 48

    /**
     * Upper bound on raw result pages (60 artworks each) scanned to fill one
     * filtered search page. Prevents a super-selective filter from burning the
     * account's rate limit. 12 pages = 720 raw artworks.
     */
    const val SEARCH_MAX_SCAN_PAGES = 12

    /** Upper bound for "all works" of a very large artist profile. */
    const val USER_WORKS_HARD_PAGE_CAP = 100
    const val SERIES_HARD_PAGE_CAP = 100

    const val IMAGE_QUALITY_ORIGINAL = "original"
    const val IMAGE_QUALITY_REGULAR = "regular"
    const val IMAGE_QUALITY_SMALL = "small"
    const val IMAGE_QUALITY_THUMB = "thumb_mini"
}
