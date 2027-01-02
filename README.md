# Mihon 扩展仓库：E-Hentai & Pixiv+

一个 [Mihon](https://mihon.app)（Tachiyomi 分支）和 Tachimanga 的扩展仓库，包含两个源：

- **E-Hentai**：e-hentai.org / exhentai.org
- **[Pixiv+](pixiv/README.md)**：pixiv 插画、漫画、动图

## 安装

1. **设置 → 浏览 → 内容警告**：按需启用 **NSFW**（E-Hentai）和 **Mixed / 混合**（Pixiv+）。
2. **扩展 → 右上角 `+` → 添加仓库**（已添加过就刷新）：
   ```
   https://raw.githubusercontent.com/xixiwan/mihon-ehentai-extension/main/index.min.json
   ```
3. 在列表里安装你需要的扩展：

   | 扩展 | 适合 | 说明 |
   |---|---|---|
   | E-Hentai (1.4) | Tachimanga、旧 Tachiyomi 分支、Mihon | 经典 1.4 接口 |
   | E-Hentai (1.6) | Mihon 0.20+ / 0.21+ | 现代 1.6 接口 |
   | Pixiv+ (1.4) | Tachimanga、旧 Tachiyomi 分支、Mihon | 经典 1.4 接口，功能与 1.6 相同 |
   | Pixiv+ (1.6) | Mihon 0.20+ / 0.21+ | 推荐，最新版 |

   每个扩展选一个版本就行（推荐 1.6；旧应用不支持 1.6 时选 1.4）。两个版本的源 id 相同，切换后书库和设置保留。
4. **浏览 → 源**：看到 **E-Hentai (EN)** 和/或 **Pixiv+ (ALL)** 即可使用。

> 全部扩展的最低系统要求是 **Android 5.0（minSdk 21）**。

## E-Hentai

e-hentai.org / exhentai.org 漫画源，NSFW。

- 热门画廊、关键词 + 高级筛选搜索、画廊详情、章节阅读与下载
- 原图（需要登录 Cookie；失败自动回退标准图）
- 域名：`e-hentai.org`（默认）、`exhentai.org`（需要登录）、自定义镜像
- 标题语言、图片质量、预解析图片、请求间隔等设置
- 自动识别站点限流/配额并给出提示

**登录设置**：扩展设置 → 会员 ID（`ipb_member_id`）、密码哈希（`ipb_pass_hash`）、Ignéous Cookie（`igneous`）。

**提示**

- exhentai.org 必须填登录 Cookie；`e-hentai.org` 不登录也能看大部分内容。
- Tachimanga 请装 1.4 版；1.6 版只适用于支持 extensions-lib 1.6 的 Mihon 0.20+。
- 站点按 IP 限流，下载较多时把请求间隔调到 1–2 秒。

## Pixiv+

pixiv 插画、漫画、动图源，MIXED 内容（全年龄与 R-18 混合）。

- 9 种浏览方式：搜索、13 种排行榜、最新、画师作品、**画师全集**、关注动态、**关注画师**、收藏、合集
- 筛选面板只保留 8 个常用项：浏览方式、作品类型、关键词匹配、排序、内容分级、AI 作品、排除标签、排行榜类型
- 自动复用 Mihon 内置浏览器的 pixiv 登录
- 画师全集：把画师所有作品做成一张独立漫画，每部作品一话，与普通画师页、单作品条目互不冲突
- 贴画师主页链接时会同时列出画师的作品集条目和独立作品；普通搜索没结果时会自动查找同名画师
- 画师作品 / 画师全集都接受昵称、主页链接、UID 或 @账号（按昵称需登录）；画师全集填昵称会列出匹配的画师
- 关注画师：筛选里选「关注画师」，把你关注列表里的画师显示为画师全集条目
- 原图 / 1200px / 540px / 250px 图片质量
- 支持直接粘贴 pixiv 作品、画师、合集链接

**完整使用说明、登录方法、筛选和常见问题：[pixiv/README.md](pixiv/README.md)**

## 常见问题

**看不到某个扩展？**
检查它的内容警告是否已在 设置 → 浏览 → 内容警告 中启用（E-Hentai 要 NSFW，Pixiv+ 要 Mixed）。

**1.4 和 1.6 有什么区别？**
它们功能相同，只是兼容的扩展接口不同。Mihon 0.20+ 选 1.6；Tachimanga 或旧 Tachiyomi 选 1.4。同一扩展装一个版本即可。

**怎么更新？**
从本仓库安装的扩展会在扩展页提示更新；也可以手动下载 `apk/` 里的新版 APK 安装。

**有使用问题？**
Pixiv+ 相关问题先看 [Pixiv+ 常见问题](pixiv/README.md#常见问题)。其他问题欢迎在仓库的 Issues 反馈。

## 许可

MIT。e-hentai.org、exhentai.org、pixiv 均为其权利人的服务或商标；本项目不是它们或 Mihon 的官方产品。
