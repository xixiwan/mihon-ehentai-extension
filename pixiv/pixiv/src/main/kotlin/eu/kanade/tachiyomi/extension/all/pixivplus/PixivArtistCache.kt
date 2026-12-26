package eu.kanade.tachiyomi.extension.all.pixivplus

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal data class ArtistWorksCache(
    val works: List<PixivArtwork>,
    val updatedAtMs: Long,
    val fullAtMs: Long,
    val maxWorks: Int,
)

/** Below this age a refresh returns the stored snapshot without touching the network. */
internal const val ARTIST_CACHE_FRESH_MS = 2 * 60 * 1000L

/** Do a full (all-page) rebuild once a week; other refreshes are incremental. */
internal const val ARTIST_CACHE_FULL_REFRESH_MS = 7 * 24 * 60 * 60 * 1000L

/** File/SharedPreferences-safe JSON for the small chapter-list cache. */
internal fun encodeArtistWorksCache(cache: ArtistWorksCache): String =
    JsonObject(
        mapOf(
            "version" to JsonPrimitive(1),
            "updatedAtMs" to JsonPrimitive(cache.updatedAtMs),
            "fullAtMs" to JsonPrimitive(cache.fullAtMs),
            "maxWorks" to JsonPrimitive(cache.maxWorks),
            "works" to JsonArray(
                cache.works.map { work ->
                    JsonObject(
                        mapOf(
                            "id" to JsonPrimitive(work.id),
                            "title" to JsonPrimitive(work.title),
                            "kind" to JsonPrimitive(work.kind),
                            "pageCount" to JsonPrimitive(work.pageCount),
                            "uploadTimeMs" to JsonPrimitive(work.uploadTimeMs),
                        ),
                    )
                },
            ),
        ),
    ).toString()

internal fun decodeArtistWorksCache(raw: String): ArtistWorksCache? {
    return try {
        val obj = parseJsonObject(raw)
        if (obj.int("version") != 1) return null
        val updatedAtMs = obj.long("updatedAtMs") ?: return null
        val fullAtMs = obj.long("fullAtMs") ?: return null
        val maxWorks = obj.int("maxWorks") ?: return null
        val works = obj.arr("works")?.mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val id = item.str("id")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            PixivArtwork(
                id = id,
                title = item.str("title").orEmpty(),
                kind = item.int("kind") ?: 0,
                pageCount = (item.int("pageCount") ?: 1).coerceAtLeast(1),
                uploadTimeMs = item.long("uploadTimeMs") ?: 0L,
            )
        } ?: return null
        ArtistWorksCache(works, updatedAtMs, fullAtMs, maxWorks)
    } catch (_: Exception) {
        null
    }
}
