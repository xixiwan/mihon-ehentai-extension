# Pixiv+ — Mihon / Tachimanga 扩展

一个独立实现的 pixiv 图片作品浏览插件，面向 **Mihon 0.20+ / 0.21+**（extensions-lib **1.6**、suspend API）。
它不只是一个“搜索框”：有 **11 种浏览方式、33 个可操作筛选项**，覆盖搜索、排行榜、最新投稿、画师主页、画师全集（独立条目）、收藏、关注、发现、合集、画师搜索和相关推荐。

- 包名：`eu.kanade.tachiyomi.extension.all.pixivplus`
- 源名称 / 语言：`Pixiv+` / `all`（源 id `3247493766528330448`，versionId `1`）
- 版本：`1.6.1`（versionCode `2`），minSdk 21，targetSdk 36
- 内容提示：**MIXED**（同时含全年龄与 R-18；R-18 需要登录并在 pixiv 账号里开启显示）
- APK：[`apk/tachiyomi-all.pixiv-plus-v1.6.1.apk`](../apk/tachiyomi-all.pixiv-plus-v1.6.1.apk)（已并入原仓库根目录）
- 日期：2026-12-26；APK SHA-256：`11b78a87d45012d3c9b7126e0a8b4c03172dd441c9ec84d1f0619626207a15a6`

> 非 pixiv 官方产品。仅浏览与阅读，不包含点赞、收藏、关注、评论等写入操作。

## 为什么不用 GitHub 上那个？

GitHub 上常见的 Pixiv 扩展能搜标签、看排行，但搜索基本只有“关键词 + 排序”，而且列表、画师、合集、推荐各管各的。Pixiv+ 把这些做成了一个完整的浏览入口：

| 对比项 | 常见 GitHub 版 | Pixiv+ |
|---|---|---|
| 搜索范围 | 标签、标题/简介，少数排序 | 全部 / 插画 / 漫画 / 动图；完整标签、部分标签、标题与说明、全部字段 |
| 筛选 | 少量标签/用户文本框 | 必含标签、排除标签、作者包含/排除、作者 UID、日期预设与自定义、宽高上下限、画幅、页数、AI 作品、原创、工具、漫画语言、收藏数（Premium 服务端筛选） |
| 时间与排序 | 较少 | 最新、最早、热门/男性热门/女性热门（后三者 Premium）；近 3/7/30/90 天、今年、去年、自定义 |
| 浏览方式 | 排行、最新、搜索 | 搜索、**13 种排行榜**、最新、画师、**画师全集独立条目**、收藏、关注、发现、合集、画师搜索、相关推荐 |
| 精确后过滤 | 无 | 自适应分页，把本地条件过滤后的结果补满 48 条，不留下“空洞页” |
| 链接直达 | 少量 aid/user | 作品/画师/合集链接、locale 链接、`member.php` 旧链接、`aid:` `user:` `@账号` `series:` |
| 合集 | 有但未验证分页游标 | 完整合集 + **按每集真实 order 排序**（用 96 部作品的现网合集验证） |
| 账号 | 部分功能要求 WebView 登录 | 自动跟随 Mihon 内置 WebView 的 `PHPSESSID`；也可手动粘贴/一键同步，只用于登录专属能力 |
| 网络 | 简单请求 | 全局限流、429/5xx 重试、PHPSESSID 只发给 `www.pixiv.net`、图片自动带 Referer、错误信息带处理建议 |
| 说明信息 | 标题/作者 | 画师、账号、UID、类型、页数、尺寸、发布时间、分级、AI/原创、收藏/赞/浏览/评论、翻译标签、合集关系、正文简介 |

> “常见 GitHub 版”指公开的 keiyoushi 版 Pixiv 扩展的大致功能范围；不是逐行对比。

## 功能总览

### 目录浏览

- **热门（Popular）**：pixiv 排行榜，设置里可选 13 种榜单和 4 种作品类型，支持翻页。
  - 日榜 / 周榜 / 月榜 / 新人 / 原创 / 男性向 / 女性向 / AI 生成作品日榜
  - R-18 日榜 / R-18 周榜 / R-18 男性向 / R-18 女性向 / R-18 AI 日榜
- **最新（Latest）**：默认把插画、漫画、动图三类的“最新投稿”合并后按投稿时间倒序返回；也可只选一种。
- **搜索**：使用完整的 33 个筛选项，48 条/页，支持带过滤的自适应分页。
- **11 种浏览方式**（在筛选面板第一项选择；针对某一类浏览时）：

