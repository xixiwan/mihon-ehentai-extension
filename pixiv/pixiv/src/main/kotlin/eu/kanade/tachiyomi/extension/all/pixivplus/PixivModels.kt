package eu.kanade.tachiyomi.extension.all.pixivplus

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jsoup.Jsoup

internal data class PixivSeriesNav(
    val id: String,
    val title: String,
    val order: Int = 0,
    val userId: String? = null,
)

internal data class PixivArtwork(
    val id: String,
    val title: String,
    val kind: Int = 0, // 0 = illustration, 1 = manga, 2 = ugoira
    val xRestrict: Int = 0, // 0 = all-ages, 1 = R-18, 2 = R-18G
    val thumbnailUrl: String? = null,
    val authorId: String? = null,
    val authorName: String? = null,
    val authorAccount: String? = null,
    val tags: List<String> = emptyList(),
    val tagTranslations: Map<String, String> = emptyMap(),
    val pageCount: Int = 1,
    val width: Int = 0,
    val height: Int = 0,
    val uploadTimeMs: Long = 0L,
    val aiType: Int = 0,
    val isOriginal: Boolean? = null,
    val descriptionHtml: String? = null,
    val bookmarkCount: Int = 0,
    val likeCount: Int = 0,
    val viewCount: Int = 0,
    val commentCount: Int = 0,
    val series: PixivSeriesNav? = null,
) {
    fun displayTitle(): String = title.trim().ifEmpty { "无题 #$id" }

    fun kindLabel(): String = when (kind) {
        1 -> "漫画"
        2 -> "动图 Ugoira"
        else -> "插画"
    }

    fun ratingLabel(): String = when (xRestrict) {
        1 -> "R-18"
        2 -> "R-18G"
        else -> "全年龄"
    }

    fun aiLabel(): String = when (aiType) {
        1 -> "非 AI"
        2 -> "AI 生成"
        else -> "未知"
    }
}

internal data class PixivUser(
    val id: String,
    val name: String,
    val account: String? = null,
    val avatar: String? = null,
    val avatarBig: String? = null,
    val commentHtml: String? = null,
    val following: Int = 0,
    val mypixiv: Int = 0,
    val webpage: String? = null,
    val region: String? = null,
    val birthday: String? = null,
    val gender: String? = null,
    val premium: Boolean = false,
    val official: Boolean = false,
)

internal data class PixivSeriesInfo(
    val id: String,
    val title: String,
    val caption: String? = null,
    val coverUrl: String? = null,
    val userId: String? = null,
    val workCount: Int = 0,
    val firstWorkId: String? = null,
)

internal data class PixivSeriesWork(
    val artwork: PixivArtwork,
    val order: Int,
)

internal data class PixivPageUrls(
    val thumbMini: String? = null,
    val small: String? = null,
    val regular: String? = null,
    val original: String? = null,
) {
    fun pick(quality: String): String? = when (quality) {
        PixivConstants.IMAGE_QUALITY_REGULAR ->
            regular ?: original ?: small ?: thumbMini
        PixivConstants.IMAGE_QUALITY_SMALL ->
            small ?: regular ?: original ?: thumbMini
        PixivConstants.IMAGE_QUALITY_THUMB ->
            thumbMini ?: small ?: regular ?: original
        else ->
            original ?: regular ?: small ?: thumbMini
    }
}

internal data class PixivUgoiraMeta(
    val frameCount: Int,
    val totalDurationMs: Long,
    val mimeType: String? = null,
)

