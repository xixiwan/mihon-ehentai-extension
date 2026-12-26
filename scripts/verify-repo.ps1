#requires -Version 7
<#
.SYNOPSIS
  Verify every APK listed by this repository against repo.json / index.v2.json / index.min.json.
.DESCRIPTION
  Checks signing certificate, package name, versionCode, versionName, extensions-lib,
  content warning, icon presence, source id, legacy index parity and repo URL wiring.
  Requires Android build-tools (aapt2, apksigner) through ANDROID_HOME / ANDROID_SDK_ROOT.
#>
$ErrorActionPreference = "Stop"
$repoRoot = Split-Path $PSScriptRoot -Parent
$failures = [System.Collections.Generic.List[string]]::new()
function Fail([string]$message) { $failures.Add($message); Write-Host "  FAIL  $message" -ForegroundColor Red }
function Ok([string]$message) { Write-Host "  ok    $message" -ForegroundColor Green }

$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } elseif ($env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT } else { $null }
if (-not $sdk) {
    $props = Join-Path $repoRoot "local.properties"
    if (Test-Path $props) {
        $line = Get-Content $props | Where-Object { $_ -match '^sdk\.dir=' } | Select-Object -First 1
        if ($line) { $sdk = ($line -replace '^sdk\.dir=', '') -replace '\\\\', '\' -replace '\\:', ':' }
    }
}
if (-not $sdk -or -not (Test-Path $sdk)) { throw "找不到 Android SDK，请设置 ANDROID_HOME。" }
$bt = (Get-ChildItem (Join-Path $sdk "build-tools") -Directory | Sort-Object { [version]$_.Name } -Descending | Select-Object -First 1).FullName
$aapt2 = Join-Path $bt "aapt2.exe"
$apksigner = Join-Path $bt "apksigner.bat"

$v2 = Get-Content (Join-Path $repoRoot "index.v2.json") -Raw | ConvertFrom-Json
$repo = Get-Content (Join-Path $repoRoot "repo.json") -Raw | ConvertFrom-Json
$legacy = @(Get-Content (Join-Path $repoRoot "index.min.json") -Raw | ConvertFrom-Json)
$legacyPretty = @(Get-Content (Join-Path $repoRoot "index.json") -Raw | ConvertFrom-Json)
$fingerprint = [string]$v2.signingKey
$extensions = @($v2.extensionList.extensions)

Write-Host "`n=== signing key & repo link ==="
if ($fingerprint -notmatch '^[0-9a-f]{64}$') { Fail "index.v2.json signingKey 不是 64 位小写十六进制" }
else { Ok "index.v2.json signingKey = $fingerprint" }
if ($repo.meta.signingKeyFingerprint -ne $fingerprint) { Fail "repo.json meta.signingKeyFingerprint 与 index.v2.json 不一致" }
else { Ok "repo.json meta.signingKeyFingerprint 一致" }
if ($extensions.Count -eq 0) { Fail "index.v2.json 没有任何扩展" }
if ($legacy.Count -eq 0) { Fail "index.min.json 为空" }

function Get-ApkSignatures([string]$apk) {
    $out = & $apksigner verify -v --print-certs $apk 2>&1
    if ($LASTEXITCODE -ne 0) { throw "apksigner 验证失败：$apk" }
    return @($out | Select-String -Pattern 'certificate SHA-256 digest: ([0-9a-f]+)' |
        ForEach-Object { $_.Matches[0].Groups[1].Value })
}

function Get-ApkPackage([string]$apk) {
    $badging = & $aapt2 dump badging $apk
    $line = $badging | Where-Object { $_ -match "^package: name=" } | Select-Object -First 1
    if (-not $line) { throw "无法读取包信息：$apk" }
    $sdkLine = $badging | Where-Object { $_ -match '^minSdkVersion:' } | Select-Object -First 1
    return [pscustomobject]@{
        pkg = [regex]::Match($line, "name='([^']+)'").Groups[1].Value
        versionCode = [long][regex]::Match($line, "versionCode='(\d+)'").Groups[1].Value
        versionName = [regex]::Match($line, "versionName='([^']*)'").Groups[1].Value
        minSdk = [int][regex]::Match([string]$sdkLine, "minSdkVersion:'(\d+)'").Groups[1].Value
    }
}

function Get-ApkMetaValue([string]$apk, [string]$name) {
    $tree = & $aapt2 dump xmltree --file AndroidManifest.xml $apk
    for ($i = 0; $i -lt $tree.Count; $i++) {
        if ($tree[$i] -match [regex]::Escape('"' + $name + '"')) {
            $next = $tree[$i + 1]
            $m = [regex]::Match($next, 'android:value\(0x[0-9a-f]+\)=("?)([^"()]+)\1')
            if ($m.Success) { return $m.Groups[2].Value.Trim() }
        }
    }
    return $null
}

$v2ByPkg = @{}
$bases = @()
foreach ($ext in $extensions) {
    Write-Host "`n=== $($ext.name) ($($ext.packageName)) ==="
    $apkName = Split-Path -Leaf ([Uri]$ext.resources.apkUrl).AbsolutePath
    $iconName = Split-Path -Leaf ([Uri]$ext.resources.iconUrl).AbsolutePath
    $apk = Join-Path $repoRoot "apk\$apkName"
    $v2ByPkg[$ext.packageName] = $ext
    if (-not (Test-Path $apk)) { Fail "$($ext.name)：缺少 apk/$apkName"; continue }

    $sigs = Get-ApkSignatures $apk
    if ($sigs -notcontains $fingerprint) { Fail "$($ext.name)：APK 签名不等于公布密钥" }
    else { Ok "签名匹配" }
    $p = Get-ApkPackage $apk
    if ($p.pkg -ne $ext.packageName) { Fail "$($ext.name)：包名不一致" } else { Ok "包名 $($p.pkg)" }
    if ($p.versionCode -ne $ext.versionCode) { Fail "$($ext.name)：versionCode $($p.versionCode) != $($ext.versionCode)" }
    if ($p.versionName -ne $ext.versionName) { Fail "$($ext.name)：versionName $($p.versionName) != $($ext.versionName)" }
    if ($p.versionCode -eq $ext.versionCode -and $p.versionName -eq $ext.versionName) { Ok "版本 $($p.versionName) / $($p.versionCode)" }
    if ($p.minSdk -ne 21) { Fail "$($ext.name)：minSdk $($p.minSdk) != 21" }
    else { Ok "minSdk = 21" }

    $lib = Get-ApkMetaValue $apk 'tachiyomix.extensionLib'
    if ($lib -ne $ext.extensionLib) { Fail "$($ext.name)：extensionLib '$lib' != '$($ext.extensionLib)'" }
    else { Ok "extensionLib = $lib" }
    $expectedWarning = switch -Wildcard ($ext.contentWarning) {
        '*MIXED*' { '1' }
        '*NSFW*' { '2' }
        '*SAFE*' { '0' }
        default { $null }
    }
    $warning = Get-ApkMetaValue $apk 'tachiyomix.contentWarning'
    if ($null -eq $expectedWarning) { Fail "$($ext.name)：未知 contentWarning $($ext.contentWarning)" }
    elseif ($warning -ne $expectedWarning) { Fail "$($ext.name)：contentWarning '$warning' != '$expectedWarning'" }
    else { Ok "contentWarning = $($ext.contentWarning)" }
    if ((Get-ApkMetaValue $apk 'tachiyomi.extension.nsfw') -ne '1') { Fail "$($ext.name)：tachiyomi.extension.nsfw 不是 1" }
    else { Ok "tachiyomi.extension.nsfw = 1" }
    $className = Get-ApkMetaValue $apk 'tachiyomi.extension.class'
    if (-not $className -or -not $className.StartsWith('.')) { Fail "$($ext.name)：extension.class 缺失或格式错误 ('$className')" }
    else { Ok "extension.class = $className" }

    if (-not (Test-Path (Join-Path $repoRoot "icon\$iconName"))) { Fail "$($ext.name)：缺少 icon/$iconName" }
    else { Ok "icon/$iconName 存在" }
    $src = @($ext.sources)[0]
    if (-not $src -or -not $src.id -or -not $src.name -or -not $src.language -or -not $src.homeUrl) { Fail "$($ext.name)：sources[0] 字段不完整" }
    else { Ok "source id=$($src.id), name=$($src.name), lang=$($src.language)" }
    $bases += (([Uri]$ext.resources.apkUrl).AbsoluteUri -replace '/apk/[^/]+$', '')
    Write-Host "  SHA-256: $((Get-FileHash $apk -Algorithm SHA256).Hash.ToLowerInvariant())"
}

if (($bases | Select-Object -Unique).Count -gt 1) { Fail "index.v2.json 中 apkUrl 不是同一个 BaseUrl" }
if ($bases.Count -gt 0) {
    $base = $bases[0]
    if ($repo.index_v2 -ne "$base/index.v2.json") { Fail "repo.json.index_v2 与索引 BaseUrl 不一致：$($repo.index_v2) vs $base/index.v2.json" }
    else { Ok "BaseUrl = $base" }
}

Write-Host "`n=== legacy indexes (index.min.json / index.json) ==="
foreach ($pair in @(@('index.min.json', $legacy), @('index.json', $legacyPretty))) {
    $name = $pair[0]; $entries = @($pair[1])
    if ($entries.Count -ne $extensions.Count) { Fail "$name 条数 $($entries.Count) != index.v2.json 条数 $($extensions.Count)" }
    foreach ($entry in $entries) {
        $apkName = [string]$entry.apk
        $apk = Join-Path $repoRoot "apk\$apkName"
        if (-not (Test-Path $apk)) { Fail "$name：缺少 apk/$apkName"; continue }
        $p = Get-ApkPackage $apk
        if ($p.pkg -ne $entry.pkg) { Fail "$name：$apkName 包名与索引不一致" }
        if ($p.versionCode -ne [long]$entry.code) { Fail "$name：$apkName versionCode 与索引不一致" }
        if ($p.versionName -ne $entry.version) { Fail "$name：$apkName versionName 与索引不一致" }
        if ([int]$entry.nsfw -ne 1) { Fail "$name：$apkName nsfw 应为 1" }
        $v2Entry = $v2ByPkg[[string]$entry.pkg]
        if (-not $v2Entry) { Fail "$name：$($entry.pkg) 不在 index.v2.json 中" }
        elseif ([long]$v2Entry.versionCode -ne [long]$entry.code -or $v2Entry.versionName -ne $entry.version) {
            Fail "$name：$($entry.pkg) 版本与 index.v2.json 不一致"
        }
        $legacySource = @($entry.sources)[0]
        $v2Source = @($v2Entry.sources)[0]
        if ($legacySource.id -ne $v2Source.id) { Fail "$name：$($entry.pkg) 的 source id 与 index.v2.json 不一致" }
        Ok "$name：$($entry.name) → $apkName ($($entry.version))"
    }
}

Write-Host ""
if ($failures.Count -gt 0) {
    Write-Host "FAILED: $($failures.Count) 个问题" -ForegroundColor Red
    exit 1
}
Write-Host "All repo metadata checks passed." -ForegroundColor Green
