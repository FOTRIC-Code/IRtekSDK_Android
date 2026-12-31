[CmdletBinding()]
param(
    [string]   $Version = 'local',
    [string]   $OutputDir,
    [string]   $AndroidSdk,
    [string]   $JavaHome17,
    [string]   $JavaHome11,
    [string[]] $Demos = @('IRtekNetSDKDemo', 'IRtekUVCSDKDemo', 'SDKDemo'),
    [switch]   $SkipBuild
)

# Builds a debug (installable) APK for every demo and packs them into one zip.
# Output goes to demo-bin/ so CI can commit and push it to dev.
# ASCII-only source: safe for Windows PowerShell 5.1.

$ErrorActionPreference = 'Stop'

# Encoding.UTF8 writes a BOM. Gradle cannot parse a .gradle file that starts with one,
# and a BOM corrupts the first key of a properties file. Always write UTF-8 without one.
$utf8NoBom = New-Object System.Text.UTF8Encoding $false

$repoRoot = Split-Path -Parent $PSScriptRoot

if (-not $OutputDir) { $OutputDir = Join-Path $repoRoot 'demo-bin' }
$OutputDir = [System.IO.Path]::GetFullPath($OutputDir)
New-Item -ItemType Directory -Force -Path $OutputDir | Out-Null

# Stale outputs from earlier CI runs must not leak into the git mirror commit.
Get-ChildItem -LiteralPath $OutputDir -Force -ErrorAction SilentlyContinue |
    Where-Object { $_.Name -like 'stage-android-*' -or $_.Name -eq 'android-demos.zip' } |
    Remove-Item -Recurse -Force

$safeVersion = ($Version -replace '[^\w.\-]', '_')
if (-not $safeVersion) { $safeVersion = 'local' }
$demoList = @($Demos | ForEach-Object { $_ -split ',' } | ForEach-Object { $_.Trim() } | Where-Object { $_ })
if ($demoList.Count -eq 0) { throw 'No demo specified.' }

if (-not $AndroidSdk) { $AndroidSdk = $env:ANDROID_HOME }
if (-not $AndroidSdk) { $AndroidSdk = $env:ANDROID_SDK_ROOT }
if ($AndroidSdk) {
    $env:ANDROID_HOME = $AndroidSdk
    $env:ANDROID_SDK_ROOT = $AndroidSdk
}
if (-not $SkipBuild -and -not $AndroidSdk) {
    throw 'Android SDK not found. Pass -AndroidSdk or set ANDROID_HOME / ANDROID_SDK_ROOT.'
}

$java17 = $JavaHome17
if (-not $java17) { $java17 = $env:JAVA_HOME_17 }
if (-not $java17) { $java17 = $env:JAVA_HOME }
$java11 = $JavaHome11
if (-not $java11) { $java11 = $env:JAVA_HOME_11 }

$knownDemos = @(
    [pscustomobject]@{ Name = 'IRtekNetSDKDemo';  Dir = 'IRtekNetSDK/demo/IRtekNetSDKDemo';  Apk = 'app/build/outputs/apk/debug/app-debug.apk'; Jdk = '17'; NeedsPython = $true;  NeedsNdk = $true },
    [pscustomobject]@{ Name = 'IRtekUVCSDKDemo';  Dir = 'IRtekUVCSDK/demo/IRtekUVCSDKDemo';  Apk = 'app/build/outputs/apk/debug/app-debug.apk'; Jdk = '17'; NeedsPython = $false; NeedsNdk = $false },
    [pscustomobject]@{ Name = 'SDKDemo';          Dir = 'ThermalImage/demo/SDKDemo';          Apk = 'app/build/outputs/apk/debug/app-debug.apk'; Jdk = '11'; NeedsPython = $false; NeedsNdk = $false }
)

if (-not $SkipBuild) {
    # The CI agent has a corrupt Gradle native-services DLL. Use a clean Gradle
    # user home and disable native services in every layer.
    $oldGradleHome = Join-Path $env:USERPROFILE '.gradle'
    $gradleHome = Join-Path $env:USERPROFILE '.gradle-ci'
    New-Item -ItemType Directory -Force -Path $gradleHome | Out-Null
    $oldWrapper = Join-Path $oldGradleHome 'wrapper'
    $newWrapper = Join-Path $gradleHome 'wrapper'
    if ((Test-Path -LiteralPath $oldWrapper) -and -not (Test-Path -LiteralPath $newWrapper)) {
        Copy-Item -LiteralPath $oldWrapper -Destination $newWrapper -Recurse -Force
    }
    $nativeDir = 'C:\gradle-native'
    New-Item -ItemType Directory -Force -Path $nativeDir | Out-Null
    $userProps = Join-Path $gradleHome 'gradle.properties'
    $userLines = @(
        'org.gradle.native=false',
        'org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8 -Dorg.gradle.native=false -Dorg.gradle.native.dir=C:/gradle-native',
        'android.useAndroidX=true'
    )
    [IO.File]::WriteAllText($userProps, ($userLines -join "`r`n"), $utf8NoBom)
    $env:GRADLE_USER_HOME = $gradleHome
    $env:GRADLE_OPTS = ($env:GRADLE_OPTS + " -Dorg.gradle.native=false -Dorg.gradle.native.dir=$nativeDir").Trim()
    $env:JAVA_OPTS = ($env:JAVA_OPTS + " -Dorg.gradle.native=false -Dorg.gradle.native.dir=$nativeDir").Trim()
    $javaToolOptions = "-Dorg.gradle.native=false -Dorg.gradle.native.dir=$nativeDir"
    if ($env:JAVA_TOOL_OPTIONS) { $javaToolOptions = $env:JAVA_TOOL_OPTIONS + ' ' + $javaToolOptions }
    $env:JAVA_TOOL_OPTIONS = $javaToolOptions

    foreach ($demo in $knownDemos) {
        $gradleProps = Join-Path $repoRoot "$($demo.Dir)/gradle.properties"
        if (-not (Test-Path -LiteralPath $gradleProps)) { continue }
        $text = [IO.File]::ReadAllText($gradleProps, [Text.Encoding]::UTF8)
        if ($text -match '(?m)^org\.gradle\.jvmargs=.*$') {
            $text = [regex]::Replace($text, '(?m)^org\.gradle\.jvmargs=.*$', 'org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8 -Dorg.gradle.native=false -Dorg.gradle.native.dir=C:/gradle-native')
        }
        else {
            $text = $text.TrimEnd() + "`r`norg.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8 -Dorg.gradle.native=false -Dorg.gradle.native.dir=C:/gradle-native`r`n"
        }
        if ($text.IndexOf('org.gradle.native=false') -lt 0) {
            $text = $text.TrimEnd() + "`r`norg.gradle.native=false`r`n"
        }
        [IO.File]::WriteAllText($gradleProps, $text, $utf8NoBom)
    }
}

