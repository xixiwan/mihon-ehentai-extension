package eu.kanade.tachiyomi.extension.all.pixivplus

import eu.kanade.tachiyomi.extension.all.pixivplus.PixivConstants.ACCEPT_LANGUAGE
import eu.kanade.tachiyomi.extension.all.pixivplus.PixivConstants.REFERER
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Centralises everything network-policy related:
 *  - browser UA for pixiv.net and the image CDN;
 *  - the final Cookie header is decided by [PixivCookieNetworkInterceptor],
 *    after OkHttp has merged the app's WebView cookie jar;
 *  - image requests always get a pixiv.net Referer, otherwise the CDN returns 403;
 *  - API traffic is throttled globally per source instance.
 */
internal class PixivInterceptor(
    private val prefs: PixivPreferences,
    private val defaultUserAgent: String,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val url = original.url
        val host = url.host.lowercase()
        val isMainSite = host == "www.pixiv.net"
        val isPixiv = host == "pixiv.net" || host.endsWith(".pixiv.net")
        val isPximg = host == "pximg.net" || host.endsWith(".pximg.net")

        val builder = original.newBuilder()

        // A desktop browser UA is safe to use for every host this source talks to
        // (www.pixiv.net, pximg CDN, and the pixiv.me account resolver).
        builder.header("User-Agent", prefs.userAgent.ifBlank { defaultUserAgent })
        if (isPixiv || isPximg) {
            if (original.header("Accept-Language") == null) {
                builder.header("Accept-Language", ACCEPT_LANGUAGE)
            }
        }

        if (isMainSite) {
            if (original.header("Referer") == null) builder.header("Referer", REFERER)
            prefs.rateLimiter.acquire(prefs.requestIntervalMs)
        } else if (isPximg) {
            builder.header("Referer", REFERER)
            builder.removeHeader("Cookie")
        } else if (isPixiv) {
            if (original.header("Referer") == null) builder.header("Referer", REFERER)
            builder.removeHeader("Cookie")
        } else {
            // Third-party hosts (e.g. pixiv.me while resolving an account name)
            // must never receive the pixiv session cookie.
            builder.removeHeader("Cookie")
        }

        return chain.proceed(builder.build())
    }
}

/**
 * Runs as a network interceptor, i.e. after OkHttp's BridgeInterceptor has
 * copied Mihon's WebView cookie jar onto the request. It therefore has the
 * final say:
 *  - www.pixiv.net gets exactly one canonical PHPSESSID: the manual setting
 *    when present, otherwise the one from the in-app WebView login;
 *  - no Pixiv cookie is forwarded to pximg.net or any other pixiv.net host.
 */
internal class PixivCookieNetworkInterceptor(
    private val prefs: PixivPreferences,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val host = original.url.host.lowercase()
        val builder = original.newBuilder()
        when {
            host == "www.pixiv.net" -> {
                val session = prefs.activeSessionId
                if (session.isNotEmpty()) {
                    builder.header("Cookie", "PHPSESSID=$session")
                } else {
                    builder.removeHeader("Cookie")
                }
            }
            host == "pximg.net" || host.endsWith(".pximg.net") ||
                host == "pixiv.net" || host.endsWith(".pixiv.net") -> {
                builder.removeHeader("Cookie")
            }
        }
        return chain.proceed(builder.build())
    }
}
