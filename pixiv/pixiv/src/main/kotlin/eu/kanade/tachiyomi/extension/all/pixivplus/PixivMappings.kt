package eu.kanade.tachiyomi.extension.all.pixivplus

import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga

internal fun PixivArtwork.toSManga(): SManga = SManga.create().apply {
    url = "/artworks/$id"
    title = displayTitle()
    thumbnail_url = thumbnailUrl
    author = authorName
    artist = authorName
}

internal fun PixivUser.toSManga(): SManga = SManga.create().apply {
    url = "/users/$id"
    title = name.ifBlank { "用户 $id" }
    thumbnail_url = avatarBig ?: avatar
    author = name
    artist = name
    description = buildString {
        account?.takeIf { it.isNotBlank() }?.let { append("@$it · ") }
        append("Pixiv 用户 UID $id")
    }
}

internal fun PixivSeriesInfo.toSManga(): SManga = SManga.create().apply {
    url = if (!userId.isNullOrBlank()) "/user/$userId/series/$id" else "/series/$id"
    title = this@toSManga.title.ifBlank { "合集 #$id" }
    thumbnail_url = coverUrl
    description = buildSeriesDescription(this@toSManga)
}

private fun artworkChapterName(artwork: PixivArtwork): String = when (artwork.kind) {
    2 -> "动图 · 首帧（${artwork.pageCount} 页）"
    else -> "全 ${artwork.pageCount} 页 · ${artwork.kindLabel()}"
}

/** One artwork is a complete, self-contained chapter. */
internal fun PixivArtwork.toDetailChapter(): SChapter = SChapter.create().apply {
    url = "/artworks/$id"
    name = artworkChapterName(this@toDetailChapter)
    chapter_number = 1f
    date_upload = uploadTimeMs
    scanlator = kindLabel()
}

internal fun PixivArtwork.toUserChapter(chapterNumber: Float): SChapter = SChapter.create().apply {
    url = "/artworks/$id"
    name = displayTitle()
    chapter_number = chapterNumber
    date_upload = uploadTimeMs
    scanlator = kindLabel()
}

internal fun PixivSeriesWork.toSeriesChapter(): SChapter = SChapter.create().apply {
    url = "/artworks/${artwork.id}"
    name = artwork.displayTitle()
    chapter_number = order.toFloat()
    date_upload = artwork.uploadTimeMs
    scanlator = artwork.kindLabel()
}

internal fun PixivArtwork.chapterUrl(): String = "/artworks/$id"

internal fun artworkSourceUrl(id: String): String = "${PixivConstants.BASE_URL}/artworks/$id"

internal fun userSourceUrl(user: PixivUser): String = "${PixivConstants.BASE_URL}/users/${user.id}"

