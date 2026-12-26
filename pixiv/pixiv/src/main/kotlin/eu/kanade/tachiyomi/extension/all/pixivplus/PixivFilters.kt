package eu.kanade.tachiyomi.extension.all.pixivplus

import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList

private class SelectFilter(name: String, entries: Array<String>, state: Int = 0) :
    Filter.Select<String>(name, entries, state)

private class TextFilter(name: String, state: String = "") : Filter.Text(name, state)

private class CheckFilter(name: String, state: Boolean = false) : Filter.CheckBox(name, state)

/**
 * The filter sheet. Keep the number/order of filters stable: the host app
 * persists filter states against their indices.
 */
internal class PixivFilters : MutableList<Filter<*>> by mutableListOf() {

    private val browseModeFilter = SelectFilter(
        "浏览方式",
        BrowseMode.entries.map { it.label }.toTypedArray(),
    )
    private val userTargetFilter = TextFilter("用户目标（ID / @账号 / 主页链接）")
    private val seriesTargetFilter = TextFilter("合集目标（系列 ID / 链接）")
    private val artworkTargetFilter = TextFilter("作品目标（作品 ID / 链接，用于相关推荐）")

    private val contentTypeFilter = SelectFilter(
        "作品类型",
        ContentType.entries.map { it.label }.toTypedArray(),
    )
    private val matchModeFilter = SelectFilter(
        "关键词匹配",
        MatchMode.entries.map { it.label }.toTypedArray(),
    )
    private val sortOrderFilter = SelectFilter(
        "排序（仅搜索；热门类需 Premium）",
        SortOrder.entries.map { it.label }.toTypedArray(),
    )
    private val ratingFilter = SelectFilter(
        "内容分级（除排行榜外）",
        RatingFilter.entries.map { it.label }.toTypedArray(),
    )
    private val aiFilter = SelectFilter(
        "AI 作品",
        AiFilter.entries.map { it.label }.toTypedArray(),
    )
    private val workLangFilter = SelectFilter(
        "漫画语言（仅漫画搜索）",
        WorkLangFilter.entries.map { it.label }.toTypedArray(),
    )
    private val toolFilter = TextFilter("制作工具（仅搜索，如 Photoshop / SAI）")

    private val includeTagsFilter = TextFilter("必须包含标签（空格分隔，全部匹配）")
    private val excludeTagsFilter = TextFilter("排除标签（空格分隔）")
    private val authorIncludeFilter = TextFilter("包含作者（空格分隔，任一匹配）")
    private val authorExcludeFilter = TextFilter("排除作者（空格分隔）")
    private val authorIdFilter = TextFilter("限定作者 UID（可空）")

    private val dateRangeFilter = SelectFilter(
        "发布时间（仅搜索）",
        DateRangeFilter.entries.map { it.label }.toTypedArray(),
    )
    private val dateFromFilter = TextFilter("自定义起始日期 YYYY-MM-DD")
    private val dateToFilter = TextFilter("自定义结束日期 YYYY-MM-DD")
    private val widthMinFilter = TextFilter("最小宽度 px（仅搜索）")
    private val widthMaxFilter = TextFilter("最大宽度 px（仅搜索）")
    private val heightMinFilter = TextFilter("最小高度 px（仅搜索）")
    private val heightMaxFilter = TextFilter("最大高度 px（仅搜索）")
    private val aspectFilter = SelectFilter(
        "画幅（仅搜索）",
        AspectFilter.entries.map { it.label }.toTypedArray(),
    )
    private val minPagesFilter = TextFilter("最少页数")
    private val maxPagesFilter = TextFilter("最多页数")
    private val minBookmarksFilter = TextFilter("最少收藏数（Premium 专属服务端筛选）")
    private val maxBookmarksFilter = TextFilter("最多收藏数（Premium 专属服务端筛选）")
    private val onlyOriginalFilter = CheckFilter("仅原创作品（仅搜索）")

