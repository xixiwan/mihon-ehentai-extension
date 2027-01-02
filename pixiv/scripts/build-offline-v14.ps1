#requires -Version 7
<#
.SYNOPSIS
  不联网构建 Pixiv+ 1.4 兼容版的 release APK（extensions-lib 1.4.4 / RxJava 1.3.8，Android SDK 与 Kotlin 2.4.0 编译器均使用本地文件）。

.NOTES
  这是为当前工作区准备的构建备用方案。标准 Gradle 工程仍然是 pixiv/ 本身：
      cd pixiv
      .\gradlew.bat :pixiv:assembleRelease

  离线脚本要求 D:\codes\ext-mihon-ehentai\offline\ 下已有：
    build\extensions-lib-1.6.jar
    libs\androidx-preference-stubs.jar, jsoup-1.22.2.jar, okhttp-jvm-5.4.0.jar,
         okio-jvm.jar, injekt-api.jar, injekt-core.jar, rxjava-1.3.8.jar
  以及 Gradle 9.7.0 安装包自带的 Kotlin 2.4.0 编译器（wrapper 缓存中）。
#>
$ErrorActionPreference = "Stop"

$projectRoot = Split-Path $PSScriptRoot -Parent
$workspaceRoot = Split-Path $projectRoot -Parent
$outApk = Join-Path $workspaceRoot "apk\tachiyomi-all.pixiv-plus-v1.4.5.apk"
$work = Join-Path $projectRoot "build\offline-v14"
$classesDir = Join-Path $work "classes"

function Fail([string]$message) { throw $message }

$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME }
       elseif ($env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT }
       else { $null }
if (-not $sdk) {
    $localProps = Join-Path $projectRoot "local.properties"
    if (Test-Path $localProps) {
        $line = Get-Content $localProps | Where-Object { $_ -match '^sdk\.dir=' } | Select-Object -First 1
        if ($line) {
            $sdk = ($line -replace '^sdk\.dir=', '') -replace '\\\\', '\' -replace '\\:', ':'
        }
    }
}
if (-not $sdk -or -not (Test-Path $sdk)) { Fail "找不到 Android SDK。请设置 ANDROID_HOME。" }

$buildTools = Get-ChildItem (Join-Path $sdk "build-tools") -Directory |
    Sort-Object { [version]$_.Name } -Descending | Select-Object -First 1
if (-not $buildTools) { Fail "找不到 Android build-tools。" }
$bt = $buildTools.FullName
$androidJar = Join-Path $sdk "platforms\android-36\android.jar"
$d8 = Join-Path $bt "d8.bat"
$aapt2 = Join-Path $bt "aapt2.exe"
$zipalign = Join-Path $bt "zipalign.exe"
$apksigner = Join-Path $bt "apksigner.bat"
$jar = (Get-Command jar -ErrorAction SilentlyContinue).Source
$java = (Get-Command java -ErrorAction SilentlyContinue).Source
foreach ($tool in @($androidJar, $d8, $aapt2, $zipalign, $apksigner)) {
    if (-not (Test-Path $tool)) { Fail "缺少 Android 构建工具：$tool" }
}

$offline = Join-Path $workspaceRoot "offline"
$libs = Join-Path $offline "libs"
$apiJar = Join-Path $libs "extlib-1.4.4.jar"
if (-not (Test-Path $apiJar)) { Fail "缺少 $apiJar（extensions-lib 1.4.4）。" }
$depFiles = @(
    "androidx-preference-stubs.jar", "jsoup-1.22.2.jar", "okhttp-jvm-5.4.0.jar",
    "okio-jvm.jar", "injekt-api.jar", "injekt-core.jar", "rxjava-1.3.8.jar"
) | ForEach-Object { Join-Path $libs $_ }
foreach ($file in $depFiles) { if (-not (Test-Path $file)) { Fail "缺少 $file" } }

# Kotlin 2.4.0 compiler + coroutines/serialization/stdlib bundled with Gradle 9.7.0.
$gradleHome = if ($env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME } else { Join-Path $env:USERPROFILE ".gradle" }
$compilerJar = Get-ChildItem (Join-Path $gradleHome "wrapper\dists") -Recurse -Filter "kotlin-compiler-embeddable-2.4.0.jar" -File -ErrorAction SilentlyContinue |
    Select-Object -First 1
if (-not $compilerJar) {
    Fail "找不到 Gradle 9.7.0 自带的 Kotlin 2.4.0 编译器。先运行一次 .\gradlew.bat --version，或改用标准 Gradle 构建。"
}
$compilerLib = $compilerJar.Directory.FullName
$runtimeLibs = @(
    "kotlinx-coroutines-core-jvm-1.10.2.jar",
    "kotlinx-serialization-core-jvm-1.11.0.jar",
    "kotlinx-serialization-json-jvm-1.11.0.jar",
    "kotlin-stdlib-2.4.0.jar"
) | ForEach-Object {
    $path = Join-Path $compilerLib $_
    if (-not (Test-Path $path)) { Fail "Gradle 自带库缺失：$path" }
    $path
}

if (Test-Path $work) { Remove-Item -Recurse -Force $work }
New-Item -ItemType Directory -Force -Path $classesDir, $work | Out-Null

