package eu.kanade.tachiyomi.extension.all.pixivplus

import eu.kanade.tachiyomi.extension.all.pixivplus.PixivConstants.BASE_URL
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal sealed class PixivTarget {
    abstract val storedUrl: String

    data class Illustration(val id: String) : PixivTarget() {
        override val storedUrl: String get() = "/artworks/$id"
    }

    data class User(val id: String) : PixivTarget() {
        override val storedUrl: String get() = "/users/$id"
    }

    data class Series(val id: String, val userId: String? = null) : PixivTarget() {
        override val storedUrl: String
            get() = if (!userId.isNullOrBlank()) "/user/$userId/series/$id" else "/series/$id"
    }

    /** A standalone "all works as chapters" entry. Its stored URL deliberately differs from /users/{id}. */
    data class ArtistBook(val userId: String) : PixivTarget() {
        override val storedUrl: String get() = "/artist-book/$userId"
    }

    companion object {
        fun fromStoredUrl(raw: String): PixivTarget? = when (val lookup = parseLookup(raw, bare = null)) {
            is PixivLookup.Illustration -> Illustration(lookup.id)
            is PixivLookup.UserId -> User(lookup.id)
            is PixivLookup.Series -> Series(lookup.id, lookup.userId)
            is PixivLookup.ArtistBook -> lookup.userId?.let(::ArtistBook)
            else -> null
        }
    }
}

internal sealed class PixivLookup {
    data class Illustration(val id: String) : PixivLookup()
    data class UserId(val id: String) : PixivLookup()
    data class UserAccount(val account: String) : PixivLookup()
    data class Series(val id: String, val userId: String? = null) : PixivLookup()
    data class ArtistBook(val userId: String? = null, val account: String? = null) : PixivLookup()
}

private enum class BareKind { ARTWORK, USER, SERIES }

private val NUMERIC_RE = Regex("""^\d+$""")
private val ACCOUNT_RE = Regex("""^[A-Za-z0-9_.-]+$""")
private val KNOWN_LOCALES = setOf("en", "ja", "zh", "zh-tw", "zh-cn", "zh-hans", "zh-hant", "ko")

private fun isDigits(value: String?): Boolean = value != null && NUMERIC_RE.matches(value)

private fun lookupUser(raw: String): PixivLookup? {
    val value = raw.trim().removePrefix("@").trim()
    if (value.isEmpty()) return null
    return when {
        isDigits(value) -> PixivLookup.UserId(value)
        ACCOUNT_RE.matches(value) -> PixivLookup.UserAccount(value)
        else -> null
    }
}

private fun lookupArtistBook(raw: String): PixivLookup.ArtistBook? {
    return when (val user = lookupUser(raw)) {
        is PixivLookup.UserId -> PixivLookup.ArtistBook(userId = user.id)
        is PixivLookup.UserAccount -> PixivLookup.ArtistBook(account = user.account)
        else -> null
    }
}

/**
 * Accepts pixiv.net links, pixiv.me/account, relative site paths and command
 * prefixes (`aid:`, `user:`, `series:`). `bare` allows a mode-specific field to
 * contain just a numeric id, @account or (for USER) a plain pixiv account id.
 */