| 浏览方式 | 入口 | 登录 | 说明 |
|---|---|---|---|
| 搜索作品 | 主页搜索框 + 筛选 | 全年龄不需要；R-18 需要 | 使用全部搜索条件 |
| 排行榜 | 搜索页 → 筛选 | 非 R-18 不需要 | 13 种榜单、4 种内容类型、指定日期 `YYYYMMDD` |
| 最新投稿 | 搜索页 → 筛选 | 否（R-18 分级筛选除外） | 按作品类型合并三类最新投稿 |
| 画师作品 | 用户目标 | 否 | 画师主页详情 + 所有作品作为章节；支持按账号/链接定位 |
| **画师全集** | 用户目标，或搜索框 `artistbook:1039353` / `artistbook:@账号` | 否 | **单独的总集漫画条目**：地址 `/artist-book/{uid}`，标题「画师全集 · 画师名」，收录该画师全部作品，每一部作品一话；与画师主页、单作品条目互不覆盖；简介开头有 `【画师全集 · 独立条目】` 特殊说明 |
| 用户收藏 | 用户目标 + 搜索框（收藏标签） | **是** | 公开/私密、最新/最早收藏；自己的收藏不填用户自动识别 |
| 关注动态 | 浏览方式选「关注动态」 | **是** | 已关注画师的最新作品，最多 100 页 |
| 发现推荐 | 浏览方式选「发现推荐」 | 匿名可看全年龄；R-18 需登录 | 登录后用新接口；失败时回退兼容接口 |
| 合集系列 | 合集目标 | 否 | 输入系列 ID 或 `/user/{uid}/series/{sid}` 链接；返回一个合集条目，内含全部作品 |
| 搜索画师 | 顶部搜索框输入昵称 | **是**（pixiv 现在要求登录） | 画师搜索结果每个是一张“画师卡”，点进就是其作品 |
| 相关推荐 | 作品目标 | 否（R-18 筛选需登录） | 以一部作品为种子，沿“相关推荐图”翻多页 |

**画师全集为什么不冲突**：普通画师主页的存储地址是 `/users/{uid}`，画师全集的存储地址是 `/artist-book/{uid}`；标题也不同（普通为画师名，全集为 `画师全集 · 画师名`）。Mihon 用 URL 识别条目，所以两者可以同时加入书库、各自生成章节而不会互相覆盖。全集的每一话仍指向 `/artworks/{作品id}`，不改写原作品。`getMangaUrl` 对全集条目返回真实的 `https://www.pixiv.net/users/{uid}`，方便“在浏览器打开”时落到画师主页，而不是不存在的 `/artist-book` 网页。

详细的每个筛选字段、组合方式与适用模式见 [`docs/FILTERS.md`](docs/FILTERS.md)。

### 详情与阅读

- 一部作品（单图 / 多图插画 / 漫画）是一个条目，**一个条目只有一个章节**，章节内包含全部页面。
- 画师是一个条目，条目内每个作品是一章；合集是一个条目，按官方 `content_order` 从第 1 话开始编号。
- **画师全集**是一个独立条目，把该画师的插画/漫画/动图按作品逐话收录（同样受「画师主页最多加载作品数」限制默认 300 部）；简介开头固定写入 `【画师全集 · 独立条目】`，说明与 `/users/{uid}`、`/artworks/…` 的关系。
- 图片质量四档：原图、标准 1200px、小图 540px、缩略图 250px，自动跳过缺失档位。
- `i.pximg.net` 请求带 `Referer: https://www.pixiv.net/`（封面、头像、页面图都是），不泄露登录 Cookie。
- **Ugoira 动图**：Mihon 阅读器不能播放逐帧动画，扩展明确在简介里标注并展示首帧（`*_ugoira0.jpg`），不假装能播放。
- 阅读页只请求 `/ajax/illust/{id}/pages`，**不会为每张图再请求一次查看页**。
- 简介包含完整元数据与清理后的 pixiv 正文（HTML → 可读纯文本）；标签同时写入 `genre`，可被书库搜索命中。

### 直达与快捷指令

在主页搜索框里可以直接粘贴：