Write-Host "== 1/6 编译 Kotlin（Pixiv+ · extensions-lib 1.4 兼容版） =="
$shared = Get-ChildItem (Join-Path $projectRoot "pixiv\src\main\kotlin") -Recurse -Filter *.kt -File |
    Where-Object { $_.FullName -notmatch '[\\/]pixivplus[\\/]PixivPlus\.kt$' } | ForEach-Object FullName
$own = Get-ChildItem (Join-Path $projectRoot "pixiv-v14\src\main\kotlin") -Recurse -Filter *.kt -File |
    ForEach-Object FullName
$sources = @($shared) + @($own)
$compileCp = (@($androidJar, $apiJar) + $depFiles + $runtimeLibs) -join ";"
& java -cp (Join-Path $compilerLib "*") org.jetbrains.kotlin.cli.jvm.K2JVMCompiler `
    -no-stdlib -no-reflect -jvm-target 17 -classpath $compileCp -d $classesDir @sources
if ($LASTEXITCODE -ne 0) { Fail "Kotlin 编译失败。" }

Write-Host "== 2/6 D8 → classes.dex =="
& $jar cf (Join-Path $work "classes.jar") -C $classesDir .
if ($LASTEXITCODE -ne 0) { Fail "jar 打包失败。" }
$d8Output = & $d8 --release --min-api 21 --lib $androidJar --output $work (Join-Path $work "classes.jar") 2>&1
if ($LASTEXITCODE -ne 0) { $d8Output; Fail "D8 失败。" }
$dex = Join-Path $work "classes.dex"
Write-Host ("classes.dex : {0:N0} 字节" -f (Get-Item $dex).Length)

Write-Host "== 3/6 aapt2 资源与清单 =="
$pkg = "eu.kanade.tachiyomi.extension.all.pixivplus.v14"
$manifest = [IO.File]::ReadAllText((Join-Path $projectRoot "pixiv-v14\src\main\AndroidManifest.xml"))
$anchor = '<manifest xmlns:android="http://schemas.android.com/apk/res/android">'
if (-not $manifest.Contains($anchor)) { Fail "清单缺少 manifest 锚点。" }
$manifest = $manifest.Replace($anchor, '<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="' + $pkg + '">')
[IO.File]::WriteAllText((Join-Path $work "AndroidManifest.xml"), $manifest, (New-Object System.Text.UTF8Encoding($false)))
& $aapt2 compile --dir (Join-Path $projectRoot "pixiv\src\main\res") -o (Join-Path $work "res.zip")
if ($LASTEXITCODE -ne 0) { Fail "aapt2 compile 失败。" }
& $aapt2 link -o (Join-Path $work "base.apk") -I $androidJar `
    --manifest (Join-Path $work "AndroidManifest.xml") (Join-Path $work "res.zip") `
    --min-sdk-version 21 --target-sdk-version 36 --version-code 7 --version-name "1.4.5"
if ($LASTEXITCODE -ne 0) { Fail "aapt2 link 失败。" }

Write-Host "== 4/6 组装 APK =="
Add-Type -AssemblyName System.IO.Compression.FileSystem
Copy-Item (Join-Path $work "base.apk") (Join-Path $work "unsigned.apk") -Force
$zip = [IO.Compression.ZipFile]::Open((Join-Path $work "unsigned.apk"), "Update")
[IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, $dex, "classes.dex", [IO.Compression.CompressionLevel]::Optimal) | Out-Null
$zip.Dispose()
& $zipalign -p -f 4 (Join-Path $work "unsigned.apk") (Join-Path $work "aligned.apk")
if ($LASTEXITCODE -ne 0) { Fail "zipalign 失败。" }

Write-Host "== 5/6 签名 =="
$keystore = Join-Path $projectRoot "keystore\debug.keystore"
if (-not (Test-Path $keystore)) { $keystore = Join-Path $workspaceRoot "keystore\debug.keystore" }
if (-not (Test-Path $keystore)) { Fail "找不到 debug.keystore（pixiv\keystore 或工作区根目录 keystore）。" }
$signed = Join-Path $work "signed.apk"
& $apksigner sign --ks $keystore --ks-pass pass:android --key-pass pass:android `
    --ks-key-alias androiddebugkey --v1-signing-enabled true --v2-signing-enabled true `
    --v3-signing-enabled false --v4-signing-enabled false --out $signed (Join-Path $work "aligned.apk")
if ($LASTEXITCODE -ne 0) { Fail "apksigner 失败。" }
New-Item -ItemType Directory -Force -Path (Split-Path $outApk -Parent) | Out-Null
Copy-Item $signed $outApk -Force

Write-Host "== 6/6 验证 =="
& $apksigner verify -v --print-certs $outApk | Select-String "Verified using v[12] scheme|certificate SHA-256"
if ($LASTEXITCODE -ne 0) { Fail "APK 签名校验失败。" }
$sha = (Get-FileHash $outApk -Algorithm SHA256).Hash.ToLowerInvariant()
$size = (Get-Item $outApk).Length
Write-Host "APK : $outApk"
Write-Host "大小: $size 字节"
Write-Host "SHA-256: $sha"