    private val rankingModeFilter = SelectFilter(
        "排行榜类型",
        RankingModeFilter.entries.map { it.label }.toTypedArray(),
    )
    private val rankingDateFilter = TextFilter("排行榜日期 YYYYMMDD（可空＝最新）")
    private val bookmarkOrderFilter = SelectFilter(
        "收藏排序",
        BookmarkOrderFilter.entries.map { it.label }.toTypedArray(),
    )
    private val bookmarkRestFilter = SelectFilter(
        "收藏类型",
        BookmarkRestFilter.entries.map { it.label }.toTypedArray(),
    )

    init {
        add(Filter.Header("Pixiv+ · 搜索、排行、画师、收藏、合集、发现，一处浏览 pixiv（含 R-18，扩展为 MIXED 内容）"))
        add(
            Filter.Header(
                "搜索框可直接粘贴 pixiv.net 链接，或输入快捷指令：aid:作品ID、user:用户ID或@账号、series:合集ID。" +
                    "画师主页链接、收藏页链接也可识别。画师全集可用 artistbook:用户ID/@账号 或筛选里的「画师全集」方式。",
            ),
        )
        add(browseModeFilter)

        add(Filter.Header("▼ 目标（只作用于对应的浏览方式）"))
        add(userTargetFilter)
        add(seriesTargetFilter)
        add(artworkTargetFilter)

        add(Filter.Separator())
        add(Filter.Header("▼ 搜索设置（主要作用于「搜索作品」）"))
        add(contentTypeFilter)
        add(matchModeFilter)
        add(sortOrderFilter)
        add(ratingFilter)
        add(aiFilter)
        add(workLangFilter)
        add(toolFilter)

        add(Filter.Separator())
        add(Filter.Header("▼ 本地精确筛选（标签 / 作者 / 分级 / AI / 页数；除排行榜外的作品列表均会再过滤）"))
        add(includeTagsFilter)
        add(excludeTagsFilter)
        add(authorIncludeFilter)
        add(authorExcludeFilter)
        add(authorIdFilter)
        add(minPagesFilter)
        add(maxPagesFilter)

        add(Filter.Separator())
        add(Filter.Header("▼ 日期、尺寸与收藏数（仅「搜索作品」提交给站点）"))
        add(dateRangeFilter)
        add(dateFromFilter)
        add(dateToFilter)
        add(widthMinFilter)
        add(widthMaxFilter)
        add(heightMinFilter)
        add(heightMaxFilter)
        add(aspectFilter)
        add(minBookmarksFilter)
        add(maxBookmarksFilter)
        add(onlyOriginalFilter)

        add(Filter.Separator())
        add(Filter.Header("▼ 排行榜 / 最新投稿 / 收藏 / 发现 专属选项"))
        add(rankingModeFilter)
        add(rankingDateFilter)
        add(bookmarkOrderFilter)
        add(bookmarkRestFilter)
        add(
            Filter.Header(
                "提示：排行榜的 R-18 请在「排行榜类型」中选（排行榜不使用本地筛选）。" +
                    "其他模式：日期/尺寸/工具/语言/收藏数/仅原创只作用于搜索；收藏把搜索词当收藏标签；" +
                    "收藏、关注、R-18 与画师搜索需要登录。",
            ),
        )
    }

    val browseMode: BrowseMode get() = BrowseMode.entries[browseModeFilter.state]
    val userTarget: String get() = userTargetFilter.state.trim()
    val seriesTarget: String get() = seriesTargetFilter.state.trim()
    val artworkTarget: String get() = artworkTargetFilter.state.trim()

    val contentType: ContentType get() = ContentType.entries[contentTypeFilter.state]
    val matchMode: MatchMode get() = MatchMode.entries[matchModeFilter.state]
    val sortOrder: SortOrder get() = SortOrder.entries[sortOrderFilter.state]
    val rating: RatingFilter get() = RatingFilter.entries[ratingFilter.state]
    val ai: AiFilter get() = AiFilter.entries[aiFilter.state]
    val workLang: WorkLangFilter get() = WorkLangFilter.entries[workLangFilter.state]
    val tool: String get() = toolFilter.state