- `https://www.pixiv.net/artworks/153607983`、`https://www.pixiv.net/en/artworks/153607983`
- `https://www.pixiv.net/users/1039353`、`https://www.pixiv.net/en/users/1039353/artworks`
- `https://www.pixiv.net/user/36025620/series/239846`
- `https://pixiv.me/mikapikazo`、`@mikapikazo`
- `https://www.pixiv.net/member.php?id=1039353`、`member_illust.php?illust_id=…` 旧链接
- 快捷指令：`aid:153607983`、`illust:153607983`、`artwork:153607983`、`user:1039353`、`user:mikapikazo`、`uid:1039353`、`series:239846`、`sid:239846`
- **画师全集快捷指令**：`artistbook:1039353`、`artistbook:@mikapikazo`、`book:mikapikazo`、`omnibus:1039353`；或填 `https://www.pixiv.net/artist-book/1039353`（这是扩展的内部存储地址，不是 pixiv 的真实网页）
- 前缀 `pixiv:` 也可以套在链接前，如 `pixiv:https://www.pixiv.net/artworks/153607983`

直达查询会忽略当前筛选条件，因为目标已经明确。

### 登录与隐私

**方式一：复用 Mihon 内置浏览器登录（1.6.1 起）**

1. 在 Mihon 内置 WebView 打开 `https://www.pixiv.net` 并登录。
2. 扩展会读取同一个 App 的 `CookieManager` 中 `www.pixiv.net` 的 `PHPSESSID`，**自动把内置浏览器登录态当作登录**；收藏、关注、R-18、画师搜索的登录门禁也会通过，不需要先手动复制。
3. 想把它保存进设置，或自动读取没生效时：到 扩展 → Pixiv+ → 设置，点 **「从内置浏览器同步登录（读取 PHPSESSID）」**。它会把读到的 PHPSESSID 写入「登录 Cookie / PHPSESSID」；成功/失败都有 Toast 提示。
4. 手动填写的「登录 Cookie / PHPSESSID」优先级高于内置浏览器；两者都没有时才视为未登录。

**方式二：手动粘贴**

1. 在桌面浏览器登录 pixiv → 开发者工具 → Application/Storage → Cookies → `https://www.pixiv.net` → 复制 **`PHPSESSID`** 的值；或者复制整段 Cookie。
2. 打开 Mihon → 扩展 → Pixiv+ → 设置 → **登录 Cookie / PHPSESSID** 粘贴。只提取 `PHPSESSID` 这一段，其余 Cookie 会被丢弃。

**边界**

- 只从 `CookieManager` 读 `https://www.pixiv.net/`（及备用 `https://pixiv.net/`）的 Cookie，并且只取 `PHPSESSID`；不会读其他网站。
- OkHttp 的 CookieJar 会先带入 WebView Cookie，随后 `PixivCookieNetworkInterceptor`（network interceptor）把最终值统一成「手动设置优先，否则内置浏览器」的单个 `PHPSESSID`。
- Cookie 只发给 `www.pixiv.net`；`pximg.net`、`pixiv.me` 和其他 pixiv 子域都会被剥掉。不会写入日志、简介、书库字段或 `genre`。
- 手动 Cookie 保存在本机该源的 SharedPreferences 中，manifest 设了 `allowBackup=false`；清数据/卸载即删除。内置浏览器 Cookie 由 Mihon 的 WebView 管理。**不要把 Cookie 发给别人或贴到公开 issue。**

哪些功能需要登录：

| 能力 | 未登录 | 登录后 |
|---|---|---|
| 排行榜 / 最新 / 全年龄搜索 / 画师作品 / 合集 | ✅ | ✅ |
| 发现推荐、相关推荐（全年龄） | ✅ | ✅（发现推荐改用新接口） |
| R-18 作品详情/图片、R-18 搜索、R-18 排行或分级 | ❌ 明确提示 | ✅ 还需 pixiv 账号设置里开启 R-18 显示 |
| 用户收藏、关注动态、搜索画师 | ❌ 明确提示 | ✅ |

pixiv 账号设置本身没有开启 R-18 时，登录也可能返回空；这不是扩展能绕过的。

### 偏好设置

