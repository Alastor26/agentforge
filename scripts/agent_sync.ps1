# AgentForge — agent coordination sync report
# Run BEFORE starting work and BEFORE committing.
#   powershell -ExecutionPolicy Bypass -File scripts\agent_sync.ps1
param(
    [switch]$NoFetch
)

$ErrorActionPreference = "Continue"
$repo = "C:\AI Models Idea\Antigravity_Workspace\AI-Streaming"
Set-Location $repo

function Section($title) {
    Write-Host ""
    Write-Host "=== $title ===" -ForegroundColor Cyan
}

Section "CLOCK"
Write-Host ("Now: " + (Get-Date).ToString("yyyy-MM-dd HH:mm:ss"))

Section "GIT"
$branch = (git rev-parse --abbrev-ref HEAD 2>$null)
$head   = (git log -1 --format="%h %s" 2>$null)
Write-Host "Branch : $branch"
Write-Host "HEAD   : $head"
$dirty = git status --porcelain 2>$null
if ([string]::IsNullOrWhiteSpace($dirty)) {
    Write-Host "Tree   : clean" -ForegroundColor Green
} else {
    Write-Host "Tree   : DIRTY" -ForegroundColor Yellow
    $dirty | ForEach-Object { Write-Host ("         " + $_) }
}

if (-not $NoFetch) {
    git fetch origin --quiet 2>$null
}
$drift = git rev-list --left-right --count "origin/$branch...HEAD" 2>$null
if ($drift) {
    $parts = $drift -split "\s+"
    Write-Host ("Remote : behind=" + $parts[0] + " ahead=" + $parts[1])
}

Section "ACTIVE CLAIMS"
$claims = "docs\coordination\CLAIMS.md"
if (Test-Path $claims) {
    Get-Content $claims | Where-Object { $_ -match '^\|' } | ForEach-Object { Write-Host $_ }
} else {
    Write-Host "No CLAIMS.md found." -ForegroundColor Yellow
}

Section "HEARTBEATS"
$beats = Get-ChildItem "docs\coordination\HEARTBEAT-*.json" -ErrorAction SilentlyContinue
if ($beats) {
    foreach ($b in $beats) {
        $ageMin = [math]::Round(((Get-Date) - $b.LastWriteTime).TotalMinutes, 1)
        $state = if ($ageMin -gt 240) { "STALE" } else { "active" }
        Write-Host ("{0,-34} {1,7} min  {2}" -f $b.Name, $ageMin, $state)
    }
} else {
    Write-Host "No heartbeats yet."
}

Section "OTHER AGENT ACTIVITY"
$procs = Get-Process ffmpeg, java, python, node -ErrorAction SilentlyContinue
if ($procs) {
    $procs | Select-Object Id, ProcessName, CPU, StartTime | Format-Table -AutoSize | Out-String | Write-Host
} else {
    Write-Host "No ffmpeg/java/python/node processes running." -ForegroundColor Green
}

Section "RECENT FILE CHANGES (30 min)"
$recent = Get-ChildItem -Recurse -File |
    Where-Object { $_.LastWriteTime -gt (Get-Date).AddMinutes(-30) -and $_.FullName -notmatch '\\target\\|\\\.git\\|__pycache__' } |
    Sort-Object LastWriteTime -Descending |
    Select-Object -First 12
if ($recent) {
    $recent | ForEach-Object {
        Write-Host ("{0}  {1}" -f $_.LastWriteTime.ToString("HH:mm:ss"), $_.FullName.Replace($repo + "\", ""))
    }
} else {
    Write-Host "Quiet."
}

Section "VIDEO BUNDLES"
$bundles = Get-ChildItem "output" -Directory -ErrorAction SilentlyContinue | Where-Object { Test-Path (Join-Path $_.FullName "bundle.json") }
if ($bundles) {
    $bundles | Sort-Object LastWriteTime -Descending | ForEach-Object {
        $mp4 = Get-ChildItem $_.FullName -Filter *.mp4 -ErrorAction SilentlyContinue | Select-Object -First 1
        $mb = if ($mp4) { [math]::Round($mp4.Length / 1MB, 1) } else { 0 }
        Write-Host ("{0}  ({1} MB)" -f $_.Name, $mb)
    }
} else {
    Write-Host "No bundles yet." -ForegroundColor Yellow
}

Write-Host ""
Write-Host "Done. Remember: never commit the other agent's files." -ForegroundColor Green
