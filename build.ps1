$ErrorActionPreference = 'Stop'
$GradleVersion = '8.9'
$ToolsDir = Join-Path $PSScriptRoot '.tools'
$GradleHome = Join-Path $ToolsDir "gradle-$GradleVersion"
$ZipPath = Join-Path $ToolsDir "gradle-$GradleVersion-bin.zip"

if (-not $env:ANDROID_HOME) {
    $DefaultSdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk'
    if (Test-Path $DefaultSdk) { $env:ANDROID_HOME = $DefaultSdk }
}
if (-not $env:ANDROID_HOME -or -not (Test-Path (Join-Path $env:ANDROID_HOME 'platforms\android-35'))) {
    throw '未找到 Android SDK Platform 35。请先在 Android Studio > SDK Manager 中安装 Android 15 / API 35，并设置 ANDROID_HOME。'
}

New-Item -ItemType Directory -Force -Path $ToolsDir | Out-Null
if (-not (Test-Path (Join-Path $GradleHome 'bin\gradle.bat'))) {
    Write-Host "Downloading Gradle $GradleVersion..."
    Invoke-WebRequest "https://services.gradle.org/distributions/gradle-$GradleVersion-bin.zip" -OutFile $ZipPath
    Expand-Archive -Path $ZipPath -DestinationPath $ToolsDir -Force
}

$Gradle = Join-Path $GradleHome 'bin\gradle.bat'
& $Gradle --version
if ($LASTEXITCODE -ne 0) { throw 'Gradle 启动失败。请检查 JDK 17。' }
& $Gradle -p $PSScriptRoot :app:assembleDebug
if ($LASTEXITCODE -ne 0) { throw 'APK 构建失败，请查看上方 Gradle 错误日志。' }

$Apk = Join-Path $PSScriptRoot 'app\build\outputs\apk\debug\app-debug.apk'
Write-Host "Build completed: $Apk" -ForegroundColor Green