internal fun parseArtwork(obj: JsonObject): PixivArtwork? {
    if (obj.bool("isAdContainer") == true || obj.int("is_ad_container") == 1) return null
    val id = obj.str("id") ?: obj.str("illustId") ?: obj.str("illust_id") ?: return null
    if (id.isBlank() || id == "0") return null

    val authorDetails = obj.obj("author_details")
    val user = obj.obj("user")
    val urls = obj.obj("urls")
    val (tags, translations) = parseArtworkTags(obj["tags"])
    val touchTimestamp = obj.long("upload_timestamp") ?: obj.long("illust_upload_timestamp")
    val uploadTimeMs = obj.long("uploadTimestamp")?.let { it * 1000L }
        ?: touchTimestamp?.let { it * 1000L }
        ?: parsePixivDateToMillis(
            obj.str("uploadDate") ?: obj.str("createDate") ?: obj.str("create_date")
                ?: obj.str("upload_date") ?: obj.str("date"),
        )

    return PixivArtwork(
        id = id,
        title = obj.str("title") ?: obj.str("illustTitle") ?: "",
        kind = obj.int("illustType") ?: obj.int("illust_type") ?: obj.int("type") ?: 0,
        xRestrict = obj.int("xRestrict") ?: obj.int("x_restrict")
            ?: obj.obj("illust_content_type")?.int("sexual") ?: 0,
        thumbnailUrl = obj.str("url") ?: urls?.str("regular") ?: urls?.str("small")
            ?: urls?.str("thumb") ?: urls?.str("mini"),
        authorId = obj.str("userId") ?: obj.str("user_id") ?: authorDetails?.str("user_id")
            ?: user?.str("id"),
        authorName = obj.str("userName") ?: obj.str("user_name") ?: authorDetails?.str("user_name")
            ?: user?.str("name"),
        authorAccount = obj.str("userAccount") ?: obj.str("user_account")
            ?: authorDetails?.str("user_account") ?: user?.str("account"),
        tags = tags,
        tagTranslations = translations,
        pageCount = (obj.int("pageCount") ?: obj.int("page_count") ?: 1).coerceAtLeast(1),
        width = obj.int("width") ?: 0,
        height = obj.int("height") ?: 0,
        uploadTimeMs = uploadTimeMs,
        aiType = obj.int("aiType") ?: obj.int("ai_type") ?: 0,
        isOriginal = obj.bool("isOriginal") ?: obj.bool("is_original")
            ?: obj.obj("illust_content_type")?.bool("original"),
        descriptionHtml = obj.str("description") ?: obj.str("illustComment") ?: obj.str("comment"),
        bookmarkCount = obj.int("bookmarkCount") ?: obj.int("bookmark_count") ?: 0,
        likeCount = obj.int("likeCount") ?: obj.int("like_count") ?: 0,
        viewCount = obj.int("viewCount") ?: obj.int("view_count") ?: 0,
        commentCount = obj.int("commentCount") ?: obj.int("comment_count") ?: 0,
        series = parseSeriesNav(obj),
    )
}

private fun parseArtworkTags(value: JsonElement?): Pair<List<String>, Map<String, String>> {
    if (value is JsonArray) {
        val names = value.mapNotNull { element ->
            element.primitiveText()?.takeIf { it.isNotBlank() }
        }
        return names to emptyMap()
    }
    val tagObjects = (value as? JsonObject)?.arr("tags") ?: return emptyList<String>() to emptyMap()
    val names = ArrayList<String>()
    val translations = LinkedHashMap<String, String>()
    for (element in tagObjects) {
        val tagObject = element as? JsonObject ?: continue
        val tag = tagObject.str("tag")?.takeIf { it.isNotBlank() } ?: continue
        names.add(tag)
        val translation = tagObject.obj("translation")?.let { t ->
            t.str("en") ?: t.str("zh") ?: t.str("ko") ?: t.str("zh_tw")
        }
        if (!translation.isNullOrBlank()) translations[tag] = translation
    }
    return names.distinct() to translations
}

private fun parseSeriesNav(obj: JsonObject): PixivSeriesNav? {
    obj.obj("seriesNavData")?.let { nav ->
        val id = nav.str("seriesId") ?: nav.str("id")
        if (!id.isNullOrBlank()) {
            return PixivSeriesNav(
                id = id,
                title = nav.str("title").orEmpty(),
                order = nav.int("order") ?: 0,
            )
        }
    }
    obj.obj("series")?.let { series ->
        val id = series.str("id") ?: series.str("seriesId") ?: series.str("series_id")
        if (!id.isNullOrBlank()) {
            return PixivSeriesNav(
                id = id,
                title = series.str("title").orEmpty(),
                order = series.int("content_order") ?: series.int("order") ?: 0,
                userId = series.str("user_id") ?: series.str("userId"),
            )
        }
    }
    obj.obj("illust_series")?.let { series ->
        val id = series.str("illust_series_id") ?: series.str("id")
        if (!id.isNullOrBlank()) {
            return PixivSeriesNav(
                id = id,
                title = series.str("illust_series_title") ?: series.str("title").orEmpty(),
                order = (series.int("illust_series_content_order") ?: series.int("order") ?: 0),
                userId = series.str("illust_series_user_id") ?: series.str("user_id"),
            )
        }
    }
    return null
}

internal fun parseUser(obj: JsonObject, fallbackId: String? = null): PixivUser? {
    val id = obj.str("userId") ?: obj.str("user_id") ?: obj.str("id") ?: fallbackId ?: return null
    val name = obj.str("name") ?: obj.str("userName") ?: obj.str("user_name") ?: "用户 $id"
    return PixivUser(
        id = id,
        name = name,
        account = obj.str("pixivId") ?: obj.str("account") ?: obj.str("user_account"),
        avatar = obj.str("image") ?: obj.str("profileImageUrl") ?: obj.str("profile_image_url"),
        avatarBig = obj.str("imageBig") ?: obj.str("image_big") ?: obj.str("image"),
        commentHtml = obj.str("comment") ?: obj.str("userComment") ?: obj.str("user_comment"),
        following = obj.int("following") ?: 0,
        mypixiv = obj.int("mypixivCount") ?: obj.int("mypixiv_count") ?: 0,
        webpage = obj.str("webpage")?.takeIf { it.isNotBlank() },
        region = obj.obj("region")?.str("name")?.takeIf { it.isNotBlank() },
        birthday = obj.obj("birthDay")?.str("name")?.takeIf { it.isNotBlank() },
        gender = obj.obj("gender")?.str("name")?.takeIf { it.isNotBlank() },
        premium = obj.bool("premium") ?: false,
        official = obj.bool("official") ?: false,
    )
}

