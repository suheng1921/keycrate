# SPDX-License-Identifier: Apache-2.0
# Copyright (c) 2026 suheng1921
#
# Fails when the version in version.txt no longer matches the OSGi / p2 / Maven
# metadata. Run it locally before a release and in CI on every push.
#
#   .\tools\verify-versions.ps1
# ---------------------------------------------------------------------------
[CmdletBinding()]
param(
    [string] $RepoRoot
)

$ErrorActionPreference = 'Stop'
if (-not $RepoRoot) { $RepoRoot = Split-Path -Parent $PSScriptRoot }
. (Join-Path $PSScriptRoot '_version.ps1')

$repo = $RepoRoot
$version = Get-KeyCrateVersion $repo
$failures = New-Object System.Collections.Generic.List[string]
$checks = 0

function Add-Failure([string] $message) {
    $script:failures.Add($message)
}

function Test-File([string] $relative) {
    $path = Join-Path $repo $relative
    if (-not (Test-Path -LiteralPath $path)) {
        Add-Failure "missing file: $relative"
        return $null
    }
    return $path
}

function Assert-Version([string] $relative, [string] $pattern, [string] $label) {
    $script:checks++
    $path = Test-File $relative
    if (-not $path) { return }
    $text = [System.IO.File]::ReadAllText($path)
    $match = [regex]::Match($text, $pattern)
    if (-not $match.Success) {
        Add-Failure "$relative`: $label not found (expected $version)"
        return
    }
    $actual = $match.Groups['v'].Value
    if ($actual -ne $version) {
        Add-Failure "$relative`: $label is '$actual', version.txt says '$version'"
    }
}

Write-Host "== version ==" -ForegroundColor Cyan
Write-Host "  version.txt : $version"

$bundleManifest = 'bundles\io.github.suheng1921.keycrate\META-INF\MANIFEST.MF'
$testsManifest = 'tests\io.github.suheng1921.keycrate.tests\META-INF\MANIFEST.MF'
$featureXml = 'features\io.github.suheng1921.keycrate.feature\feature.xml'
$categoryXml = 'releng\io.github.suheng1921.keycrate.site\category.xml'

Assert-Version $bundleManifest 'Bundle-Version:[ \t]*(?<v>\S+)' 'Bundle-Version'
Assert-Version $testsManifest 'Bundle-Version:[ \t]*(?<v>\S+)' 'Bundle-Version'
Assert-Version $featureXml '<feature\b[^>]*?\bversion="(?<v>[^"]*)"' 'feature version'
Assert-Version $categoryXml '<feature\b[\s\S]*?\bversion="(?<v>[^"]*)"' 'category feature version'

# category.xml also embeds the version in the feature jar location.
$script:checks++
$categoryPath = Test-File $categoryXml
if ($categoryPath) {
    $text = [System.IO.File]::ReadAllText($categoryPath)
    if ($text -notmatch "url=`"features/io\.github\.suheng1921\.keycrate\.feature_$([regex]::Escape($version))\.jar`"") {
        Add-Failure "category.xml: feature jar url does not point at _${version}.jar"
    }
}

# The test fragment must not constrain its host to a stale version range.
$script:checks++
$testsPath = Test-File $testsManifest
if ($testsPath) {
    $text = [System.IO.File]::ReadAllText($testsPath)
    if ($text -match 'Fragment-Host:\s*io\.github\.suheng1921\.keycrate;bundle-version=') {
        Add-Failure "tests manifest: Fragment-Host still pins a version range, which breaks after a major bump"
    }
}

# Eclipse 2026-06 ships the JUnit bundles as junit-jupiter-api / junit-jupiter-engine;
# requiring the old org.junit.jupiter.* symbolic names breaks p2 resolution.
$script:checks++
if ($testsPath) {
    $text = [System.IO.File]::ReadAllText($testsPath)
    if ($text -match 'org\.junit\.jupiter\.(api|engine)') {
        Add-Failure "tests manifest: requires the old org.junit.jupiter.* symbolic name; use junit-jupiter-api / junit-jupiter-engine"
    }
}

$poms = @(
    'pom.xml',
    'bundles\io.github.suheng1921.keycrate\pom.xml',
    'features\io.github.suheng1921.keycrate.feature\pom.xml',
    'tests\io.github.suheng1921.keycrate.tests\pom.xml',
    'releng\io.github.suheng1921.keycrate.site\pom.xml'
)
foreach ($pom in $poms) {
    $script:checks++
    $path = Test-File $pom
    if (-not $path) { continue }
    $text = [System.IO.File]::ReadAllText($path)
    $expected = "<version>$version</version>"
    if (-not $text.Contains($expected)) {
        Add-Failure "$pom`: expected $expected"
    }
    if ($text -match '<version>[^<]*-SNAPSHOT</version>') {
        Add-Failure "$pom`: carries a -SNAPSHOT version; Tycho requires the Maven version to match the OSGi version"
    }
}

# Build scripts must not carry a literal version.
foreach ($script in @('tools\build.ps1', 'tools\devdeploy.ps1', 'tools\publish-site.ps1', 'tools\test.ps1')) {
    $script:checks++
    $path = Test-File $script
    if (-not $path) { continue }
    $text = [System.IO.File]::ReadAllText($path)
    if ($text -match '(?m)^\s*\$[\w]*[Vv]ersion\s*=\s*[''"][^''"]+[''"]') {
        Add-Failure "$script`: carries a literal version; read it from version.txt instead"
    }
}

# Published artifacts are named from version.txt, so docs use a placeholder.
foreach ($doc in @('README.md', 'README.zh-CN.md', 'docs\install.md', 'docs\development.md', 'docs\online-install-plan.md')) {
    $script:checks++
    $path = Test-File $doc
    if (-not $path) { continue }
    $text = [System.IO.File]::ReadAllText($path)
    if ($text -match 'KeyCrate-\d') {
        Add-Failure "$doc`: contains a hard coded artifact name; use KeyCrate-<version>-... instead"
    }
}

# Release metadata must not keep the Tycho placeholder.
foreach ($meta in @($bundleManifest, $featureXml, $categoryXml)) {
    $script:checks++
    $path = Test-File $meta
    if (-not $path) { continue }
    if ([System.IO.File]::ReadAllText($path) -match '\.qualifier') {
        Add-Failure "$meta`: still contains a .qualifier placeholder"
    }
}

# .properties files must stay pure ASCII: the p2 publisher reads them as ISO-8859-1 and turns raw
# UTF-8 Chinese into mojibake in content.xml. tools\escape-properties.ps1 writes \uXXXX escapes.
foreach ($props in @(
        'bundles\io.github.suheng1921.keycrate\plugin.properties',
        'bundles\io.github.suheng1921.keycrate\plugin_zh.properties',
        'bundles\io.github.suheng1921.keycrate\messages.properties',
        'bundles\io.github.suheng1921.keycrate\messages_zh.properties')) {
    $script:checks++
    $path = Test-File $props
    if (-not $path) { continue }
    if ([System.IO.File]::ReadAllText($path) -match '[^\x00-\x7F]') {
        Add-Failure "$props`: contains raw non-ASCII; run tools\escape-properties.ps1 -Path <files>"
    }
}

Write-Host ''
if ($failures.Count -gt 0) {
    Write-Host "VERSION CHECK FAILED ($($failures.Count) of $checks checks)" -ForegroundColor Red
    foreach ($failure in $failures) { Write-Host "  - $failure" -ForegroundColor Red }
    exit 1
}

Write-Host "VERSION CHECK OK ($checks checks)" -ForegroundColor Green
