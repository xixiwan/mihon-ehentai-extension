package eu.kanade.tachiyomi.extension.all.pixivplus

import eu.kanade.tachiyomi.extension.all.pixivplus.PixivConstants.BASE_URL
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

internal data class ArtworkFilter(
    val contentType: ContentType = ContentType.ALL,
    val rating: RatingFilter = RatingFilter.ALL,
    val ai: AiFilter = AiFilter.ALL,
    val includeTags: List<String> = emptyList(),
    val excludeTags: List<String> = emptyList(),
    val authorInclude: List<String> = emptyList(),
    val authorExclude: List<String> = emptyList(),
    val authorId: String? = null,
    val minPages: Int? = null,
    val maxPages: Int? = null,
) {
    fun matches(artwork: PixivArtwork): Boolean {
        if (!contentType.matches(artwork.kind)) return false
        if (!rating.matches(artwork.xRestrict)) return false
        when (ai) {
            AiFilter.ALL -> Unit
            AiFilter.EXCLUDE_GENERATED -> if (artwork.aiType == 2) return false
            AiFilter.NON_AI_ONLY -> if (artwork.aiType != 1) return false
            AiFilter.AI_ONLY -> if (artwork.aiType != 2) return false
        }
        if (includeTags.isNotEmpty() && !includeTags.all { wanted -> artwork.tags.any { it.equals(wanted, true) } }) {
            return false
        }
        if (excludeTags.any { banned -> artwork.tags.any { it.equals(banned, true) } }) return false
        if (authorId != null && artwork.authorId != authorId) return false

        if (authorInclude.isNotEmpty()) {
            val name = artwork.authorName.orEmpty()
            val account = artwork.authorAccount.orEmpty()
            if (authorInclude.none { token -> name.contains(token, true) || account.contains(token, true) }) {
                return false
            }
        }
        if (authorExclude.any { token ->
                artwork.authorName.orEmpty().contains(token, true) ||
                    artwork.authorAccount.orEmpty().contains(token, true)
            }
        ) {
            return false
        }
        if (minPages != null && artwork.pageCount < minPages) return false
        if (maxPages != null && artwork.pageCount > maxPages) return false
        return true
    }
}

internal data class SearchSpec(
    val word: String,
    val contentType: ContentType,
    val matchMode: MatchMode,
    val sortOrder: SortOrder,
    val rating: RatingFilter,
    val ai: AiFilter,
    val dateStart: String?,
    val dateEnd: String?,
    val widthMin: Int?,
    val widthMax: Int?,
    val heightMin: Int?,
    val heightMax: Int?,
    val aspect: AspectFilter,
    val tool: String?,
    val workLang: String?,
    val minBookmarks: Int?,
    val maxBookmarks: Int?,
    val onlyOriginal: Boolean,
    val filter: ArtworkFilter,
) {
    val bodyKey: String
        get() = when (contentType) {
            ContentType.ALL -> "illustManga"
            ContentType.MANGA -> "manga"
            else -> "illust"
        }

    val searchPath: String
        get() = when (contentType) {
            ContentType.ALL -> "artworks"
            ContentType.MANGA -> "manga"
            else -> "illustrations"
        }

    fun matches(artwork: PixivArtwork): Boolean =
        filter.matches(artwork) && (!onlyOriginal || artwork.isOriginal == true)

    fun buildUrl(page: Int, baseUrl: String = BASE_URL): HttpUrl {
        require(page >= 1) { "页码必须从 1 开始" }
        val builder = baseUrl.toHttpUrl().newBuilder()
            .addPathSegment("ajax")
            .addPathSegment("search")
            .addPathSegment(searchPath)
            .addPathSegment(word)
            .addQueryParameter("word", word)
            .addQueryParameter("s_mode", matchMode.value)
            .addQueryParameter("order", sortOrder.value)
            .addQueryParameter("mode", rating.apiMode)
            .addQueryParameter("p", page.toString())
            .addQueryParameter("lang", "zh")

        when (contentType) {
            ContentType.ALL -> builder.addQueryParameter("type", "all")
            ContentType.ILLUST -> builder.addQueryParameter("type", "illust")
            ContentType.UGOIRA -> builder.addQueryParameter("type", "ugoira")
            ContentType.ILLUST_AND_UGOIRA -> builder.addQueryParameter("type", "illust_and_ugoira")
            ContentType.MANGA -> Unit
        }

        if (ai == AiFilter.EXCLUDE_GENERATED) {
            builder.addQueryParameter("ai_type", "1")
        }
        dateStart?.let { builder.addQueryParameter("scd", it) }
        dateEnd?.let { builder.addQueryParameter("ecd", it) }
        widthMin?.let { builder.addQueryParameter("wlt", it.toString()) }
        widthMax?.let { builder.addQueryParameter("wgt", it.toString()) }
        heightMin?.let { builder.addQueryParameter("hlt", it.toString()) }
        heightMax?.let { builder.addQueryParameter("hgt", it.toString()) }
        aspect.ratio?.let { builder.addQueryParameter("ratio", it) }
        tool?.let { builder.addQueryParameter("tool", it) }
        if (contentType == ContentType.MANGA) {
            workLang?.let { builder.addQueryParameter("work_lang", it) }
        }
        minBookmarks?.let { builder.addQueryParameter("blt", it.toString()) }
        maxBookmarks?.let { builder.addQueryParameter("bgt", it.toString()) }
        return builder.build()
    }
}

