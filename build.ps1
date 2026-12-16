# 打包并归档：编译 debug APK，按版本号复制到 release\
# 用法：在 D:\AndroidDev\biqiye 下执行 .\build.ps1
$ErrorActionPreference = 'Continue'

$env:JAVA_HOME = 'D:\AndroidDev\jdk\jdk-17.0.21.1+2'
Set-Location $PSScriptRoot

Write-Host 'Building...'
# gradlew 会把 SDK 版本告警写到 stderr，这里不能当成失败
& .\gradlew.bat :app:assembleDebug --offline 2>&1 | ForEach-Object { Write-Host $_ }
if ($LASTEXITCODE -ne 0) {
    Write-Host 'BUILD FAILED'
    exit 1
}

$line = Select-String -Path 'app\build.gradle.kts' -Pattern 'versionName\s*=\s*"([^"]+)"' | Select-Object -First 1
$ver = $line.Matches[0].Groups[1].Value

New-Item -ItemType Directory -Force -Path 'release' | Out-Null
$dest = Join-Path 'release' "Biqiye-$ver.apk"
Copy-Item 'app\build\outputs\apk\debug\app-debug.apk' $dest -Force

$size = [math]::Round((Get-Item $dest).Length / 1MB, 1)
Write-Host "OK -> $dest ($size MB)"
