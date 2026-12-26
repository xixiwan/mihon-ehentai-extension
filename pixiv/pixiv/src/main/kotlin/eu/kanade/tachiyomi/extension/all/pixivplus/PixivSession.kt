package eu.kanade.tachiyomi.extension.all.pixivplus

/**
 * Accepts any of these forms from the settings screen:
 *  - a bare PHPSESSID value
 *  - `PHPSESSID=...`
 *  - a full browser Cookie header containing PHPSESSID
 *
 * Only the PHPSESSID pair is ever forwarded to pixiv.net. Anything else in
 * the pasted cookie string is intentionally discarded.
 */
internal fun parsePixivSessionId(raw: String): String {
    var value = raw.trim()
    if (value.startsWith("Cookie:", ignoreCase = true)) {
        value = value.substringAfter(':').trim()
    }
    if (value.isEmpty()) return ""

    val pair = Regex("""(?:^|[;\s])PHPSESSID\s*=\s*([^;\s]+)""", RegexOption.IGNORE_CASE)
        .find(value)
    if (pair != null) return sanitizeSessionValue(pair.groupValues[1])

    // A bare session id contains no cookie separators or assignments.
    return if (!value.contains(';') && !value.contains('=') && !value.contains(Regex("""\s"""))) {
        sanitizeSessionValue(value)
    } else {
        ""
    }
}

private fun sanitizeSessionValue(value: String): String =
    value.trim().trim('"', '\'').takeWhile { !it.isWhitespace() && it != ';' }

/** Pixiv session ids commonly start with `<user id>_`; that is a useful fallback for self lookups. */
internal fun pixivSessionOwnerId(sessionId: String): String? =
    Regex("""^(\d+)_""").find(sessionId)?.groupValues?.get(1)

internal class PixivRateLimiter {
    private var nextAllowedAtNanos = 0L

    @Synchronized
    fun acquire(intervalMs: Long) {
        if (intervalMs <= 0L) return
        val waitNanos = nextAllowedAtNanos - System.nanoTime()
        if (waitNanos > 0L) {
            val millis = waitNanos / 1_000_000L
            val nanos = (waitNanos % 1_000_000L).toInt()
            try {
                Thread.sleep(millis, nanos)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                throw java.io.InterruptedIOException("Pixiv request throttling was interrupted").apply {
                    initCause(e)
                }
            }
        }
        nextAllowedAtNanos = System.nanoTime() + intervalMs * 1_000_000L
    }
}

/**
 * Mihon keeps its in-app WebView login cookies in Android's CookieManager,
 * shared with the app's OkHttp cookie jar. Reading PHPSESSID here makes the
 * extension's own login gates (bookmarks, following, R-18, artist search)
 * notice a user who already logged in via the built-in browser.
 *
 * `getCookie` only reads the site cookie header. The value is then sent solely
 * to www.pixiv.net by PixivCookieNetworkInterceptor; it is never logged.
 */
internal fun readPixivWebViewSessionId(): String {
    return try {
        val manager = android.webkit.CookieManager.getInstance()
        val candidates = arrayOf(
            "https://www.pixiv.net/",
            "https://pixiv.net/",
        )
        for (url in candidates) {
            val cookieHeader = manager.getCookie(url)
            if (!cookieHeader.isNullOrBlank()) {
                val parsed = parsePixivSessionId(cookieHeader)
                if (parsed.isNotEmpty()) return parsed
            }
        }
        ""
    } catch (_: Throwable) {
        // WebView / CookieManager is unavailable in JVM tests and some stripped
        // builds. The manual PHPSESSID preference still works in that case.
        ""
    }
}