private val TOKEN_SPLIT = Regex("""\s+""")

internal fun splitFilterTokens(raw: String): List<String> =
    raw.trim().split(TOKEN_SPLIT).map { it.trim() }.filter { it.isNotEmpty() }

private fun parseOptionalInt(raw: String, label: String, min: Int = 1): Int? {
    val text = raw.trim()
    if (text.isEmpty()) return null
    val value = text.toIntOrNull() ?: throw IllegalArgumentException("「$label」必须是整数，当前值：$text")
    if (value < min) throw IllegalArgumentException("「$label」不能小于 $min，当前值：$value")
    return value
}

private fun validateRange(min: Int?, max: Int?, label: String) {
    if (min != null && max != null && min > max) {
        throw IllegalArgumentException("「$label」的最小值（$min）不能大于最大值（$max）。")
    }
}

private fun validateDateRange(start: String?, end: String?, label: String) {
    if (start != null && end != null && start > end) {
        throw IllegalArgumentException("「$label」的起始日期（$start）不能晚于结束日期（$end）。")
    }
}

private val JST: TimeZone = TimeZone.getTimeZone("Asia/Tokyo")
private val DATE_ONLY = Regex("""^\d{4}-\d{2}-\d{2}$""")

private fun parseDateStrict(raw: String, label: String): String? {
    val value = raw.trim()
    if (value.isEmpty()) return null
    if (!DATE_ONLY.matches(value)) {
        throw IllegalArgumentException("「$label」请使用 YYYY-MM-DD 格式，例如 2026-01-31；当前值：$value")
    }
    val format = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    format.timeZone = JST
    format.isLenient = false
    val parsed = try {
        format.parse(value)
    } catch (_: Exception) {
        null
    }
    if (parsed == null || format.format(parsed) != value) {
        throw IllegalArgumentException("「$label」不是有效日期：$value")
    }
    return value
}

private fun formatDate(calendar: Calendar): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = JST }.format(calendar.time)

internal fun resolveDateRange(
    option: DateRangeFilter,
    fromText: String,
    toText: String,
    nowMs: Long = System.currentTimeMillis(),
): Pair<String?, String?> {
    val calendar = Calendar.getInstance(JST, Locale.US).apply { timeInMillis = nowMs }
    fun daysAgo(days: Int): String = (calendar.clone() as Calendar).apply {
        add(Calendar.DAY_OF_YEAR, -days)
    }.let(::formatDate)

    return when (option) {
        DateRangeFilter.ANY -> null to null
        DateRangeFilter.LAST_3_DAYS -> daysAgo(2) to formatDate(calendar)
        DateRangeFilter.LAST_7_DAYS -> daysAgo(6) to formatDate(calendar)
        DateRangeFilter.LAST_30_DAYS -> daysAgo(29) to formatDate(calendar)
        DateRangeFilter.LAST_90_DAYS -> daysAgo(89) to formatDate(calendar)
        DateRangeFilter.THIS_YEAR -> {
            val start = (calendar.clone() as Calendar).apply {
                set(Calendar.MONTH, Calendar.JANUARY)
                set(Calendar.DAY_OF_MONTH, 1)
            }
            formatDate(start) to formatDate(calendar)
        }
        DateRangeFilter.LAST_YEAR -> {
            val year = calendar.get(Calendar.YEAR) - 1
            val start = (calendar.clone() as Calendar).apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, Calendar.JANUARY)
                set(Calendar.DAY_OF_MONTH, 1)
            }
            val end = (calendar.clone() as Calendar).apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, Calendar.DECEMBER)
                set(Calendar.DAY_OF_MONTH, 31)
            }
            formatDate(start) to formatDate(end)
        }
        DateRangeFilter.CUSTOM -> {
            val start = parseDateStrict(fromText, "自定义起始日期")
            val end = parseDateStrict(toText, "自定义结束日期")
            validateDateRange(start, end, "自定义日期")
            start to end
        }
    }
}

