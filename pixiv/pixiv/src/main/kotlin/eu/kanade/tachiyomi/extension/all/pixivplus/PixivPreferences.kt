package eu.kanade.tachiyomi.extension.all.pixivplus

import android.content.SharedPreferences
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.PreferenceScreen
import androidx.preference.SwitchPreferenceCompat
import android.widget.Toast
import eu.kanade.tachiyomi.extension.all.pixivplus.PixivConstants.DEFAULT_REQUEST_INTERVAL_MS
import eu.kanade.tachiyomi.extension.all.pixivplus.PixivConstants.DEFAULT_USER_AGENT
import eu.kanade.tachiyomi.extension.all.pixivplus.PixivConstants.IMAGE_QUALITY_ORIGINAL
import eu.kanade.tachiyomi.extension.all.pixivplus.PixivConstants.IMAGE_QUALITY_REGULAR
import eu.kanade.tachiyomi.extension.all.pixivplus.PixivConstants.IMAGE_QUALITY_SMALL
import eu.kanade.tachiyomi.extension.all.pixivplus.PixivConstants.IMAGE_QUALITY_THUMB

internal class PixivPreferences(private val preferences: SharedPreferences) {

    val rateLimiter = PixivRateLimiter()

    val sessionId: String
        get() = parsePixivSessionId(preferences.getString(PREF_SESSION, "").orEmpty())

    /** Manual setting first; otherwise the PHPSESSID from the Mihon in-app WebView login. */
    val activeSessionId: String
        get() = sessionId.ifEmpty { readPixivWebViewSessionId() }

    val hasSession: Boolean
        get() = activeSessionId.isNotEmpty()

    val sessionOwnerId: String?
        get() = pixivSessionOwnerId(activeSessionId)

    val userAgent: String
        get() = preferences.getString(PREF_USER_AGENT, "").orEmpty().trim()
            .ifBlank { DEFAULT_USER_AGENT }

    val imageQuality: String
        get() = preferences.getString(PREF_IMAGE_QUALITY, IMAGE_QUALITY_ORIGINAL)
            ?.takeIf { it in IMAGE_QUALITIES }
            ?: IMAGE_QUALITY_ORIGINAL

    val requestIntervalMs: Long
        get() = preferences.getString(PREF_REQUEST_INTERVAL, DEFAULT_REQUEST_INTERVAL_MS.toString())
            ?.toLongOrNull()
            ?.coerceAtLeast(0L)
            ?: DEFAULT_REQUEST_INTERVAL_MS

    val rankingMode: String
        get() = preferences.getString(PREF_RANKING_MODE, RANKING_MODES[0])!!
            .takeIf { it in RANKING_MODES }
            ?: RANKING_MODES[0]

    val rankingContent: String
        get() = preferences.getString(PREF_RANKING_CONTENT, RANKING_CONTENTS[0])!!
            .takeIf { it in RANKING_CONTENTS }
            ?: RANKING_CONTENTS[0]

    val latestType: String
        get() = preferences.getString(PREF_LATEST_TYPE, LATEST_TYPES[0])!!
            .takeIf { it in LATEST_TYPES }
            ?: LATEST_TYPES[0]

    val maxUserWorks: Int
        get() = preferences.getString(PREF_MAX_USER_WORKS, DEFAULT_MAX_USER_WORKS)
            ?.toIntOrNull()
            ?.coerceAtLeast(0)
            ?: DEFAULT_MAX_USER_WORKS.toInt()

