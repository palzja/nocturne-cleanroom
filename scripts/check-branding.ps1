[CmdletBinding()]
param(
    [string]$Root = ''
)

if ([string]::IsNullOrWhiteSpace($Root)) {
    $scriptPath = $PSCommandPath
    if ([string]::IsNullOrWhiteSpace($scriptPath)) {
        $scriptPath = $MyInvocation.MyCommand.Path
    }
    $Root = Split-Path -Parent (Split-Path -Parent $scriptPath)
}

$ErrorActionPreference = 'Stop'
$failed = $false

$expectedHashes = [ordered]@{
    'app/src/main/res/drawable/ic_launcher_foreground.xml' = 'BCA19F0BACDFFD9FC308F1B2AB63E480E0A80C574C4D21E2B9C14B0B46B27582'
    'app/src/main/res/drawable/ic_launcher_monochrome.xml' = 'E4038DD9FF5C0F564D85782948B44B9F7DE35215F14B63C14D5AF21F8DA6D33B'
}

foreach ($relativePath in $expectedHashes.Keys) {
    $path = Join-Path $Root $relativePath
    if (-not (Test-Path -LiteralPath $path)) {
        Write-Output "FAIL missing asset: $relativePath"
        $failed = $true
        continue
    }

    $actual = (Get-FileHash -Algorithm SHA256 -LiteralPath $path).Hash
    if ($actual -ne $expectedHashes[$relativePath]) {
        Write-Output "FAIL hash mismatch: $relativePath ($actual)"
        $failed = $true
    } else {
        Write-Output "PASS asset hash: $relativePath"
    }
}

$scanRoots = @(
    (Join-Path $Root 'app'),
    (Join-Path $Root 'core'),
    (Join-Path $Root '.github')
) | Where-Object { Test-Path -LiteralPath $_ }

$extensions = @('.kt', '.kts', '.xml', '.toml', '.yml', '.yaml', '.properties', '.pro', '.json')
$skippedDirectories = @('\build\', '\.gradle\', '\.android-sdk\', '\.tools\', '\captures\')

$files = New-Object System.Collections.Generic.List[string]
foreach ($scanRoot in $scanRoots) {
    Get-ChildItem -LiteralPath $scanRoot -Recurse -File | Where-Object {
        $path = $_.FullName
        $extensions -contains $_.Extension.ToLowerInvariant() -and
        -not ($skippedDirectories | Where-Object { $path -like "*$_*" })
    } | ForEach-Object { $files.Add($_.FullName) }
}

Get-ChildItem -LiteralPath $Root -File -Filter '*.gradle.kts' | ForEach-Object { $files.Add($_.FullName) }

$forbidden = @('auvalys')
$matches = @()
foreach ($file in $files) {
    $lineNumber = 0
    foreach ($line in [System.IO.File]::ReadLines($file)) {
        $lineNumber++
        foreach ($term in $forbidden) {
            if ($line.IndexOf($term, [System.StringComparison]::OrdinalIgnoreCase) -ge 0) {
                $relative = $file.Substring($Root.Length).TrimStart('\', '/')
                $matches += "${relative}:${lineNumber}: forbidden literal '$term'"
            }
        }
    }
}

if ($matches.Count -gt 0) {
    $matches | ForEach-Object { Write-Output "FAIL $_" }
    $failed = $true
} else {
    Write-Output 'PASS branding literals'
}

if ($failed) {
    Write-Output 'Branding gate failed.'
    exit 1
}

Write-Output 'Branding gate passed.'
exit 0