internal fun buildSearchSpec(
    query: String,
    contentType: ContentType,
    matchMode: MatchMode,
    sortOrder: SortOrder,
    rating: RatingFilter,
    ai: AiFilter,
    workLang: WorkLangFilter,
    tool: String,
    includeTags: String,
    excludeTags: String,
    authorInclude: String,
    authorExclude: String,
    authorId: String,
    dateRange: DateRangeFilter,
    dateFrom: String,
    dateTo: String,
    widthMin: String,
    widthMax: String,
    heightMin: String,
    heightMax: String,
    minPages: String,
    maxPages: String,
    minBookmarks: String,
    maxBookmarks: String,
    aspect: AspectFilter,
    onlyOriginal: Boolean,
    nowMs: Long = System.currentTimeMillis(),
): SearchSpec {
    val include = splitFilterTokens(includeTags)
    val exclude = splitFilterTokens(excludeTags)
    val wordParts = ArrayList<String>()
    val rawQuery = query.trim()
    if (rawQuery.isNotEmpty()) wordParts.add(rawQuery)
    if (include.isNotEmpty() && (rawQuery.isEmpty() || matchMode.isTagBased)) {
        wordParts.addAll(include)
    }
    if (matchMode.isTagBased) {
        for (token in exclude) wordParts.add("-$token")
    }
    val word = wordParts.joinToString(" ").trim()
    if (word.isEmpty()) {
        throw IllegalArgumentException(
            "请输入搜索关键词或「必须包含的标签」。如果要直接看热门作品，请清空搜索条件，或选择「排行榜 / 最新投稿」浏览方式。",
        )
    }

    val minW = parseOptionalInt(widthMin, "最小宽度")
    val maxW = parseOptionalInt(widthMax, "最大宽度")
    validateRange(minW, maxW, "宽度")
    val minH = parseOptionalInt(heightMin, "最小高度")
    val maxH = parseOptionalInt(heightMax, "最大高度")
    validateRange(minH, maxH, "高度")
    val minP = parseOptionalInt(minPages, "最少页数")
    val maxP = parseOptionalInt(maxPages, "最多页数")
    validateRange(minP, maxP, "页数")
    val minB = parseOptionalInt(minBookmarks, "最少收藏数", min = 0)
    val maxB = parseOptionalInt(maxBookmarks, "最多收藏数", min = 0)
    validateRange(minB, maxB, "收藏数")

    val authorIdClean = authorId.trim()
    if (authorIdClean.isNotEmpty() && !Regex("""^\d+$""").matches(authorIdClean)) {
        throw IllegalArgumentException("「限定作者 ID」必须是纯数字（pixiv 用户 UID）。当前值：$authorIdClean")
    }
    val (dateStart, dateEnd) = resolveDateRange(dateRange, dateFrom, dateTo, nowMs)

    val localFilter = buildLocalArtworkFilter(
        contentType = contentType,
        rating = rating,
        ai = ai,
        includeTags = includeTags,
        excludeTags = excludeTags,
        authorInclude = authorInclude,
        authorExclude = authorExclude,
        authorId = authorIdClean,
        minPages = minPages,
        maxPages = maxPages,
    )

    return SearchSpec(
        word = word,
        contentType = contentType,
        matchMode = matchMode,
        sortOrder = sortOrder,
        rating = rating,
        ai = ai,
        dateStart = dateStart,
        dateEnd = dateEnd,
        widthMin = minW,
        widthMax = maxW,
        heightMin = minH,
        heightMax = maxH,
        aspect = aspect,
        tool = tool.trim().ifEmpty { null },
        workLang = workLang.value,
        minBookmarks = minB,
        maxBookmarks = maxB,
        onlyOriginal = onlyOriginal,
        filter = localFilter,
    )
}

/** Builds only the conditions that can be evaluated after a listing row arrives. */
internal fun buildLocalArtworkFilter(
    contentType: ContentType,
    rating: RatingFilter,
    ai: AiFilter,
    includeTags: String,
    excludeTags: String,
    authorInclude: String,
    authorExclude: String,
    authorId: String,
    minPages: String,
    maxPages: String,
): ArtworkFilter {
    val minP = parseOptionalInt(minPages, "最少页数")
    val maxP = parseOptionalInt(maxPages, "最多页数")
    validateRange(minP, maxP, "页数")
    val authorIdClean = authorId.trim()
    if (authorIdClean.isNotEmpty() && !Regex("""^\d+$""").matches(authorIdClean)) {
        throw IllegalArgumentException("「限定作者 ID」必须是纯数字（pixiv 用户 UID）。当前值：$authorIdClean")
    }
    return ArtworkFilter(
        contentType = contentType,
        rating = rating,
        ai = ai,
        includeTags = splitFilterTokens(includeTags),
        excludeTags = splitFilterTokens(excludeTags),
        authorInclude = splitFilterTokens(authorInclude),
        authorExclude = splitFilterTokens(authorExclude),
        authorId = authorIdClean.ifEmpty { null },
        minPages = minP,
        maxPages = maxP,
    )
}

/** Accepts YYYYMMDD, or a date string already in that format. */
internal fun normalizeRankingDate(raw: String): String? {
    val value = raw.trim()
    if (value.isEmpty()) return null
    if (!Regex("""^\d{8}$""").matches(value)) {
        throw IllegalArgumentException("「排行榜日期」必须是 YYYYMMDD 的 8 位数字，例如 20260131；当前值：$value")
    }
    val format = SimpleDateFormat("yyyyMMdd", Locale.US)
    format.timeZone = JST
    format.isLenient = false
    val parsed = try {
        format.parse(value)
    } catch (_: Exception) {
        null
    }
    if (parsed == null || format.format(parsed) != value) {
        throw IllegalArgumentException("「排行榜日期」不是有效日期：$value")
    }
    return value
}
