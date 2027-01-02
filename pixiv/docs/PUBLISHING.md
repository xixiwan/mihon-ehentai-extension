# 发布与仓库维护

Pixiv+ 已经和 E-Hentai 一起放在原仓库根目录。**不再有独立的 `pixiv/index*.json` 或 `pixiv/repo.json`**：

| 文件 | 位置 | 内容 |
|---|---|---|
| 旧索引 | 根 `index.min.json`（数组）、根 `index.json` | E-Hentai 1.4.7、E-Hentai 1.6.0、Pixiv+ 1.4.5、Pixiv+ 1.6.6 |
| 新索引 | 根 `index.v2.json` | 四条扩展（E-Hentai ×2、Pixiv+ ×2）；Pixiv+ 的关键字段见下 |
| 仓库描述 | 根 `repo.json` | `index_v2`、展示名、签名证书指纹 |
| APK | 根 `apk/tachiyomi-all.pixiv-plus-v1.6.6.apk`（1.6 版） | 与 E-Hentai 的 APK 放在一起，遵守旧客户端 `apk/<文件名>` 约定 |
| APK | 根 `apk/tachiyomi-all.pixiv-plus-v1.4.5.apk`（1.4 版） | 兼容 Tachimanga / 旧分支 |
| 图标 | 根 `icon/eu.kanade.tachiyomi.extension.all.pixivplus.png` 与 `...pixivplus.v14.png` | 两个包名各一份同款图标 |

所有 URL 使用 `https://raw.githubusercontent.com/xixiwan/mihon-ehentai-extension/main/...`。
仓库地址不变：`https://raw.githubusercontent.com/xixiwan/mihon-ehentai-extension/main/index.min.json`。

## 1. 构建 APK

任选一种（**离线脚本不联网下载**）：

```powershell
# 方式一：当前工作区的离线构建（只读取本地编译器 / SDK / offline 库）
pwsh -NoProfile -File pixiv\scripts\build-offline.ps1
pwsh -NoProfile -File pixiv\scripts\build-offline-v14.ps1

# 方式二：标准 Gradle（需要访问 Maven / Google；本机在线下载很慢，未作为验收依据）
cd pixiv
.\gradlew.bat :pixiv:assembleRelease
cd ..
```

两个离线脚本分别写出根 `apk/tachiyomi-all.pixiv-plus-v1.6.6.apk` 和 `apk/tachiyomi-all.pixiv-plus-v1.4.5.apk`；Gradle 的 `:pixiv-v14:assembleRelease` / `:pixiv:assembleRelease` 输出需要你拷到根 `apk/`（或改 `outputFileName` / 脚本）。所有方式都用同一把本地 debug 密钥签名（仓库根 `keystore/debug.keystore`，不随 git 发布）：

- 证书 SHA-256：`cf46498d7bf8b712d57b07864dbf46edd42fb5a74da7f5945fc75003620cb044`
- 密码 / alias：`android` / `androiddebugkey`

公开仓库不提交 `keystore/`；外部贡献者用 Gradle 默认 debug 签名构建自己测试即可。发布方必须用与仓库原签名相同的 key，否则 `index.v2.json.signingKey` 校验和 Mihon 信任都会失败。**不要为了“换 key”而改签名指纹：会导致已有用户无法更新/需要重新信任。**

## 2. 更新索引

索引不再由脚本重新生成，直接维护根目录 JSON：

- `index.v2.json` → `extensionList.extensions[]` 找到 `packageName == "eu.kanade.tachiyomi.extension.all.pixivplus"`（1.6）或 `...pixivplus.v14`（1.4）的条目，更新 `versionCode` / `versionName` / `resources.apkUrl` / `iconUrl`。
- `index.min.json` 与 `index.json` → 同样的 `pkg` 条目，更新 `code` / `version` / `apk`。
- 保持 E-Hentai 的两条条目和 `signingKey` 不变。`index.v2.json` 顶部 `name` / `badgeLabel` 和 `repo.json.meta.name` 是仓库展示名（当前 `E-Hentai & Pixiv+`）。
- 旧版 APK 可以继续留在根 `apk/` 作归档；索引只列最新版。

Pixiv+ 在 `index.v2.json` 的关键字段：

