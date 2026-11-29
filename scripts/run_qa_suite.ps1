param(
    [string]$CheckVideo = "",
    [switch]$SkipTests
)

$ErrorActionPreference = "Stop"
Set-Location "C:\AI Models Idea\Antigravity_Workspace\AI-Streaming"

function Resolve-Ffprobe {
    $cmd = Get-Command ffprobe -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    $wingetMatch = Get-ChildItem "$env:LOCALAPPDATA\Microsoft\WinGet\Packages" -Recurse -Filter "ffprobe.exe" -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($wingetMatch) { return $wingetMatch.FullName }
    throw "ffprobe.exe not found on PATH or WinGet packages."
}

$ffprobeExe = Resolve-Ffprobe
Write-Host "Using ffprobe: $ffprobeExe" -ForegroundColor DarkGray

if (-not $SkipTests) {
    Write-Host "=== [1/3] Running Maven Test Suite ===" -ForegroundColor Cyan
    & "C:\Users\hp\tools\apache-maven-3.10.2\bin\mvn.cmd" test
    if ($LASTEXITCODE -ne 0) { throw "Maven tests failed!" }
} else {
    Write-Host "=== [1/3] Maven Test Suite Skipped (-SkipTests) ===" -ForegroundColor Yellow
}

Write-Host "=== [2/3] Verifying Animation Loops ===" -ForegroundColor Cyan
$requiredScenes = @("night-rain", "day-spring", "day-spring-morning", "day-summer-bright", "evening-golden-hour")
foreach ($s in $requiredScenes) {
    $p = "assets\animations\$s.mp4"
    if (!(Test-Path $p)) {
        Write-Warning "Missing animation loop: $p"
    } else {
        $info = & $ffprobeExe -v error -show_entries format=duration:stream=width,height,codec_name -of default=noprint_wrappers=1 $p
        Write-Host "OK [$s]: $($info -join ' | ')"
    }
}

if ($CheckVideo -ne "" -and (Test-Path $CheckVideo)) {
    Write-Host "=== [3/3] Probing Rendered Video & Companion Metadata ===" -ForegroundColor Cyan
    & $ffprobeExe -v quiet -print_format json -show_format -show_streams $CheckVideo
    $dir = Split-Path -Parent $CheckVideo
    $stem = [System.IO.Path]::GetFileNameWithoutExtension($CheckVideo)
    $metaTxt1 = Join-Path $dir "$stem-youtube-metadata.txt"
    $metaTxt2 = Join-Path $dir "youtube-metadata.txt"
    if (Test-Path $metaTxt1) {
        Write-Host "Metadata sidecar found: $metaTxt1" -ForegroundColor Green
    } elseif (Test-Path $metaTxt2) {
        Write-Host "Bundle metadata found: $metaTxt2" -ForegroundColor Green
    } else {
        Write-Warning "Missing companion metadata sidecar next to: $CheckVideo"
    }
}
Write-Host "=== QA Suite Completed Successfully ===" -ForegroundColor Green
