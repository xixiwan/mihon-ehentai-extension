# 验证记录

日期：2026-12-26（Asia/Shanghai）。环境：Windows 11，JDK 25，Android SDK 36 / build-tools 36.0.0，Gradle 9.7.0（Kotlin 2.4.0 编译器）。

## 已执行并通过

| 验证 | 内容 | 结果 |
|---|---|---|
| JUnit 单元测试 | **31 个测试**：真实 API 响应夹具解析（桌面/触屏/排行榜/详情/合集/用户/页面/Ugoira/画师搜索 Next 数据与 JSON 用户搜索、关注画师 JSON）、目标与快捷指令、画师选择器、PHPSESSID 解析、筛选规范与 URL、日期范围与错误输入、自适应分页、画师全集的独立身份、画师缓存 JSON 往返 | **31/31 通过** |
| 现网 API 冒烟探针 | 36 项：默认搜索 1/2 页、illustrations 端点、AI 排除、安全分级、宽度、日期、排行榜、最新三类、画师作品、96 部合集游标、相关推荐 init + `illust_ids[]` 编码、发现、页面、Ugoira、pixiv.me、匿名画师搜索重定向 | **36/36 通过** |
| 源层现网运行时探针（1.6.0 基线） | 52 项：在 JVM 中用最小 `Application` / `NetworkHelper` 替身注册 Injekt，实际调用 `PixivPlus` 的 `getPopularManga` / `getLatestUpdates` / `getSearchManga`（当时 10 种模式）/ `getMangaUpdate` / `getPageList` / `imageRequest`；覆盖直达、筛选、分页、画师/合集详情、多图、Ugoira 首帧、未登录门禁等 | **52/52 通过** |
| 1.6.1 增量本地运行时用例 | 内置 WebView PHPSESSID 自动回退、手动设置优先、同步写入偏好、退出后无会话 | **4/4 通过** |
| 1.6.1 画师全集端到端网络探针 | 计划覆盖筛选方式、直达、独立详情、29 话章节、互不覆盖；在 1.6.1 构建后本机到 `www.pixiv.net` 连接超时，探针未完成 | **未完成（网络超时）**；身份/映射/特殊说明由 JUnit 覆盖 |
| 仓库元数据校验 | 根 `scripts/verify-repo.ps1`：E-Hentai 两条 + Pixiv+ 两条的签名、包名、版本、`minSdk=21`、`extensionLib`、`contentWarning`（NSFW/MIXED）、`nsfw=1`、源 id、两套旧/新索引与图标 | **全部通过** |
| 离线构建（1.6.6 / 1.4.5） | `pixiv/scripts/build-offline.ps1` 与 `build-offline-v14.ps1`（从仓库根运行）：Kotlin 2.4.0 编译 → jar → D8（min-api 21）→ aapt2 → zipalign → apksigner（v1+v2）；**全程不联网下载** | **成功**；1.6.6：176,937 字节，SHA-256 `3675d5e3…0bb1f9`；1.4.5：181,033 字节，SHA-256 `c4a28f30…d8652b`；证书 `cf46498d…0cb044` |
| 1.4 兼容版 API 检查 | `extensions-lib 1.4.4` 编译；清单 `minSdk=21`、`extensionLib=1.4`、version `1.4.5/7`、包名 `...pixivplus.v14`；1.4 DEX 中 `SMangaUpdate` / `getSourcePreferences` 等 1.6-only 引用数量为 0 | **通过** |
| 标准 Gradle 构建（在线） | 依赖需从 Maven / Google 下载，本机下载过慢，已中止；未作为验收依据 | 未完成 |

### 测试夹具

`pixiv/pixiv/src/test/resources/` 下的 JSON 是从 2026-12-26 现网公开接口响应中抽取/裁剪的字段样本：作品详情、搜索结果行（桌面/触屏）、排行榜行、页面列表、用户详情、合集信息与内容、发现行、Ugoira meta。没有包含任何登录 Cookie 或账号私有数据。

### 标准 Gradle

`pixiv/` 是完整 Android library 工程：`gradlew.bat :pixiv:assembleRelease` / `:pixiv:testDebugUnitTest`。
本机访问 Maven / Google 很慢，在线构建的依赖下载在验收时被中止，**没有把“Gradle 构建成功”当作已验证事实**；交付的 APK 由 `pixiv/scripts/build-offline.ps1` 编译同一套源码产出。网络正常的机器可以直接重跑上述命令。

## 1.6.1 变更的验证边界