```json
{
  "name": "Pixiv+ (1.6)",
  "packageName": "eu.kanade.tachiyomi.extension.all.pixivplus",
  "resources": {
    "apkUrl": "https://raw.githubusercontent.com/xixiwan/mihon-ehentai-extension/main/apk/tachiyomi-all.pixiv-plus-v1.6.6.apk",
    "iconUrl": "https://raw.githubusercontent.com/xixiwan/mihon-ehentai-extension/main/icon/eu.kanade.tachiyomi.extension.all.pixivplus.png"
  },
  "extensionLib": "1.6",
  "versionCode": 8,
  "versionName": "1.6.6",
  "contentWarning": "CONTENT_WARNING_MIXED",
  "sources": [
    {
      "id": 3247493766528330448,
      "name": "Pixiv+ (1.6)",
      "language": "all",
      "homeUrl": "https://www.pixiv.net"
    }
  ]
}
```

1.4 兼容版条目：`packageName = "eu.kanade.tachiyomi.extension.all.pixivplus.v14"`、`extensionLib = "1.4"`、`versionCode = 7`、`versionName = "1.4.5"`、`apkUrl = .../apk/tachiyomi-all.pixiv-plus-v1.4.5.apk`、`iconUrl = .../icon/eu.kanade.tachiyomi.extension.all.pixivplus.v14.png`，source id 同为 `3247493766528330448`。两个版本共用同一套核心逻辑。

源 id 的生成规则与 `HttpSource.generateId` 相同：`md5("pixiv+/all/1")` 前 8 字节并清除最高位 = `3247493766528330448`。不要改 `name` / `lang` / `versionId`，否则书库条目会断链。

## 3. 校验

```powershell
# 在仓库根目录执行；同时校验 E-Hentai (1.4/1.6) 与 Pixiv+
pwsh -NoProfile -File scripts\verify-repo.ps1
```

它会校验：

- 四个 APK（E-Hentai 1.4/1.6、Pixiv+ 1.4/1.6）的签名都等于根 `index.v2.json.signingKey` 和 `repo.json.meta.signingKeyFingerprint`；
- 包名、versionCode、versionName、`minSdk=21`、`tachiyomix.extensionLib`、`tachiyomix.contentWarning`（NSFW=2 / MIXED=1）、`nsfw=1`；
- `index.min.json` / `index.json` 与 `index.v2.json` 条数、包名、版本、source id 对得上；
- 根 `icon/` 中对应图标存在、所有 `apkUrl` 同属一个 BaseUrl，且 `repo.json.index_v2` 指向该 BaseUrl 的 `index.v2.json`。

## 4. 发布前清单

- [ ] 用同一把已发布密钥重新签名 APK，并复制到根 `apk/`。
- [ ] 更新根 `index.min.json`、`index.json`、`index.v2.json`，必要时 `repo.json`。
- [ ] `scripts/verify-repo.ps1` 全部通过。
- [ ] `git status` 里没有 `keystore/`、`offline/`、`tools/`、Cookie、`build/` 等本地/敏感文件。
- [ ] 推送到 `xixiwan/mihon-ehentai-extension` 的 `main` 分支后，确认 raw URL 的 `index.min.json` 与 APK 返回 200。
- [ ] 在 Mihon 0.21 里刷新/添加原仓库，安装/更新 Pixiv+；启用 Mixed 内容警告，确认源出现 `Pixiv+ (ALL)`。
- [ ] 真机验证新版本的内置浏览器 Cookie 同步、画师全集条目与图片加载。

## 5. 升级版本

1. 修改 `pixiv/pixiv/build.gradle.kts`（1.6 版）：`versionCode` 加 1，`versionName` 保持 `1.6.x` 前缀（例如 `1.6.7`）；同步改 `pixiv/scripts/build-offline.ps1` 里的版本、versionCode 与 APK 文件名。1.4 版对应 `pixiv/pixiv-v14/build.gradle.kts`、`pixiv/scripts/build-offline-v14.ps1`（版本名保持 `1.4.x`）。
2. 重新签名构建对应版本，放到根 `apk/`。
3. 按上面“更新索引”改根目录三个 JSON。
4. 运行 `scripts\verify-repo.ps1`，再按发布清单推送。