| 设置 | 取值 / 默认 | 说明 |
|---|---|---|
| 登录 Cookie / PHPSESSID（可选） | 空 | 见上；仅本机 |
| 从内置浏览器同步登录 | 开关式按钮（点一下读取，不会保持打开） | 读取 Mihon 内置 WebView 的 PHPSESSID 并写入「登录 Cookie / PHPSESSID」 |
| 自定义 User-Agent（可选） | 空 → 内置桌面浏览器 UA | 仅在遇到 UA 相关 403/风控时修改 |
| 图片质量 | 原图（默认）/ 1200px / 540px / 250px | 缺失原图时自动降级到下一档 |
| 热门页 · 排行榜类型 | 日榜（默认）/ 周 / 月 / 新人 / 原创 / 男性 / 女性 / AI / R-18… | 热门页的 13 种榜单 |
| 热门页 · 作品类型 | 全部（默认）/ 插画 / 漫画 / 动图 | `ranking.php?content=` |
| 最新页 · 作品类型 | 全部（三类合并，默认）/ 插画 / 漫画 / 动图 | 三类合并是 3 个请求合并后倒序 |
| 画师主页最多加载作品数 | 100 / **300（默认）** / 600 / 1200 / 全部（最多 100 页） | 画师主页与画师全集的章节列表上限，避免一次抓太多 |
| 站点请求间隔 | 关闭 / 250ms / **500ms（默认）** / 1s / 2s | 所有并发 `www.pixiv.net` 请求共用；CDN 图片不节流 |

### 网络健壮性

- 统一拦截器：为 pixiv / pximg 请求设置浏览器 UA；`www.pixiv.net` 自动带 Referer、Accept-Language；network 级 Cookie 拦截器用「手动 PHPSESSID → 内置 WebView PHPSESSID → 无」的优先级设置唯一的 `Cookie`；`pximg.net` 强制带 pixiv Referer 并移除 Cookie。
- 全局限流器按 `System.nanoTime()` 计时；所有 API 并发请求串行跨间隔；`0` 可关闭。
- 对 **429 / 500 / 502 / 503 / 504** 重试至多 2 次，尊重 `Retry-After`（数字秒）；网络 `IOException` 也重试 2 次。
- 遇到非 JSON（登录页、验证页、临时风控页）给出“无法解析 / 检查 PHPSESSID”的提示，而不是空列表。
- API 的 `{"error":true,"message":...}` 会被翻译成带操作建议的错误；R-18/登录/收藏不满足时**在读接口前**就给出中文指引。
- 自适应分页器在内存中记住扫描游标、已投递页码和去重集；换筛选条件或进度前后跳时，从第 1 个服务端页重新构建，不依赖进程前状态。
- 用户作品和最新投稿会缓存各类型的 `lastPage`，避免翻到“最后一页之后”时站点重复返回末页数据。
- 合集分页按返回作品的**真实 `content_order` 最小值**作为下一游标（不是简单加 page size），96 部作品实测一次取全且顺序 1..96。

## 安装

### 方式 A：直接安装 APK

1. 确认设备是 **Mihon 0.20+ / 0.21+**（1.6 版仅支持这套 suspend API；Tachimanga 的旧运行时不能装 1.6 版）。
2. 把 [`apk/tachiyomi-all.pixiv-plus-v1.6.1.apk`](../apk/tachiyomi-all.pixiv-plus-v1.6.1.apk) 传到 Android 设备并用系统安装器安装。
3. Mihon → 设置 → 浏览 → 内容警告：启用 **Mixed（混合）**（以及你实际需要的 NSFW/R-18 项）。本扩展声明为 `CONTENT_WARNING_MIXED`，被禁用时不会出现在扩展列表。
4. 若扩展页显示“未信任”，在扩展详情里信任该扩展；或者在 0.21 里使用下面的仓库方式（APK 与仓库密钥相同，可直接信任）。
5. 浏览 → 源 → **Pixiv+ (ALL)**。

> 这台开发机没有 Android 设备/adb，所以“点安装 → 打开源 → 真机读图”这一步需要你在设备上确认；核心 API、解析和源层逻辑已用 JVM 运行时探针在现网验证（见 [`docs/TESTING.md`](docs/TESTING.md)）。

### 方式 B：使用原仓库（推荐，Mihon 0.21 可自动更新）

Pixiv+ 已并入原仓库，与 E-Hentai 共用同一把签名和仓库根目录的 [`index.min.json`](../index.min.json) / [`repo.json`](../repo.json) / [`index.v2.json`](../index.v2.json)。Mihon / Tachimanga 添加已有的仓库地址即可：

```
https://raw.githubusercontent.com/xixiwan/mihon-ehentai-extension/main/index.min.json
```