private fun parseLookup(raw: String, bare: BareKind? = null): PixivLookup? {
    var value = raw.trim()
    if (value.isEmpty()) return null
    if (value.startsWith("pixiv:", ignoreCase = true)) value = value.substringAfter(':').trim()

    val looksLikeUrlScheme = value.startsWith("http://", ignoreCase = true) ||
        value.startsWith("https://", ignoreCase = true)
    val prefix = if (looksLikeUrlScheme) {
        null
    } else {
        Regex("""^([a-zA-Z]+):(.*)$""", RegexOption.DOT_MATCHES_ALL).matchEntire(value)
    }
    if (prefix != null) {
        val tag = prefix.groupValues[1].lowercase()
        val rest = prefix.groupValues[2].trim()
        return when (tag) {
            "aid", "illust", "illust_id", "artwork", "artworks", "pid" ->
                rest.takeIf(::isDigits)?.let(PixivLookup::Illustration)
            "user", "uid", "artist", "user_id" -> lookupUser(rest)
            "series", "sid", "series_id" ->
                rest.takeIf(::isDigits)?.let { PixivLookup.Series(it, null) }
            "artistbook", "artistcollection", "omnibus", "book" -> lookupArtistBook(rest)
            else -> null
        }
    }

    if (value.startsWith("@")) {
        return lookupUser(value)
    }

    if (bare != null && !value.contains('/')) {
        when (bare) {
            BareKind.ARTWORK -> if (isDigits(value)) return PixivLookup.Illustration(value)
            BareKind.USER -> lookupUser(value)?.let { return it }
            BareKind.SERIES -> if (isDigits(value)) return PixivLookup.Series(value, null)
        }
    }

    val url = toPixivUrl(value) ?: return null
    val host = url.host.lowercase()
    if (host == "pixiv.me" || host == "www.pixiv.me") {
        val account = url.pathSegments.firstOrNull { it.isNotBlank() } ?: return null
        return if (ACCOUNT_RE.matches(account)) PixivLookup.UserAccount(account) else null
    }
    if (host != "pixiv.net" && !host.endsWith(".pixiv.net")) return null

    var segments = url.pathSegments.filter { it.isNotBlank() }
    if (segments.firstOrNull()?.lowercase() in KNOWN_LOCALES) segments = segments.drop(1)
    val first = segments.firstOrNull()?.lowercase() ?: return null

    return when (first) {
        "artworks", "i" -> segments.getOrNull(1)?.takeIf(::isDigits)?.let(PixivLookup::Illustration)
        "users", "u" -> segments.getOrNull(1)?.takeIf(::isDigits)?.let(PixivLookup::UserId)
        "user" -> {
            if (segments.getOrNull(2)?.lowercase() == "series") {
                segments.getOrNull(3)?.takeIf(::isDigits)?.let {
                    PixivLookup.Series(it, segments.getOrNull(1)?.takeIf(::isDigits))
                }
            } else {
                null
            }
        }
        "series" -> segments.getOrNull(1)?.takeIf(::isDigits)?.let { PixivLookup.Series(it, null) }
        "artist-book" -> segments.getOrNull(1)?.takeIf(::isDigits)?.let {
            PixivLookup.ArtistBook(userId = it)
        }
        "member.php" -> url.queryParameter("id")?.takeIf(::isDigits)?.let(PixivLookup::UserId)
        "member_illust.php" -> url.queryParameter("illust_id")?.takeIf(::isDigits)
            ?.let(PixivLookup::Illustration)
        else -> null
    }
}

private fun toPixivUrl(value: String): HttpUrl? {
    if (value.startsWith("/")) return ("$BASE_URL$value").toHttpUrlOrNull()
    if (Regex("""^(?:www\.|touch\.)?pixiv\.net/""", RegexOption.IGNORE_CASE).containsMatchIn(value)) {
        return ("https://$value").toHttpUrlOrNull()
    }
    if (Regex("""^pixiv\.me/""", RegexOption.IGNORE_CASE).containsMatchIn(value)) {
        return ("https://$value").toHttpUrlOrNull()
    }
    if (Regex("""^(?:artworks|users|user|series|artist-book)/""", RegexOption.IGNORE_CASE).containsMatchIn(value)) {
        return ("$BASE_URL/$value").toHttpUrlOrNull()
    }
    return value.toHttpUrlOrNull()
}

/** Only a real artwork link or an explicit aid:/illust: prefix (not a bare number). */
internal fun parseArtworkSelector(raw: String): PixivLookup.Illustration? =
    parseLookup(raw, BareKind.ARTWORK) as? PixivLookup.Illustration

internal fun parseUserSelector(raw: String): PixivLookup? =
    parseLookup(raw, BareKind.USER)?.takeIf { it is PixivLookup.UserId || it is PixivLookup.UserAccount }

/**
 * True when the input clearly names a pixiv account/user (URL, @account, ID or
 * command prefix) rather than an ordinary word that may be a display nickname.
 * The user-facing artist modes use this to decide between nickname search and
 * direct id/account resolution.
 */
internal fun isExplicitUserSelector(raw: String): Boolean {
    val value = raw.trim()
    if (value.isEmpty()) return false
    return value.startsWith("@") ||
        value.startsWith("http://", ignoreCase = true) ||
        value.startsWith("https://", ignoreCase = true) ||
        value.startsWith("pixiv:", ignoreCase = true) ||
        value.contains('/') ||
        value.all { it.isDigit() } ||
        Regex("""^[A-Za-z]+:""").containsMatchIn(value)
}

internal fun parseSeriesSelector(raw: String): PixivLookup.Series? =
    parseLookup(raw, BareKind.SERIES) as? PixivLookup.Series

/** For the top search box: links and explicit prefixes are targets, ordinary words stay keywords. */
internal fun parseQueryLookup(raw: String): PixivLookup? = parseLookup(raw, bare = null)

internal fun storedArtworkId(url: String): String? {
    val target = PixivTarget.fromStoredUrl(url) as? PixivTarget.Illustration ?: return null
    return target.id
}

internal fun pixivUrlBuilder(path: String): HttpUrl.Builder =
    BASE_URL.toHttpUrl().newBuilder().addPathSegments(path.trimStart('/'))
