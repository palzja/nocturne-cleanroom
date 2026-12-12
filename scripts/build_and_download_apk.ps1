[CmdletBinding()]
param(
    [string]$TokenPath = 'D:\Downloads\github_token.txt',
    [string]$RepoName = 'nocturne-cleanroom',
    [string]$Branch = 'main',
    [string]$OutApk = 'D:\Downloads\Nocturne_debug.apk',
    [switch]$Private,
    [int]$TimeoutMinutes = 60
)

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'

$repoRoot = Split-Path -Parent $PSScriptRoot
$token = (Get-Content -LiteralPath $TokenPath -Raw).Trim()
if ([string]::IsNullOrWhiteSpace($token)) {
    throw "Token kosong: $TokenPath"
}

$headers = @{
    'Authorization'        = "Bearer $token"
    'Accept'               = 'application/vnd.github+json'
    'User-Agent'           = 'nocturne-publisher'
    'X-GitHub-Api-Version' = '2022-11-28'
}

function Invoke-GitHubApi {
    param(
        [string]$Uri,
        [string]$Method = 'Get',
        [hashtable]$Body
    )

    $requestArgs = @{
        Uri         = $Uri
        Headers     = $headers
        Method      = $Method
        ErrorAction = 'Stop'
    }
    if ($Body) {
        $requestArgs['Body'] = ($Body | ConvertTo-Json -Depth 5)
        $requestArgs['ContentType'] = 'application/json'
    }

    try {
        return Invoke-RestMethod @requestArgs
    } catch {
        $status = $_.Exception.Response.StatusCode.value__
        $detail = ''
        try {
            $reader = New-Object System.IO.StreamReader($_.Exception.Response.GetResponseStream())
            $detail = $reader.ReadToEnd()
        } catch { }
        throw "GitHub API $Method $Uri gagal (HTTP $status). $detail"
    }
}

Write-Host '==========================================' -ForegroundColor Cyan
Write-Host '  NOCTURNE GITHUB PUBLISH + CLOUD BUILD' -ForegroundColor Cyan
Write-Host '==========================================' -ForegroundColor Cyan

$me = Invoke-GitHubApi -Uri 'https://api.github.com/user'
$owner = $me.login
$fullRepo = "$owner/$RepoName"
Write-Host "Akun: $owner | Repo target: $fullRepo" -ForegroundColor Cyan

$repoExists = $true
try {
    Invoke-GitHubApi -Uri "https://api.github.com/repos/$fullRepo" | Out-Null
} catch {
    if ($_.Exception.Message -match 'HTTP 404') {
        $repoExists = $false
    } else {
        throw
    }
}

if (-not $repoExists) {
    Write-Host "[1/6] Membuat repository $fullRepo..." -ForegroundColor Yellow
    $created = Invoke-GitHubApi -Uri 'https://api.github.com/user/repos' -Method Post -Body @{
        name        = $RepoName
        description = 'Nocturne - clean-room Android music app'
        private     = $Private.IsPresent
        auto_init   = $false
        has_issues  = $false
        has_projects = $false
        has_wiki    = $false
    }
    Write-Host "Repository dibuat: $($created.html_url)" -ForegroundColor Green
} else {
    Write-Host "[1/6] Repository sudah ada, memakai yang lama." -ForegroundColor Green
}

Write-Host '[2/6] Menyiapkan commit lokal...' -ForegroundColor Yellow
$env:GIT_TERMINAL_PROMPT = '0'
Push-Location $repoRoot
try {
    if (-not (Test-Path -LiteralPath (Join-Path $repoRoot '.git'))) {
        git init -b $Branch | Out-Null
    }
    git checkout -B $Branch | Out-Null
    git config user.name $owner
    git config user.email "$owner@users.noreply.github.com"

    $remotes = @(git remote)
    if ($remotes -contains 'origin') {
        git remote remove origin
    }
    git remote add origin "https://github.com/$fullRepo.git"

    git add -A
    $pending = git status --porcelain
    $hasHead = $false
    git show-ref --verify --quiet "refs/heads/$Branch"
    if ($LASTEXITCODE -eq 0) {
        $hasHead = $true
    }

    if ($pending) {
        git commit -m 'Phase 1: scaffold Nocturne app, branding, and CI' | Out-Null
        Write-Host "Commit dibuat: $(git rev-parse --short HEAD)" -ForegroundColor Green
    } elseif (-not $hasHead) {
        throw 'Tidak ada file untuk di-commit.'
    } else {
        Write-Host 'Tidak ada perubahan baru; memakai commit terakhir.' -ForegroundColor Green
    }

    $sha = (git rev-parse HEAD).Trim()

    Write-Host '[3/6] Push ke GitHub...' -ForegroundColor Yellow
    git remote set-url origin "https://x-access-token:$token@github.com/$fullRepo.git"
    try {
        git push -u origin $Branch
        if ($LASTEXITCODE -ne 0) {
            throw 'git push gagal.'
        }
    } finally {
        git remote set-url origin "https://github.com/$fullRepo.git"
    }
    Write-Host "Push sukses: $sha" -ForegroundColor Green
} finally {
    Pop-Location
}