internal fun buildArtworkDescription(
    artwork: PixivArtwork,
    sourceUrl: String = artworkSourceUrl(artwork.id),
    ugoira: PixivUgoiraMeta? = null,
): String = buildString {
    artwork.authorName?.takeIf { it.isNotBlank() }?.let { name ->
        append("画师：").append(name)
        artwork.authorAccount?.takeIf { it.isNotBlank() }?.let { append(" (@").append(it).append(")") }
        artwork.authorId?.takeIf { it.isNotBlank() }?.let { append(" · UID ").append(it) }
        append('\n')
    }
    append("类型：").append(artwork.kindLabel())
    append(" · 页数：").append(artwork.pageCount)
    if (artwork.width > 0 && artwork.height > 0) {
        append(" · ").append(artwork.width).append(" × ").append(artwork.height)
    }
    append('\n')
    if (artwork.uploadTimeMs > 0L) {
        append("发布：").append(formatPixivDate(artwork.uploadTimeMs)).append(" JST\n")
    }
    append("分级：").append(artwork.ratingLabel()).append(" · AI：").append(artwork.aiLabel())
    artwork.isOriginal?.let { append(" · ").append(if (it) "原创" else "非原创") }
    append('\n')

    if (artwork.bookmarkCount > 0 || artwork.likeCount > 0 || artwork.viewCount > 0) {
        append("数据：")
        append("收藏 ").append(artwork.bookmarkCount)
        append(" · 赞 ").append(artwork.likeCount)
        append(" · 浏览 ").append(artwork.viewCount)
        if (artwork.commentCount > 0) append(" · 评论 ").append(artwork.commentCount)
        append('\n')
    }

    if (artwork.tags.isNotEmpty()) {
        append("标签：")
        append(
            artwork.tags.joinToString(", ") { tag ->
                val translation = artwork.tagTranslations[tag]?.takeIf { it.isNotBlank() }
                if (translation != null) "$tag（$translation）" else tag
            },
        )
        append('\n')
    }

    artwork.series?.let { series ->
        append("合集：").append(series.title.ifBlank { "#${series.id}" })
        if (series.order > 0) append(" · 第 ").append(series.order).append(" 话")
        append(" · https://www.pixiv.net/user/").append(artwork.authorId ?: "_")
            .append("/series/").append(series.id).append('\n')
    }

    append("链接：").append(sourceUrl)

    val description = cleanHtmlToText(artwork.descriptionHtml)
    if (description.isNotEmpty()) {
        append("\n\n简介：\n").append(description)
    }

    if (artwork.kind == 2) {
        append("\n\n说明：Ugoira 是 pixiv 的逐帧动图。Mihon 阅读器不支持此动画格式，")
        append("本扩展显示其首帧；原动图文件可在 pixiv 网页端观看。")
        if (ugoira != null) {
            append(" 共 ").append(ugoira.frameCount).append(" 帧，总时长 ")
            append(String.format(java.util.Locale.US, "%.2f", ugoira.totalDurationMs / 1000.0)).append(" 秒。")
        }
    }
}

internal fun buildUserDescription(user: PixivUser): String = buildString {
    val bio = cleanHtmlToText(user.commentHtml)
    if (bio.isNotEmpty()) {
        append(bio).append("\n\n")
    }
    append("Pixiv 画师")
    if (user.premium) append(" · Premium")
    if (user.official) append(" · 官方账号")
    append('\n')
    user.account?.takeIf { it.isNotBlank() }?.let { append("账号：@").append(it).append('\n') }
    append("UID：").append(user.id).append('\n')
    if (user.following > 0) append("关注：").append(user.following).append(" 人\n")
    if (user.mypixiv > 0) append("好P友：").append(user.mypixiv).append(" 人\n")
    user.region?.let { append("地区：").append(it).append('\n') }
    user.birthday?.let { append("生日：").append(it).append('\n') }
    user.gender?.let { append("性别：").append(it).append('\n') }
    user.webpage?.let { append("主页：").append(it).append('\n') }
    append("链接：https://www.pixiv.net/users/").append(user.id)
}

internal fun buildSeriesDescription(series: PixivSeriesInfo): String = buildString {
    val caption = cleanHtmlToText(series.caption)
    if (caption.isNotEmpty()) append(caption).append("\n\n")
    append("Pixiv 合集")
    if (series.workCount > 0) append(" · 共 ").append(series.workCount).append(" 部作品")
    append('\n')
    series.userId?.let { append("作者 UID：").append(it).append('\n') }
    append("链接：")
    if (!series.userId.isNullOrBlank()) {
        append("https://www.pixiv.net/user/").append(series.userId).append("/series/").append(series.id)
    } else {
        append("https://www.pixiv.net/series/").append(series.id)
    }
}

internal fun PixivUser.toArtistBookSManga(): SManga = SManga.create().apply {
    val user = this@toArtistBookSManga
    url = "/artist-book/${user.id}"
    title = "画师全集 · ${user.name.ifBlank { "用户 ${user.id}" }}"
    thumbnail_url = user.avatarBig ?: user.avatar
    author = user.name
    artist = user.name
    // Just the normal artist profile (bio + public account info); no
    // self-referential explanation paragraph about the /artist-book URL.
    description = buildUserDescription(user)
}