列表里会出现 `E-Hentai (1.4)`、`E-Hentai (1.6)`、`Pixiv+` 三条，安装 **Pixiv+**；图标在根 [`icon/eu.kanade.tachiyomi.extension.all.pixivplus.png`](../icon/eu.kanade.tachiyomi.extension.all.pixivplus.png)，APK 在根 [`apk/`](../apk/tachiyomi-all.pixiv-plus-v1.6.1.apk)。不需要再添加单独的 Pixiv 仓库。

仓库根目录的 `scripts/verify-repo.ps1` 会校验三条扩展的签名、包名、版本、扩展库、内容警告和索引一致性：

```powershell
# 在仓库根目录执行
pwsh -NoProfile -File scripts\verify-repo.ps1
```

## 构建

### 标准 Gradle（在线）

```powershell
cd pixiv
.\gradlew.bat :pixiv:assembleRelease
```

输出：`pixiv\pixiv\build\outputs\apk\release\tachiyomi-all.pixiv-plus-v1.6.1.apk`。
单元测试：`.\gradlew.bat :pixiv:testDebugUnitTest`。
工程使用 AGP 9.3.1（内置 Kotlin）/ Kotlin 2.4.10，依赖由 `compileOnly` 提供（extensions-lib 1.6 `6e0c96cea8`、okhttp、jsoup、coroutines、serialization-json 等），APK 不打包 app 已提供的库。

### 当前工作区的离线备用方案

本机网络慢且没有 Android 设备，[`pixiv/scripts/build-offline.ps1`](scripts/build-offline.ps1) 直接使用：

- 本工作区 `offline/libs` 与 `offline/build/extensions-lib-1.6.jar`（1.6 API）
- Gradle 9.7.0 自带的 Kotlin 2.4.0 编译器（`kotlin-compiler-embeddable` 等）
- Android SDK build-tools 36.0.0：aapt2 / d8 / zipalign / apksigner
- 仓库根 `keystore/debug.keystore`（本地文件、被 gitignore，不随开源仓库发布；与 E-Hentai 同一把 debug 证书）

```powershell
pwsh -NoProfile -File pixiv\scripts\build-offline.ps1
pwsh -NoProfile -File scripts\verify-repo.ps1
```

离线构建输出到 **仓库根** `apk/tachiyomi-all.pixiv-plus-v1.6.1.apk`（覆盖后请重跑 `scripts/verify-repo.ps1`）。D8 8.10 会对 Kotlin 2.4 metadata 输出重写 warning（脚本仅在该步骤失败时显示日志）；dex 生成与签名均成功，运行时探针也验证了生成的源码逻辑。标准 Gradle 的在线依赖下载在本机过慢，未完成本地验收；网络正常的机器可直接重跑上面的 Gradle 命令。推荐线上发布用标准 Gradle。

## 项目结构

```
pixiv/
├── pixiv/src/main/kotlin/.../pixivplus/
│   ├── PixivPlus.kt          主源：11 个目录入口、详情/章节/页面、网络与缓存
│   ├── PixivInterceptor.kt   UA / 双层 Cookie 边界 / Referer / 限流
│   ├── PixivPreferences.kt   偏好键、默认值与设置页面
│   ├── PixivFilters.kt       33 个控件的筛选面板
│   ├── PixivFilterOptions.kt 所有选项枚举与显示文案
│   ├── PixivFilterQuery.kt   SearchSpec / ArtworkFilter / URL 构建 / 日期范围
│   ├── AdaptivePager.kt      过滤后补满一页的自适应分页器
│   ├── PixivModels.kt        JSON DTO 解析 + 站点各端点的统一作品模型
│   ├── PixivMappings.kt      SManga/SChapter 映射与详情文案
│   ├── PixivTargets.kt       链接/快捷指令/账号/合集的引用解析
│   ├── PixivJson.kt          JSON 宽松读取、日期、HTML、API envelope 解析
│   ├── PixivSession.kt       PHPSESSID 提取、内置 WebView Cookie 读取、限流器
│   ├── PixivConstants.kt
│   └── PixivException.kt
├── pixiv/src/test/...         JUnit 单元测试（28 个，含真实响应夹具）
├── scripts/build-offline.ps1  当前工作区的离线构建（依赖未随仓库发布的 offline/）
└── docs/                     筛选说明、验证记录、发布说明
```