- **内置浏览器 Cookie**：单元测试与本地运行时替身证明 `activeSessionId` 会优先使用手动 PHPSESSID，没有手动设置时读取 WebView 的 PHPSESSID；同步操作会写入偏好；两者都没有时 `hasSession=false`。真实 Android `CookieManager` 的读取尚未在设备上验证（JVM 运行时用的是同形状替身），需要你在 Mihon 里登录后确认设置页的同步提示与收藏/R-18 是否通过。
- **画师全集**：已通过单元测试验证 `/artist-book/{uid}` 地址、标题 `画师全集 · …`、简介开头的 `【画师全集 · 独立条目】` 以及「互不覆盖、互不冲突」说明；`artistbook:` 快捷指令与内部 URL 解析也通过。实际网络上的 `getSearchManga` 画师全集入口与 `getMangaUpdate` 章节列表复用已验证的 `fetchUser` / `fetchAllUserWorks` / 章节映射，但 1.6.1 的这一条端到端路径因网络超时没有完整重跑。
- **1.4 兼容版**：`Pixiv+ (1.4)` 与 1.6 版共用同一份 `PixivCore`，只在入口用 `Observable.fromCallable { runBlocking { … } }.subscribeOn(Schedulers.io())` 包装；能针对 extensions-lib 1.4.4 编译并签名。**没有在真实 Tachimanga / 旧 Tachiyomi 设备上启动验证**；1.4 运行时兼容性需真机确认。

## 1.6.2 / 1.4.1（搜索修复与筛选精简）

- **画师昵称搜索**：新增 `/ajax/search/users` JSON 解析（`users` / `page.userIds`），失败时回退到原网页 `__NEXT_DATA__`；两个解析器都有合成 JSON/HTML 测试（包括缺少 `userId` 的用户对象）。当前环境没有可用的真实 PHPSESSID，**未对登录后的该 JSON 接口做现网验证**，需要已在 Mihon 登录的用户实测。
- **画师主页链接**：默认搜索现在返回「画师作品集」条目 + 该画师的独立作品（翻页继续加载）。已用 JVM 直接调用 `PixivCore.getSearchManga` 对公开画师 `https://www.pixiv.net/users/77563167` 实测：第 1 页 49 条（1 个 `/users/77563167` 画师条目 + 48 个 `/artworks/…` 独立作品），`hasNext=true`；第 2 页 48 条独立作品。**未在真机验证**。普通搜索无作品且已登录时会回退到画师昵称搜索，这条路径无真实登录态，**未做现网验证**；构建通过。
- **筛选面板**：精简为 8 个控件、无顶部介绍/分隔线；相关 UI 结构测试已更新，28 个单元测试全部通过。

## 1.6.3 / 1.4.2（画师输入统一）

- 「画师作品」「搜索画师」「画师全集」统一支持昵称、主页链接、UID、@账号：新增 `isExplicitUserSelector` 区分明确用户选择器与普通昵称；纯文本优先按昵称查（已登录时），失败后再试 pixiv.me 账号解析；明确链接/UID 直接解析。
- 单元测试 29/29 通过（新增选择器区分测试）。这些昵称解析路径需要真实登录态，**未做现网验证**；公开画师主页链接的默认搜索结果已在前一轮实测。

## 1.6.4 / 1.4.3（浏览方式精简）

- 浏览方式从 11 个减到 8 个：删除发现推荐、相关推荐；搜索画师合并进画师全集。单元测试断言了新的 8 个枚举值。
- 画师全集填昵称时返回昵称匹配的多个画师全集条目；直接填链接/UID/@账号仍返回单个画师全集。普通搜索无作品时的画师回退现在也映射为画师全集条目。
- 发现推荐、相关推荐的实现和状态字段已从 `PixivCore` 删除。29 个单元测试通过，两个 APK 离线构建并过仓库校验；昵称搜索仍需真实登录态，**未做现网验证**。

## 1.6.5 / 1.4.4（画师全集简介清理）

- 删除 `buildArtistBookDescription` 的长篇「独立条目」说明；初始条目和详情刷新都改用 `buildUserDescription`（画师自己的简介 + 公开资料）。
- 画师章节列表加入本地 SharedPreferences 缓存（`ArtistWorksCache` JSON）与增量刷新：2 分钟内直接使用缓存；否则只抓最新页直到遇到已缓存作品；每周一次全量校准；修改「画师主页最多加载作品数」会使缓存失效。
- 用假 SharedPreferences + 真实 `PixivCore` 对公开画师 77563167 做 JVM 实测（测试客户端不带 500ms 限流拦截器）：首次全量 12 个请求 / 11.2 秒；紧接着再取 1 个请求 / 0.32 秒；把 `updatedAtMs` 改成 3 分钟前后做增量刷新 2 个请求 / 2.14 秒（含画师资料请求）。
- 30 个单元测试通过（含缓存 JSON 往返），两个 APK 离线构建并过仓库校验；`versionCode` 仅内部提升（1.6.5: 7，1.4.4: 6），版本名和 Release 标签不变。

## 1.6.6 / 1.4.5（关注画师）

- 浏览方式新增「关注画师（画师全集，需登录）」：使用当前登录用户的 UID 调 `/ajax/user/{uid}/following?offset=…&limit=12&rest=show`，把返回的 `users` 映射为 `/artist-book/{uid}` 画师全集条目，`total` 决定是否还有下一页。`parseUser` 补充读取 `userComment`。
- 用假 SharedPreferences + 假 HTTP 传输在 JVM 里验证了 `PixivCore.getSearchManga`：第一页 `offset=0&limit=12&rest=show` 返回 2 个画师全集条目且 `hasNext=true`，第二页请求 `offset=12` 返回 1 个条目且 `hasNext=false`，映射 URL 为 `/artist-book/101` 等；**没有真实关注账号，未对登录后的线上响应做实测**。
- 31 个单元测试通过；两个 APK 离线构建并过仓库校验（1.6.6: versionCode 8，1.4.5: versionCode 7）。

