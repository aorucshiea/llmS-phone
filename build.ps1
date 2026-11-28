# llmS-phone 构建脚本：不依赖 Gradle，直接用 Android SDK build-tools 产出签名 APK。
# 用法：pwsh -File build.ps1
param(
    [string]$Version = "0.1.4",
    [string]$Sdk = "C:\Android\sdk"
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$bt = Join-Path $Sdk "build-tools\35.0.0"
$androidJar = Join-Path $Sdk "platforms\android-36\android.jar"
if (-not (Test-Path $androidJar)) {
    throw "找不到 $androidJar，请先安装 platforms;android-36"
}
$vendor = Get-ChildItem (Join-Path $root "vendor") -Directory -Filter "llama-b*" |
    Sort-Object Name -Descending | Select-Object -First 1
if (-not $vendor) {
    throw "vendor 下没有 llama-b* 目录。先下载 llama.cpp 的 llama-bXXXXX-bin-android-arm64.tar.gz 并解压到 vendor/"
}
$vendor = $vendor.FullName
if (-not (Test-Path (Join-Path $vendor "llama-server"))) {
    throw "$vendor 里没有 llama-server"
}

$build = Join-Path $root "build"
$classes = Join-Path $build "classes"
$dex = Join-Path $build "dex"
$jni = Join-Path $build "jniLibs\arm64-v8a"
Remove-Item $build -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force $classes, $dex, $jni | Out-Null

Write-Host "==> aapt2 link"
& (Join-Path $bt "aapt2.exe") link `
    -o (Join-Path $build "base.apk") `
    -I $androidJar `
    --manifest (Join-Path $root "app\AndroidManifest.xml") `
    --min-sdk-version 26 `
    --target-sdk-version 34
if ($LASTEXITCODE -ne 0) { throw "aapt2 link 失败" }

Write-Host "==> javac"
$sources = Get-ChildItem (Join-Path $root "app\java") -Recurse -Filter *.java | ForEach-Object { $_.FullName }
& javac --release 11 -encoding UTF-8 -cp $androidJar -d $classes $sources
if ($LASTEXITCODE -ne 0) { throw "javac 失败" }

Write-Host "==> d8"
$classFiles = Get-ChildItem $classes -Recurse -Filter *.class | ForEach-Object { $_.FullName }
& (Join-Path $bt "d8.bat") --lib $androidJar --min-api 26 --output $dex $classFiles
if ($LASTEXITCODE -ne 0) { throw "d8 失败" }

Write-Host "==> native libs"
Copy-Item (Join-Path $vendor "llama-server") (Join-Path $jni "libllama-server.so")
Get-ChildItem $vendor -Filter "lib*.so" | ForEach-Object {
    Copy-Item $_.FullName (Join-Path $jni $_.Name)
}

# 可选：NDK 编出来的 x86_64 版（用于模拟器测试）
$x86 = Join-Path $root "vendor\x86_64"
$hasX86 = Test-Path (Join-Path $x86 "llama-server")
if ($hasX86) {
    $jniX = Join-Path $build "jniLibs\x86_64"
    New-Item -ItemType Directory -Force $jniX | Out-Null
    Copy-Item (Join-Path $x86 "llama-server") (Join-Path $jniX "libllama-server.so")
    Get-ChildItem $x86 -Filter "lib*.so" | ForEach-Object {
        Copy-Item $_.FullName (Join-Path $jniX $_.Name)
    }
    Write-Host "==> x86_64 libs: $((Get-ChildItem $jniX).Count)"
}

Write-Host "==> 打包 classes.dex 与 native 库"
Add-Type -AssemblyName System.IO.Compression.FileSystem
$baseApk = Join-Path $build "base.apk"
$zip = [System.IO.Compression.ZipFile]::Open($baseApk, "Update")
try {
    function Add-ZipEntry($zip, $src, $name) {
        $old = $zip.GetEntry($name)
        if ($old) { $old.Delete() }
        $entry = $zip.CreateEntry($name, [System.IO.Compression.CompressionLevel]::Optimal)
        $out = $entry.Open()
        $in = [System.IO.File]::OpenRead($src)
        try { $in.CopyTo($out) } finally { $in.Dispose(); $out.Dispose() }
    }
    Add-ZipEntry $zip (Join-Path $dex "classes.dex") "classes.dex"
    # assets 手动打包：aapt2 在 Windows 上会写入反斜杠路径，Android 读不到
    $assetDir = Join-Path $root "app\assets"
    if (Test-Path $assetDir) {
        Get-ChildItem $assetDir -Recurse -File | ForEach-Object {
            $rel = $_.FullName.Substring($assetDir.Length + 1).Replace('\', '/')
            Add-ZipEntry $zip $_.FullName "assets/$rel"
        }
    }
    foreach ($abi in @("arm64-v8a", "x86_64")) {
        $d = Join-Path $build "jniLibs\$abi"
        if (Test-Path $d) {
            Get-ChildItem $d -Filter *.so | ForEach-Object {
                Add-ZipEntry $zip $_.FullName "lib/$abi/$($_.Name)"
            }
        }
    }
} finally {
    $zip.Dispose()
}

Write-Host "==> zipalign"
$aligned = Join-Path $build "aligned.apk"
& (Join-Path $bt "zipalign.exe") -f 4 $baseApk $aligned
if ($LASTEXITCODE -ne 0) { throw "zipalign 失败" }

Write-Host "==> 签名"
$ksDir = Join-Path $root "keystore"
New-Item -ItemType Directory -Force $ksDir | Out-Null
$ks = Join-Path $ksDir "debug.keystore"
if (-not (Test-Path $ks)) {
    & keytool -genkeypair -keystore $ks -alias llms -keyalg RSA -keysize 2048 `
        -validity 10000 -storepass android -keypass android `
        -dname "CN=llmS-phone,O=llmS,C=CN"
    if ($LASTEXITCODE -ne 0) { throw "keytool 失败" }
}
$outApk = Join-Path $build "llmS-phone-$Version-universal.apk"
& (Join-Path $bt "apksigner.bat") sign `
    --ks $ks --ks-pass pass:android --key-pass pass:android `
    --out $outApk $aligned
if ($LASTEXITCODE -ne 0) { throw "apksigner 失败" }

& (Join-Path $bt "apksigner.bat") verify $outApk | Out-Null
Write-Host ""
Write-Host "APK: $outApk"
Write-Host ("大小: {0:N1} MB" -f ((Get-Item $outApk).Length / 1MB))