    val includeTags: String get() = includeTagsFilter.state
    val excludeTags: String get() = excludeTagsFilter.state
    val authorInclude: String get() = authorIncludeFilter.state
    val authorExclude: String get() = authorExcludeFilter.state
    val authorId: String get() = authorIdFilter.state

    val dateRange: DateRangeFilter get() = DateRangeFilter.entries[dateRangeFilter.state]
    val dateFrom: String get() = dateFromFilter.state
    val dateTo: String get() = dateToFilter.state
    val widthMin: String get() = widthMinFilter.state
    val widthMax: String get() = widthMaxFilter.state
    val heightMin: String get() = heightMinFilter.state
    val heightMax: String get() = heightMaxFilter.state
    val aspect: AspectFilter get() = AspectFilter.entries[aspectFilter.state]
    val minPages: String get() = minPagesFilter.state
    val maxPages: String get() = maxPagesFilter.state
    val minBookmarks: String get() = minBookmarksFilter.state
    val maxBookmarks: String get() = maxBookmarksFilter.state
    val onlyOriginal: Boolean get() = onlyOriginalFilter.state

    val rankingMode: RankingModeFilter get() = RankingModeFilter.entries[rankingModeFilter.state]
    val rankingDate: String get() = rankingDateFilter.state
    val bookmarkOrder: BookmarkOrderFilter get() = BookmarkOrderFilter.entries[bookmarkOrderFilter.state]
    val bookmarkRest: BookmarkRestFilter get() = BookmarkRestFilter.entries[bookmarkRestFilter.state]

    fun toSearchSpec(query: String, nowMs: Long = System.currentTimeMillis()): SearchSpec =
        buildSearchSpec(
            query = query,
            contentType = contentType,
            matchMode = matchMode,
            sortOrder = sortOrder,
            rating = rating,
            ai = ai,
            workLang = workLang,
            tool = tool,
            includeTags = includeTags,
            excludeTags = excludeTags,
            authorInclude = authorInclude,
            authorExclude = authorExclude,
            authorId = authorId,
            dateRange = dateRange,
            dateFrom = dateFrom,
            dateTo = dateTo,
            widthMin = widthMin,
            widthMax = widthMax,
            heightMin = heightMin,
            heightMax = heightMax,
            minPages = minPages,
            maxPages = maxPages,
            minBookmarks = minBookmarks,
            maxBookmarks = maxBookmarks,
            aspect = aspect,
            onlyOriginal = onlyOriginal,
            nowMs = nowMs,
        )

    /** True when opening search with a blank query should simply show the source's popular listing. */
    fun isDefaultSearch(): Boolean =
        contentType == ContentType.ALL &&
            matchMode == MatchMode.EXACT_TAG &&
            sortOrder == SortOrder.NEWEST &&
            rating == RatingFilter.ALL &&
            ai == AiFilter.ALL &&
            workLang == WorkLangFilter.ANY &&
            tool.isBlank() &&
            includeTags.isBlank() &&
            excludeTags.isBlank() &&
            authorInclude.isBlank() &&
            authorExclude.isBlank() &&
            authorId.isBlank() &&
            dateRange == DateRangeFilter.ANY &&
            dateFrom.isBlank() &&
            dateTo.isBlank() &&
            widthMin.isBlank() &&
            widthMax.isBlank() &&
            heightMin.isBlank() &&
            heightMax.isBlank() &&
            aspect == AspectFilter.ANY &&
            minPages.isBlank() &&
            maxPages.isBlank() &&
            minBookmarks.isBlank() &&
            maxBookmarks.isBlank() &&
            !onlyOriginal
}

internal fun pixivFilterList(): FilterList = FilterList(PixivFilters())

/** Returns a typed filters object regardless of how the host round-tripped the list. */
internal fun FilterList.asPixivFilters(): PixivFilters =
    this.list as? PixivFilters ?: PixivFilters()
