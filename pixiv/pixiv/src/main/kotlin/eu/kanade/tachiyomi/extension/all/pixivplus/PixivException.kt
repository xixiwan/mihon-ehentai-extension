package eu.kanade.tachiyomi.extension.all.pixivplus

internal class PixivException(message: String, cause: Throwable? = null) : Exception(message, cause)

internal fun loginRequiredMessage(feature: String): String =
    "$feature 需要有效的 Pixiv 登录。你可以在 Mihon 内置浏览器打开 https://www.pixiv.net 登录，" +
        "然后到「扩展 → Pixiv+ → 设置」点「从内置浏览器同步登录」；也可以在设置里粘贴 PHPSESSID。"

internal fun r18LoginMessage(feature: String): String =
    "$feature 需要 Pixiv 登录，并且账号设置中已开启「浏览 R-18 作品」。" +
        "请先在 Mihon 内置浏览器登录 pixiv 后点「从内置浏览器同步登录」，或在设置里填写有效的 PHPSESSID。"
