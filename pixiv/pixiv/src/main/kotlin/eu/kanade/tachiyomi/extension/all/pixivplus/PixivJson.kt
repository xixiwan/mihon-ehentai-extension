package eu.kanade.tachiyomi.extension.all.pixivplus

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jsoup.Jsoup
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

internal val PixivJson = Json {
    isLenient = true
    ignoreUnknownKeys = true
}

/** A lenient accessor for JSON objects whose keys differ between pixiv's desktop and touch APIs. */
internal fun JsonObject.str(key: String): String? {
    val element = this[key] as? JsonPrimitive ?: return null
    if (element is JsonNull) return null
    return element.content.takeIf { it.isNotEmpty() }
}

internal fun JsonObject.int(key: String): Int? {
    val element = this[key] as? JsonPrimitive ?: return null
    if (element is JsonNull) return null
    return element.content.toIntOrNull()
        ?: element.content.toDoubleOrNull()?.takeIf { it.isFinite() }?.toInt()
}

internal fun JsonObject.long(key: String): Long? {
    val element = this[key] as? JsonPrimitive ?: return null
    if (element is JsonNull) return null
    return element.content.toLongOrNull()
        ?: element.content.toDoubleOrNull()?.takeIf { it.isFinite() }?.toLong()
}

internal fun JsonObject.bool(key: String): Boolean? {
    val element = this[key] as? JsonPrimitive ?: return null
    if (element is JsonNull) return null
    return when (element.content.lowercase(Locale.ROOT)) {
        "true", "1" -> true
        "false", "0" -> false
        else -> null
    }
}

internal fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

internal fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray

internal fun JsonObject.objects(key: String): List<JsonObject> =
    this[key]?.let { it as? JsonArray }?.mapNotNull { it as? JsonObject }.orEmpty()

internal fun JsonElement?.primitiveText(): String? {
    val element = this as? JsonPrimitive ?: return null
    if (element is JsonNull) return null
    return element.content.takeIf { it.isNotEmpty() }
}

internal fun parseJsonObject(text: String): JsonObject {
    val root = try {
        PixivJson.parseToJsonElement(text)
    } catch (e: Exception) {
        throw PixivException(
            "Pixiv 返回了无法解析的内容（可能是登录页、验证页或临时风控页）。" +
                "请稍后重试；如果持续出现，请检查设置中的 PHPSESSID 是否有效。",
            e,
        )
    }
    return root as? JsonObject ?: throw PixivException("Pixiv 返回的数据不是 JSON 对象。")
}

internal data class PixivEnvelope(
    val error: Boolean,
    val message: String,
    val body: JsonElement?,
)

internal fun parsePixivEnvelope(text: String): PixivEnvelope {
    val root = parseJsonObject(text)
    return PixivEnvelope(
        error = root.bool("error") ?: false,
        message = root.str("message").orEmpty(),
        body = root["body"],
    )
}

internal fun cleanHtmlToText(html: String?): String {
    if (html.isNullOrBlank()) return ""
    return try {
        Jsoup.parse(html).wholeText().trim()
    } catch (_: Exception) {
        html.replace(Regex("<[^>]+>"), " ").trim()
    }
}

private val PIXIV_TIME_ZONE: TimeZone = TimeZone.getTimeZone("Asia/Tokyo")

private val PIXIV_DATE_FORMATS = arrayOf(
    "MM/dd/yyyy HH:mm:ss",
    "yyyy-MM-dd HH:mm:ss",
    "yyyy/MM/dd HH:mm:ss",
)

private val ISO_DATE_PATTERN = Regex(
    """^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2}):(\d{2})(?:\.\d+)?(Z|[+-]\d{2}:?\d{2})?$""",
)

/**
 * Pixiv's camelCase JSON dates are ISO values whose offset is sometimes Z,
 * sometimes +09:00 and sometimes omitted. Ranking/touch payloads carry epoch
 * timestamps instead and skip this parser.
 */
internal fun parsePixivDateToMillis(value: String?): Long {
    if (value.isNullOrBlank()) return 0L
    val normalized = value.trim()

    val iso = ISO_DATE_PATTERN.matchEntire(normalized)
    if (iso != null) {
        val suffix = iso.groupValues[7]
        val zone = when {
            suffix.isEmpty() -> PIXIV_TIME_ZONE
            suffix.equals("Z", ignoreCase = true) -> TimeZone.getTimeZone("UTC")
            else -> {
                val sign = suffix.substring(0, 1)
                val digits = suffix.substring(1).replace(":", "")
                TimeZone.getTimeZone("GMT$sign${digits.substring(0, 2)}:${digits.substring(2, 4)}")
            }
        }
        val wallClock = iso.groupValues[1] + "-" + iso.groupValues[2] + "-" + iso.groupValues[3] +
            "T" + iso.groupValues[4] + ":" + iso.groupValues[5] + ":" + iso.groupValues[6]
        val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
        format.timeZone = zone
        format.isLenient = false
        try {
            format.parse(wallClock)?.let { return it.time }
        } catch (_: Exception) {
            // Fall through to the bare-JST legacy formats below.
        }
    }

    for (pattern in PIXIV_DATE_FORMATS) {
        val format = SimpleDateFormat(pattern, Locale.US)
        format.timeZone = PIXIV_TIME_ZONE
        format.isLenient = false
        try {
            val date = format.parse(normalized) ?: continue
            return date.time
        } catch (_: Exception) {
            // Try the next known Pixiv date shape.
        }
    }
    return 0L
}

internal fun formatPixivDate(epochMs: Long, pattern: String = "yyyy-MM-dd HH:mm"): String {
    if (epochMs <= 0L) return "未知"
    val format = SimpleDateFormat(pattern, Locale.US)
    format.timeZone = PIXIV_TIME_ZONE
    return format.format(java.util.Date(epochMs))
}