    fun setupPreferenceScreen(screen: PreferenceScreen) {
        val context = screen.context

        EditTextPreference(context).apply {
            key = PREF_SESSION
            title = "登录 Cookie / PHPSESSID（可选）"
            summary = "需要收藏、关注、R-18、画师搜索时使用。可粘贴 PHPSESSID 的值或整段 Cookie；也可以直接点下面「从内置浏览器同步登录」。仅保存在本机，仅发送给 www.pixiv.net。"
            dialogTitle = "Pixiv 登录 Cookie（PHPSESSID）"
            setDefaultValue("")
        }.also(screen::addPreference)

        // A SwitchPreference is used as a push-button because the extension
        // compile stubs lack a Context constructor for plain Preference.
        SwitchPreferenceCompat(context).apply {
            key = PREF_SYNC_WEBVIEW_ACTION
            title = "从内置浏览器同步登录（读取 PHPSESSID）"
            summary = "在 Mihon 内置浏览器登录 www.pixiv.net 后点一下：读取内置浏览器的 PHPSESSID 并写入本设置。"
            isChecked = false
            setOnPreferenceClickListener {
                val synced = syncSessionFromWebView()
                isChecked = false
                Toast.makeText(
                    context,
                    if (synced.isNotEmpty()) {
                        "已同步内置浏览器的 pixiv 登录（PHPSESSID 已保存）"
                    } else {
                        "没读到 pixiv 登录 Cookie。请先在 Mihon 内置浏览器登录 www.pixiv.net，再回来点一次。"
                    },
                    Toast.LENGTH_LONG,
                ).show()
                true
            }
        }.also(screen::addPreference)

        EditTextPreference(context).apply {
            key = PREF_USER_AGENT
            title = "自定义 User-Agent（可选）"
            summary = "留空使用内置桌面浏览器 UA。只有遇到 403/风控且确认是 UA 导致时才需要修改。"
            dialogTitle = "User-Agent"
            setDefaultValue("")
        }.also(screen::addPreference)

        ListPreference(context).apply {
            key = PREF_IMAGE_QUALITY
            title = "图片质量"
            entries = arrayOf("原图（推荐）", "标准 · 1200px", "小图 · 540px", "缩略图 · 250px")
            entryValues = arrayOf(
                IMAGE_QUALITY_ORIGINAL,
                IMAGE_QUALITY_REGULAR,
                IMAGE_QUALITY_SMALL,
                IMAGE_QUALITY_THUMB,
            )
            setDefaultValue(IMAGE_QUALITY_ORIGINAL)
            summary = "%s"
        }.also(screen::addPreference)

        ListPreference(context).apply {
            key = PREF_RANKING_MODE
            title = "热门页 · 排行榜类型"
            entries = arrayOf(
                "日榜（默认）",
                "周榜",
                "月榜",
                "新人榜",
                "原创榜",
                "男性向榜",
                "女性向榜",
                "AI 生成作品榜",
                "R-18 日榜（需登录）",
                "R-18 周榜（需登录）",
                "R-18 男性向榜（需登录）",
                "R-18 女性向榜（需登录）",
                "R-18 AI 榜（需登录）",
            )
            entryValues = arrayOf(
                "daily", "weekly", "monthly", "rookie", "original", "male", "female", "daily_ai",
                "daily_r18", "weekly_r18", "male_r18", "female_r18", "daily_r18_ai",
            )
            setDefaultValue("daily")
            summary = "%s"
        }.also(screen::addPreference)

        ListPreference(context).apply {
            key = PREF_RANKING_CONTENT
            title = "热门页 · 作品类型"
            entries = arrayOf("全部", "插画", "漫画", "动图 Ugoira")
            entryValues = arrayOf("all", "illust", "manga", "ugoira")
            setDefaultValue("all")
            summary = "%s"
        }.also(screen::addPreference)

        ListPreference(context).apply {
            key = PREF_LATEST_TYPE
            title = "最新页 · 作品类型"
            entries = arrayOf("全部（三类合并，推荐）", "插画", "漫画", "动图 Ugoira")
            entryValues = arrayOf("all", "illust", "manga", "ugoira")
            setDefaultValue("all")
            summary = "%s"
        }.also(screen::addPreference)

        ListPreference(context).apply {
            key = PREF_MAX_USER_WORKS
            title = "画师主页最多加载作品数"
            entries = arrayOf("100 部", "300 部（默认）", "600 部", "1200 部", "全部（最多 100 页）")
            entryValues = arrayOf("100", "300", "600", "1200", "0")
            setDefaultValue("300")
            summary = "%s"
        }.also(screen::addPreference)

        ListPreference(context).apply {
            key = PREF_REQUEST_INTERVAL
            title = "站点请求间隔"
            entries = arrayOf("关闭", "250 毫秒", "500 毫秒（默认）", "1 秒", "2 秒")
            entryValues = arrayOf("0", "250", "500", "1000", "2000")
            setDefaultValue(DEFAULT_REQUEST_INTERVAL_MS.toString())
            summary = "对 www.pixiv.net 的 API 请求统一节流（所有并发请求共用）；图片 CDN 不受影响。%s"
        }.also(screen::addPreference)
    }

    companion object {
        private const val PREF_SESSION = "pixiv_plus_session"
        private const val PREF_SYNC_WEBVIEW_ACTION = "pixiv_plus_sync_webview_action"
        private const val PREF_USER_AGENT = "pixiv_plus_user_agent"
        private const val PREF_IMAGE_QUALITY = "pixiv_plus_image_quality"
        private const val PREF_REQUEST_INTERVAL = "pixiv_plus_request_interval"
        private const val PREF_RANKING_MODE = "pixiv_plus_ranking_mode"
        private const val PREF_RANKING_CONTENT = "pixiv_plus_ranking_content"
        private const val PREF_LATEST_TYPE = "pixiv_plus_latest_type"
        private const val PREF_MAX_USER_WORKS = "pixiv_plus_max_user_works"
        private const val DEFAULT_MAX_USER_WORKS = "300"
        private const val PREF_ARTIST_CACHE_PREFIX = "pixiv_plus_artist_cache_"

        private val IMAGE_QUALITIES = setOf(
            IMAGE_QUALITY_ORIGINAL,
            IMAGE_QUALITY_REGULAR,
            IMAGE_QUALITY_SMALL,
            IMAGE_QUALITY_THUMB,
        )
        private val RANKING_MODES = arrayOf(
            "daily", "weekly", "monthly", "rookie", "original", "male", "female", "daily_ai",
            "daily_r18", "weekly_r18", "male_r18", "female_r18", "daily_r18_ai",
        )
        private val RANKING_CONTENTS = arrayOf("all", "illust", "manga", "ugoira")
        private val LATEST_TYPES = arrayOf("all", "illust", "manga", "ugoira")
    }

    fun readArtistWorksCache(userId: String): String? =
        preferences.getString("$PREF_ARTIST_CACHE_PREFIX$userId", null)

    fun writeArtistWorksCache(userId: String, json: String) {
        preferences.edit().putString("$PREF_ARTIST_CACHE_PREFIX$userId", json).apply()
    }

    /**
     * Copies the PHPSESSID currently held by Android's WebView CookieManager
     * into the manual preference. Returns the value on success, "" on failure.
     */
    fun syncSessionFromWebView(): String {
        val fromWebView = readPixivWebViewSessionId()
        if (fromWebView.isNotEmpty()) {
            preferences.edit().putString(PREF_SESSION, "PHPSESSID=$fromWebView").apply()
        }
        return fromWebView
    }
}