Write-Host '[4/6] Menunggu workflow Actions terdaftar...' -ForegroundColor Yellow
$run = $null
for ($i = 0; $i -lt 60; $i++) {
    Start-Sleep -Seconds 5
    $runs = (Invoke-GitHubApi -Uri "https://api.github.com/repos/$fullRepo/actions/runs?head_sha=$sha&per_page=20").workflow_runs
    $run = $runs | Where-Object { $_.path -eq '.github/workflows/android.yml' -and $_.event -eq 'push' } | Select-Object -First 1
    if ($run) { break }
}

if (-not $run) {
    throw "Workflow run untuk commit $sha tidak ditemukan. Cek Actions di https://github.com/$fullRepo/actions"
}

$runId = $run.id
Write-Host "Run ID: $runId | $($run.html_url)" -ForegroundColor Cyan

Write-Host '[5/6] Menunggu build selesai...' -ForegroundColor Yellow
$startTime = Get-Date
$deadline = $startTime.AddMinutes($TimeoutMinutes)
while ($true) {
    if ((Get-Date) -gt $deadline) {
        throw "Timeout setelah $TimeoutMinutes menit. Cek log: $($run.html_url)"
    }

    Start-Sleep -Seconds 15
    $run = Invoke-GitHubApi -Uri "https://api.github.com/repos/$fullRepo/actions/runs/$runId"
    $elapsed = [math]::Round(((Get-Date) - $startTime).TotalMinutes, 1)
    Write-Host "[$elapsed m] $($run.status) | $($run.conclusion)"

    if ($run.status -eq 'completed') {
        break
    }
}

if ($run.conclusion -ne 'success') {
    $artifactsDir = 'D:\Downloads\nocturne_ci_logs'
    $logZip = 'D:\Downloads\nocturne_ci_logs.zip'
    try {
        Invoke-WebRequest -Uri "https://api.github.com/repos/$fullRepo/actions/runs/$runId/logs" -Headers $headers -OutFile $logZip
        if (Test-Path -LiteralPath $artifactsDir) {
            Remove-Item -LiteralPath $artifactsDir -Recurse -Force
        }
        Expand-Archive -LiteralPath $logZip -DestinationPath $artifactsDir -Force
        Write-Host "Log disimpan di: $artifactsDir" -ForegroundColor Yellow
    } catch {
        Write-Host "Gagal mengunduh log: $($_.Exception.Message)" -ForegroundColor Yellow
    }
    throw "Build GAGAL ($($run.conclusion)). Buka: $($run.html_url)"
}

Write-Host 'Build sukses. Mengunduh artifact...' -ForegroundColor Green
$arts = (Invoke-GitHubApi -Uri "https://api.github.com/repos/$fullRepo/actions/runs/$runId/artifacts").artifacts
$artifact = $arts | Where-Object { $_.name -eq 'nocturne-debug-apk' } | Select-Object -First 1
if (-not $artifact) {
    $names = ($arts | ForEach-Object { $_.name }) -join ', '
    throw "Artifact 'nocturne-debug-apk' tidak ditemukan. Artifact tersedia: $names"
}

$zipPath = 'D:\Downloads\nocturne_artifact.zip'
$extractDir = 'D:\Downloads\nocturne_artifact_extracted'
Write-Host "[6/6] Download $($artifact.name) ($([math]::Round($artifact.size_in_bytes / 1MB, 2)) MB)..." -ForegroundColor Yellow
Invoke-WebRequest -Uri $artifact.archive_download_url -Headers $headers -OutFile $zipPath

if (Test-Path -LiteralPath $extractDir) {
    Remove-Item -LiteralPath $extractDir -Recurse -Force
}
Expand-Archive -LiteralPath $zipPath -DestinationPath $extractDir -Force

$apk = Get-ChildItem -LiteralPath $extractDir -Filter '*.apk' -Recurse -File | Select-Object -First 1
if (-not $apk) {
    throw 'Tidak ada file .apk di dalam artifact.'
}

Copy-Item -LiteralPath $apk.FullName -Destination $OutApk -Force
Remove-Item -LiteralPath $zipPath -Force -ErrorAction SilentlyContinue
Remove-Item -LiteralPath $extractDir -Recurse -Force -ErrorAction SilentlyContinue

$sizeMb = [math]::Round((Get-Item -LiteralPath $OutApk).Length / 1MB, 2)
Write-Host "SUKSES: $OutApk ($sizeMb MB)" -ForegroundColor Green
Write-Host "Commit: https://github.com/$fullRepo/commit/$sha"
Write-Host "Run:    $($run.html_url)"
