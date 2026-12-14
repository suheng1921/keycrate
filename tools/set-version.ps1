# SPDX-License-Identifier: Apache-2.0
# Copyright (c) 2026 suheng1921
#
# Rewrites every place that carries the KeyCrate version number from a single
# value, then writes version.txt. Idempotent: running it twice with the same
# value changes nothing.
#
#   .\tools\set-version.ps1 -Version 2026.12.0 -DryRun
#   .\tools\set-version.ps1 -Version 2026.12.0
# ---------------------------------------------------------------------------
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)][string] $Version,
    [string] $RepoRoot,
    [switch] $DryRun
)

$ErrorActionPreference = 'Stop'
if (-not $RepoRoot) { $RepoRoot = Split-Path -Parent $PSScriptRoot }
$repo = $RepoRoot

if ($Version -notmatch '^\d{4}\.\d{2}\.\d+$') {
    throw "Version must be YYYY.MM.PATCH (no qualifier), found '$Version'."
}
if ([int] ($Version.Split('.')[1]) -lt 1 -or [int] ($Version.Split('.')[1]) -gt 12) {
    throw "Version month must be 01..12, found '$Version'."
}

$utf8NoBom = New-Object System.Text.UTF8Encoding($false)
$today = (Get-Date).ToString('yyyy-MM-dd')
$changed = 0

function Update-File {
    param(
        [string] $Relative,
        [string] $Pattern,
        [string] $Replacement,
        [string] $Label,
        [switch] $Optional
    )

    $path = Join-Path $repo $Relative
    if (-not (Test-Path -LiteralPath $path)) { throw "missing file: $Relative" }
    $text = [System.IO.File]::ReadAllText($path)
    $hits = [regex]::Matches($text, $Pattern).Count
    if ($hits -eq 0) {
        if ($Optional) { return }
        throw "$Relative`: $Label pattern did not match"
    }
    $updated = [regex]::Replace($text, $Pattern, $Replacement)
    if ($updated -eq $text) { return }

    $script:changed++
    Write-Host ("  {0}: {1} -> {2} ({3} site(s))" -f $Relative, $Label, $Version, $hits)
    if (-not $DryRun) { [System.IO.File]::WriteAllText($path, $updated, $utf8NoBom) }
}

Write-Host "== set version $Version ==" -ForegroundColor Cyan
if ($DryRun) { Write-Host '  (dry run, nothing is written)' -ForegroundColor Yellow }

Update-File 'bundles\io.github.suheng1921.keycrate\META-INF\MANIFEST.MF' `
    '(?m)^Bundle-Version:[ \t]*\S+' "Bundle-Version: $Version" 'Bundle-Version'
Update-File 'tests\io.github.suheng1921.keycrate.tests\META-INF\MANIFEST.MF' `
    '(?m)^Bundle-Version:[ \t]*\S+' "Bundle-Version: $Version" 'Bundle-Version'
Update-File 'features\io.github.suheng1921.keycrate.feature\feature.xml' `
    '(<feature\b[^>]*?\bversion=")[^"]*(")' "`${1}$Version`${2}" 'feature version'
Update-File 'releng\io.github.suheng1921.keycrate.site\category.xml' `
    '(url="features/io\.github\.suheng1921\.keycrate\.feature_)[^"]*?(\.jar")' "`${1}$Version`${2}" 'feature jar url'
Update-File 'releng\io.github.suheng1921.keycrate.site\category.xml' `
    '(<feature\b[^>]*?\bversion=")[^"]*(")' "`${1}$Version`${2}" 'category version'

# Tycho requires a module's Maven version to equal its OSGi version, so the poms carry
# the plain three segment version as well (no -SNAPSHOT suffix).
Update-File 'pom.xml' '(<artifactId>keycrate-parent</artifactId>\s*<version>)[^<]*(</version>)' "`${1}$Version`${2}" 'project version'
foreach ($pom in @(
        'bundles\io.github.suheng1921.keycrate\pom.xml',
        'features\io.github.suheng1921.keycrate.feature\pom.xml',
        'tests\io.github.suheng1921.keycrate.tests\pom.xml',
        'releng\io.github.suheng1921.keycrate.site\pom.xml')) {
    Update-File $pom '(<parent>[\s\S]*?<version>)[^<]*(</version>)' "`${1}$Version`${2}" 'parent version'
}

# CHANGELOG: rename the newest dated section and refresh the link block.
$changelog = Join-Path $repo 'CHANGELOG.md'
$text = [System.IO.File]::ReadAllText($changelog)
$heading = [regex]::Match($text, '(?m)^## \[(?<v>\d+\.\d+\.\d+|\d{4}\.\d{2}\.\d+)\] - (?<d>\d{4}-\d{2}-\d{2})$')
if (-not $heading.Success) { throw 'CHANGELOG.md: no dated release heading found' }
if ($heading.Groups['v'].Value -ne $Version) {
    $text = $text.Remove($heading.Index, $heading.Length).Insert($heading.Index, "## [$Version] - $today")
    $script:changed++
    Write-Host ("  CHANGELOG.md: heading '{0}' -> '{1}'" -f $heading.Groups['v'].Value, $Version)
}

$text = [regex]::Replace($text, '(?m)^\[Unreleased\]: .*$',
    "[Unreleased]: https://github.com/suheng1921/keycrate/compare/v$Version...HEAD")
if ($text -notmatch "(?m)^\[$([regex]::Escape($Version))\]: ") {
    $link = "[Unreleased]: https://github.com/suheng1921/keycrate/compare/v$Version...HEAD"
    $text = $text.Replace($link,
        "$link`r`n[$Version]: https://github.com/suheng1921/keycrate/releases/tag/v$Version")
    $script:changed++
    Write-Host "  CHANGELOG.md: link for $Version added"
}
if ($text -ne [System.IO.File]::ReadAllText($changelog)) {
    if (-not $DryRun) { [System.IO.File]::WriteAllText($changelog, $text, $utf8NoBom) }
}

$versionFile = Join-Path $repo 'version.txt'
$current = if (Test-Path -LiteralPath $versionFile) { ([System.IO.File]::ReadAllText($versionFile)).Trim() } else { '' }
if ($current -ne $Version) {
    $script:changed++
    Write-Host "  version.txt: '$current' -> '$Version'"
    if (-not $DryRun) { [System.IO.File]::WriteAllText($versionFile, "$Version`n", $utf8NoBom) }
}

Write-Host ''
if ($changed -eq 0) {
    Write-Host "SET VERSION OK - already at $Version, nothing to do" -ForegroundColor Green
} elseif ($DryRun) {
    Write-Host "SET VERSION DRY RUN - $changed file(s) would change" -ForegroundColor Yellow
} else {
    Write-Host "SET VERSION OK - $changed file(s) updated to $Version" -ForegroundColor Green
    Write-Host 'Next: tools\verify-versions.ps1, then build / test / publish-site.' -ForegroundColor Cyan
}