发布物在仓库根目录：`apk/tachiyomi-all.pixiv-plus-v1.6.1.apk`、`icon/eu.kanade.tachiyomi.extension.all.pixivplus.png`、`index*.json`、`repo.json`；仓库维护脚本为根 `scripts/verify-repo.ps1`。

## 验证现状（2026-12-26）

- **28 个 JUnit 测试全部通过**：模型解析、目标解析、筛选 URL、日期范围、错误输入、PHPSESSID 解析、自适应分页、user-search Next 数据；1.6.1 新增画师全集的独立身份/特殊说明/快捷指令测试。
- **1.6.0 基线现网验证**：36 项 API 冒烟检查 + 52 项源层运行时探针通过（搜索、排行榜、最新、画师作品、合集、相关推荐等；详见 [`docs/TESTING.md`](docs/TESTING.md)）。1.6.1 的画师全集复用了同一套已验证的作品/画师接口与章节映射。
- **1.6.1 构建/仓库校验**：离线构建成功（172,841 字节，SHA-256 见顶部）；根目录 `scripts/verify-repo.ps1` 对 E-Hentai 两条 + Pixiv+ 的签名/版本/索引一致性全部通过。
- **1.6.1 新增探针**：WebView PHPSESSID 回退、手动优先、同步写入、退出清理这 4 个本地运行时用例通过。画师全集的端到端网络探针在 1.6.1 构建后因本机到 `www.pixiv.net` 的连接超时未能完整重跑，需要你装上后在真机/网络恢复时确认；其构造/映射/描述已由单元测试覆盖。
- **未在现网验证的**：需要真实登录 Cookie 的收藏、关注、画师搜索、R-18 搜索/排行/发现；以及 Android 真机上的安装/加载/读图 UI、内置 WebView 的实际 CookieManager 读取（JVM 探针用了替身）。这些需要你在设备上确认。
- **没有 Android 设备**：`adb devices`/安装启动未做；JVM 运行时探针用的是 OkHttp+真实网络（1.6.0 基线）。

更详细的测试脚本、命令与未覆盖项见 [`docs/TESTING.md`](docs/TESTING.md)。

## 已知限制

1. **Ugoira** 仅显示首帧并在简介里解释；Mihon 没有逐帧动画的页面接口。小说也不支持（Mihon 是图片阅读器）。
2. **登录专属路径未在当前环境实测**（见上）；站点若改动收藏/关注/画师搜索的响应字段，可能需小修补。
3. **Premium 条件**（热门排序 `popular_*`、收藏数范围、最早收藏排序）Premium 账号才生效；普通账号下 pixiv 可能静默回退成最新排序，扩展在标签里标了“Premium”。UI 仍可填写。
4. **自适应筛选的性能**：每一页目标 48 条，会最多向后扫描 12 个服务端页（约 720 条）来填满。极严格的本地条件（例如“仅 1 页 + 指定作者 + 排除大量标签”）可能扫描较慢，12 页后仍无结果会提前结束这一页。
5. **画师主页 / 画师全集章节上限**：默认 300 部；可在设置改为 100/300/600/1200/全部（最多 100 个服务端页）。`全量` 对投稿几千部的画师会比较慢。
6. **画师搜索需要登录**：pixiv 把匿名 `/search/users` 重定向到登录页。扩展实现了登录后解析 `__NEXT_DATA__` 的 `userIds/userData.users`；若站点改版，这一项最先可能失效。
7. **排名 / 收藏等非本地筛选只在搜索模式生效**：日期、尺寸、工具、漫画语言、收藏数、仅原创、关键词匹配方式、排序不会在排行榜/收藏/关注等模式里再过滤；本地精确筛选（标签/作者/分级/AI/页数）除排行榜外会生效。
8. 站点可能改 HTML/JSON 字段；所有端点、正则、日期、分类集中在几个文件里，便于定位。
9. **画师全集的地址 `/artist-book/{uid}` 不是 pixiv 真实网页**，只用于 Mihon 识别独立条目；`getMangaUrl` 会映射回画师主页。其他阅读器/WebView 直接用该内部路径不会打开 pixiv 页面。
10. 本扩展是 **MIXED 内容**：不打开内容警告时可能在 Mihon 列表中看不到；R-18 依赖账号设置与所在地区法规。

## 许可

MIT，见 [`LICENSE`](LICENSE)。实现参考了公开的 pixiv 网页行为、keiyoushi 现有 Pixiv 扩展的功能范围与公开的网页 API 资料，未复制其完整代码；图标为本项目原创绘制。