internal fun parseSeriesInfo(obj: JsonObject): PixivSeriesInfo? {
    val id = obj.str("id") ?: obj.str("seriesId") ?: return null
    return PixivSeriesInfo(
        id = id,
        title = obj.str("title")?.trim().orEmpty(),
        caption = obj.str("caption"),
        coverUrl = obj.str("coverImage") ?: obj.str("cover_image") ?: obj.str("coverImageUrl"),
        userId = obj.str("userId") ?: obj.str("user_id"),
        workCount = obj.int("workCount") ?: obj.int("total") ?: obj.int("work_count") ?: 0,
        firstWorkId = obj.str("firstWorkId") ?: obj.str("first_work_id"),
    )
}

internal fun parseSeriesWork(obj: JsonObject): PixivSeriesWork? {
    val artwork = parseArtwork(obj) ?: return null
    val series = obj.obj("series")
    val order = series?.int("content_order") ?: series?.int("order") ?: artwork.series?.order ?: 0
    return PixivSeriesWork(artwork, order)
}

internal fun parsePageUrls(array: JsonArray): List<PixivPageUrls> {
    return array.mapNotNull { element ->
        val urls = (element as? JsonObject)?.obj("urls") ?: return@mapNotNull null
        PixivPageUrls(
            thumbMini = urls.str("thumb_mini"),
            small = urls.str("small"),
            regular = urls.str("regular"),
            original = urls.str("original"),
        )
    }
}

internal fun parseUgoiraMeta(body: JsonObject): PixivUgoiraMeta? {
    val frames = body.arr("frames") ?: return null
    val total = frames.sumOf { (it as? JsonObject)?.long("delay") ?: 0L }
    return PixivUgoiraMeta(
        frameCount = frames.size,
        totalDurationMs = total,
        mimeType = body.str("mime_type"),
    )
}

/** Parses the `__NEXT_DATA__` embedded in the logged-in /search/users HTML page. */
internal fun parseUserSearchPage(html: String): List<PixivUser> {
    val doc = Jsoup.parse(html)
    val script = doc.selectFirst("script#__NEXT_DATA__")?.data() ?: return emptyList()
    val root = try {
        parseJsonObject(script)
    } catch (_: Exception) {
        return emptyList()
    }
    val pageProps = root.obj("props")?.obj("pageProps") ?: return emptyList()
    val users = pageProps.obj("userData")?.obj("users") ?: return emptyList()
    val ids = pageProps.arr("userIds")?.mapNotNull { it.primitiveText() }.orEmpty()
    return if (ids.isNotEmpty()) {
        ids.map { id ->
            users.obj(id)?.let { parseUser(it, id) } ?: PixivUser(id = id, name = "用户 $id")
        }
    } else {
        users.values.mapNotNull { (it as? JsonObject)?.let(::parseUser) }
    }
}

/**
 * Parses `/ajax/search/users` JSON (`body.users` + `body.page.userIds`).
 * The array may omit fields present in the user detail API, so the matching
 * page id is used as a fallback and missing names get a readable placeholder.
 */
internal fun parseUserSearchApi(body: JsonObject): List<PixivUser> {
    val rawUsers = body.arr("users")?.mapNotNull { it as? JsonObject }.orEmpty()
    val ids = body.obj("page")?.arr("userIds")?.mapNotNull { it.primitiveText() }.orEmpty()
    if (ids.isNotEmpty()) {
        val byId = rawUsers.mapNotNull { parseUser(it) }.associateBy { it.id }
        return ids.mapIndexed { index, id ->
            byId[id] ?: rawUsers.getOrNull(index)?.let { parseUser(it, id) }
                ?: PixivUser(id = id, name = "用户 $id")
        }
    }
    return rawUsers.mapNotNull { parseUser(it) }
}

/** Extracts a user id from a pixiv.me redirect target path, used as a fallback helper. */
internal fun pixivUserIdFromPath(path: String): String? =
    Regex("""/users?/(\d+)(?:/|$)""").find(path)?.groupValues?.get(1)

internal fun JsonObject.arrayOfObjects(key: String): List<JsonObject> {
    val value = this[key] as? JsonArray ?: return emptyList()
    return value.mapNotNull { it as? JsonObject }
}

internal fun JsonObject.firstArrayOfObjects(vararg keys: String): List<JsonObject> {
    for (key in keys) {
        val result = arrayOfObjects(key)
        if (result.isNotEmpty()) return result
    }
    return emptyList()
}
