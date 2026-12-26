package eu.kanade.tachiyomi.extension.all.pixivplus

internal enum class BrowseMode(val label: String) {
    SEARCH("搜索作品"),
    RANKING("排行榜"),
    LATEST("最新投稿"),
    USER("画师作品（昵称、链接、UID 或 @账号）"),
    BOOKMARKS("用户收藏（需登录）"),
    FOLLOWING("关注动态（需登录）"),
    DISCOVERY("发现推荐"),
    SERIES("合集系列（填链接或 ID）"),
    USER_SEARCH("搜索画师（昵称、链接、UID 或 @账号，需登录）"),
    RELATED("相关推荐（填作品链接或 ID）"),
    ARTIST_BOOK("画师全集（独立总集条目）"),
}

internal enum class ContentType(val label: String) {
    ALL("全部"),
    ILLUST("插画"),
    MANGA("漫画"),
    UGOIRA("动图 Ugoira"),
    ILLUST_AND_UGOIRA("插画 + 动图"),
    ;

    fun matches(kind: Int): Boolean = when (this) {
        ALL -> true
        ILLUST -> kind == 0
        MANGA -> kind == 1
        UGOIRA -> kind == 2
        ILLUST_AND_UGOIRA -> kind == 0 || kind == 2
    }

    fun rankingContent(): String = when (this) {
        ALL -> "all"
        ILLUST -> "illust"
        MANGA -> "manga"
        UGOIRA -> "ugoira"
        ILLUST_AND_UGOIRA -> "all"
    }

    fun latestTypes(): List<String> = when (this) {
        ALL -> listOf("illust", "manga", "ugoira")
        ILLUST -> listOf("illust")
        MANGA -> listOf("manga")
        UGOIRA -> listOf("ugoira")
        ILLUST_AND_UGOIRA -> listOf("illust", "ugoira")
    }
}

internal enum class MatchMode(val label: String, val value: String) {
    EXACT_TAG("完整标签（精确）", "s_tag_full"),
    PARTIAL_TAG("标签（部分匹配）", "s_tag"),
    TITLE_CAPTION("标题与说明", "s_tc"),
    TAG_TITLE_CAPTION("标签 + 标题 + 说明", "s_tag_tc"),
    ;

    val isTagBased: Boolean get() = this == EXACT_TAG || this == PARTIAL_TAG
}

internal enum class SortOrder(val label: String, val value: String) {
    NEWEST("最新优先", "date_d"),
    OLDEST("最早优先", "date"),
    POPULAR("热门优先（Premium）", "popular_d"),
    POPULAR_MALE("男性热门（Premium）", "popular_male_d"),
    POPULAR_FEMALE("女性热门（Premium）", "popular_female_d"),
}

internal enum class RatingFilter(val label: String, val apiMode: String) {
    ALL("跟随站点 / 全部", "all"),
    SAFE("仅全年龄", "safe"),
    R18("R-18 / R-18G", "r18"),
    R18_ONLY("仅 R-18", "r18"),
    R18G_ONLY("仅 R-18G", "r18"),
    ;

    val requiresLogin: Boolean get() = apiMode == "r18"

    fun matches(xRestrict: Int): Boolean = when (this) {
        ALL -> true
        SAFE -> xRestrict == 0
        R18 -> xRestrict >= 1
        R18_ONLY -> xRestrict == 1
        R18G_ONLY -> xRestrict == 2
    }
}

internal enum class AiFilter(val label: String) {
    ALL("不限"),
    EXCLUDE_GENERATED("排除 AI 生成（服务端 + 本地）"),
    NON_AI_ONLY("仅非 AI（本地）"),
    AI_ONLY("仅 AI 生成（本地）"),
}

internal enum class WorkLangFilter(val label: String, val value: String?) {
    ANY("不限", null),
    JA("日本語 (ja)", "ja"),
    EN("English (en)", "en"),
    ZH_CN("简体中文 (zh-cn)", "zh-cn"),
    ZH_TW("繁體中文 (zh-tw)", "zh-tw"),
    KO("한국어 (ko)", "ko"),
}

internal enum class DateRangeFilter(val label: String) {
    ANY("不限"),
    LAST_3_DAYS("近 3 天"),
    LAST_7_DAYS("近 7 天"),
    LAST_30_DAYS("近 30 天"),
    LAST_90_DAYS("近 90 天"),
    THIS_YEAR("今年"),
    LAST_YEAR("去年"),
    CUSTOM("自定义起止日期（JST）"),
}

internal enum class AspectFilter(val label: String, val ratio: String?) {
    ANY("不限", null),
    PORTRAIT("竖图（高 > 宽）", "-0.5"),
    SQUARE("方图（约 1:1）", "0"),
    LANDSCAPE("横图（宽 > 高）", "0.5"),
}

internal enum class RankingModeFilter(val label: String, val value: String) {
    DAILY("日榜", "daily"),
    WEEKLY("周榜（周一至周日）", "weekly"),
    MONTHLY("月榜", "monthly"),
    ROOKIE("新人榜", "rookie"),
    ORIGINAL("原创榜", "original"),
    MALE("男性向榜", "male"),
    FEMALE("女性向榜", "female"),
    DAILY_AI("AI 生成作品日榜", "daily_ai"),
    DAILY_R18("R-18 日榜（需登录）", "daily_r18"),
    WEEKLY_R18("R-18 周榜（需登录）", "weekly_r18"),
    MALE_R18("R-18 男性向榜（需登录）", "male_r18"),
    FEMALE_R18("R-18 女性向榜（需登录）", "female_r18"),
    DAILY_R18_AI("R-18 AI 生成作品日榜（需登录）", "daily_r18_ai"),
    ;

    val requiresLogin: Boolean get() = value.contains("r18")
}

internal enum class BookmarkOrderFilter(val label: String, val value: String) {
    NEWEST("最新收藏", "desc"),
    OLDEST("最早收藏（Premium）", "asc"),
}

internal enum class BookmarkRestFilter(val label: String, val value: String) {
    PUBLIC("公开收藏", "show"),
    PRIVATE("私密收藏（仅自己）", "hide"),
}