## 未在现网验证（缺少登录 Cookie / Android 设备）

1. **登录专属模式**：用户收藏、关注动态、画师搜索、R-18 搜索/排行/发现。环境里没有可用的 PHPSESSID，所以不能拿真实账号试这些分支；代码按 2026-12-26 现网网页接口与公开 API 返回值形状实现：
   - 收藏：`/ajax/user/{uid}/illusts/bookmarks`，参数 `tag`、`offset`、`limit=48`、`rest`、`order`、`mode=all`、`lang=zh`（2026-06 起 `order` / `mode` 必须带）。
   - 关注：`/ajax/follow_latest/illust?p=&mode=all&lang=zh`，读 `body.thumbnails.illust` 和 `body.page.isLastPage`。
   - 发现（登录）：`/ajax/discovery/artworks?mode=&limit=60&lang=zh`，读 `body.thumbnails.illust`；失败且非 R-18 回退旧接口。
   - 画师搜索（登录）：`/search/users?nick=&s_mode=s_usr&i=1&comment=&p=&lang=zh`，解析 `script#__NEXT_DATA__` → `props.pageProps.userIds` / `userData.users`（上游 2026 版同款结构）。
   - 登录后当前用户 ID：优先取 PHPSESSID 的 `<数字>_` 前缀，否则读取首页 `__NEXT_DATA__` 的 `userData.self.id`。
2. **Android 真机 / 模拟器**：没有 adb 设备，未执行实际安装、Mihon 扩展加载、书库、阅读 UI、封面加载、下载管理。JVM 运行时探针覆盖了源的方法逻辑（包括 `imageRequest` 的 Referer），但没有覆盖 Android 的 SharedPreferences/PreferenceScreen 界面、mihon 图片解码器和进程生命周期。
3. **Premium 专属**：热门排序、收藏数范围、最早收藏排序只有 Premium 账号才由 pixiv 生效；未用 Premium 账号测试。
4. **Ugoira 动画**：未实现也无法在 Mihon 中播放；只验证了首帧 URL 与简介说明。

## 复现命令

```powershell
# 标准工程（在线依赖）
cd pixiv
.\gradlew.bat :pixiv:testDebugUnitTest
.\gradlew.bat :pixiv:assembleRelease

# 回到仓库根目录；当前工作区离线构建与仓库校验（均不下载依赖）
cd ..
pwsh -NoProfile -File pixiv\scripts\build-offline.ps1
pwsh -NoProfile -File scripts\verify-repo.ps1
```

开发时使用的现网探针、JVM 运行时 shim、API 样本采集脚本位于工作区 `tools/pixiv-toolchain/`（被 `.gitignore` 忽略，不随仓库发布）。它们不是运行插件的依赖。

## 运行探针时确认的现网行为（2026-12-26）

- 搜索 `illustManga.data` 60 条；`ai_type=1` 让结果 `aiType` 全为 1，`total` 从 619032 降到 590829。
- `illustrations` 端点 `type=illust` 的结果 `illustType` 全为 0；`type=ugoira` 返回 `illustType=2` 的动图行。
- `mode=safe` 结果全 `xRestrict=0`；`wlt=1000` 全 `width>=1000`；`ratio=-0.5/0/0.5` 分别对应竖图/方图/横图。
- 未登录时 `popular_d` 排序与 `date_d` 的首页相同，`blt` 不改变总数 → 所以 UI 标注为 Premium。
- 排行榜单页 48 行左右（不是固定 50），`next` 控制是否还有下一页。
- 最新三类 `type=illust|manga|ugoira` 各 15 条、`lastPage=10`；**p=11 仍返回 15 条（末页重复）**，所以扩展必须缓存 `lastPage`，否则会无限重复。
- 画师 30612000：`p=1` 18 条、`p=2` 11 条、`p=3` 空、`lastPage=2`。
- 合集 239846：96 部作品，`series_content?last_order=0` 一次返回 96 条，`content_order` 1..96；扩展按真实最小 order 作为下一页游标，不会重复/漏。
- 相关推荐 init：`illusts=48`、`nextIds=129`；`illust_ids[]=...` 以重复 query key 形式可用，返回 20 条；`illust_ids=...` 逗号拼接会 400。
- 匿名访问 `https://www.pixiv.net/search/users` 会被 302 到 `/?return_to=...`；所以画师搜索必须登录，代码里检测最终路径并报错。
- `https://pixiv.me/mikapikazo` 301 到 `https://www.pixiv.net/users/96306118`。
- 图片 CDN 在当前网络对 curl/PowerShell 有连接超时，未能在本机拉取实际图片字节；已验证生成的是带 `Referer: https://www.pixiv.net/` 的正确 `i.pximg.net` URL，Android 上的加载需要真机确认。