$stageRoot = Join-Path $OutputDir "stage-android-$safeVersion"
if (Test-Path -LiteralPath $stageRoot) { Remove-Item -LiteralPath $stageRoot -Recurse -Force }
New-Item -ItemType Directory -Force -Path (Join-Path $stageRoot 'demos') | Out-Null

$packed = @()

foreach ($name in $demoList) {
    $demo = $knownDemos | Where-Object { $_.Name -eq $name } | Select-Object -First 1
    if (-not $demo) { throw "Unknown demo '$name'. Valid: $($knownDemos.Name -join ', ')" }

    $demoDir = Join-Path $repoRoot $demo.Dir
    $apk = Join-Path $demoDir $demo.Apk
    $gradlew = Join-Path $demoDir 'gradlew.bat'

    if (-not $SkipBuild) {
        if (-not (Test-Path -LiteralPath $gradlew)) { throw "gradlew.bat not found: $gradlew" }

        $jdk = if ($demo.Jdk -eq '17') { $java17 } else { $java11 }
        if (-not $jdk -or -not (Test-Path -LiteralPath (Join-Path $jdk 'bin/java.exe'))) {
            if ($demo.Jdk -eq '17') {
                throw "JDK 17+ is required for $name (Gradle 8.13). Pass -JavaHome17 or set JAVA_HOME_17."
            }
            throw "JDK 11 is required for $name (Gradle 6.8.2 / AGP 4.2.2). Pass -JavaHome11 or set JAVA_HOME_11."
        }
        if ($demo.NeedsPython -and -not (Get-Command python -ErrorAction SilentlyContinue)) {
            throw "Python 3 is required for $name (scripts/align_elf_16k.py)."
        }
        if ($demo.NeedsNdk -and -not (Test-Path -LiteralPath (Join-Path $AndroidSdk "ndk/28.2.13676358"))) {
            throw "NDK 28.2.13676358 is required for $name. Install it with: sdkmanager --install `"ndk;28.2.13676358`" (SDK: $AndroidSdk)."
        }

        $env:JAVA_HOME = $jdk
        Write-Host "==> Building $name with JDK $jdk"
        Push-Location -LiteralPath $demoDir
        try {
            & $gradlew ':app:assembleDebug' '--no-daemon' '--stacktrace' '-Dorg.gradle.native=false'
            if ($LASTEXITCODE -ne 0) { throw "Gradle failed for $name, exit code $LASTEXITCODE" }
        }
        finally {
            Pop-Location
        }
    }

    if (-not (Test-Path -LiteralPath $apk)) { throw "APK not found: $apk" }
    $destApk = Join-Path $stageRoot "demos/$($demo.Name)-debug.apk"
    Copy-Item -LiteralPath $apk -Destination $destApk -Force
    $packed += $demo.Name
    Write-Host "    packed $($demo.Name)-debug.apk"
}

$readme = @(
    'Android demo APKs (debug signed, installable)',
    "Build: $Version",
    "Generated: $(Get-Date -Format o)",
    '',
    'Install: adb install -r <name>-debug.apk',
    'Or copy the APK to a device and open it (allow installs from unknown sources).',
    'These are debug builds; do not ship them as production releases.'
) -join "`r`n"
Set-Content -LiteralPath (Join-Path $stageRoot 'demos/README-RUN.txt') -Value $readme -Encoding UTF8

$binDemos = Join-Path $OutputDir 'demos'
if (Test-Path -LiteralPath $binDemos) { Remove-Item -LiteralPath $binDemos -Recurse -Force }
# GitHub rejects files over 100 MB; the single 3-APK zip reached 113 MB and the
# NetSDK APK itself is 115 MB (ffmpeg-kit for 3 ABIs). Ship the individual APKs
# under demo-bin/demos/ instead of one zip; CI filters the NetSDK APK to 2 ABIs.
Move-Item -LiteralPath (Join-Path $stageRoot 'demos') -Destination $binDemos
Remove-Item -LiteralPath $stageRoot -Recurse -Force

"==> Done: $binDemos ($($packed.Count) APKs)"
