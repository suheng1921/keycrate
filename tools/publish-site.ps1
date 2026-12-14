# SPDX-License-Identifier: Apache-2.0
# Copyright (c) 2026 suheng1921
#
# Publishes dist\*.jar as a local p2 update site using the p2 publisher that ships
# with every Eclipse/DBeaver installation. No network access is required.
#
# The publisher runs against a throw-away configuration area inside build\, so the
# DBeaver installation itself is never modified.
#
# Usage:
#   .\tools\publish-site.ps1
#   .\tools\publish-site.ps1 -DBeaverHome 'C:\Program Files\DBeaver' -RepositoryDir .\releng\p2repo
# ---------------------------------------------------------------------------
[CmdletBinding()]
param(
    [string] $DBeaverHome,
    [string] $RepositoryDir,
    [string] $JdkBin,
    [string] $Version,
    [switch] $Zip
)

$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
. (Join-Path $PSScriptRoot '_dbeaver.ps1')
. (Join-Path $PSScriptRoot '_version.ps1')
$DBeaverHome = Resolve-DBeaverHome $DBeaverHome
if (-not $Version) { $Version = Get-KeyCrateVersion $repo }
if (-not $RepositoryDir) { $RepositoryDir = Join-Path $repo 'releng\p2repo' }
if (-not $JdkBin) {
    if ($env:JAVA_HOME) { $JdkBin = Join-Path $env:JAVA_HOME 'bin' } else { $JdkBin = $null }
}
$java = Resolve-JavaTool -Tool 'java' -JdkBin $JdkBin -DBeaverHome $DBeaverHome

# --- inputs ---------------------------------------------------------------
Write-Host "== inputs ==" -ForegroundColor Cyan
Write-Host "  DBeaver : $DBeaverHome"
Write-Host "  java    : $java"
Write-Host "  version : $Version"
$dbeaverConfiguration = Join-Path $DBeaverHome 'configuration'
if (-not (Test-Path -LiteralPath $dbeaverConfiguration)) {
    throw "No 'configuration' folder in '$DBeaverHome'. The p2 publisher needs a full DBeaver installation, not a partial copy."
}

$dist = Join-Path $repo 'dist'
$pluginJar = Get-ChildItem -Path $dist -Filter "io.github.suheng1921.keycrate_$Version.jar" -ErrorAction SilentlyContinue
$featureJar = Get-ChildItem -Path $dist -Filter "io.github.suheng1921.keycrate.feature_$Version.jar" -ErrorAction SilentlyContinue
if (-not $pluginJar -or -not $featureJar) {
    throw "Missing artifacts in $dist. Run tools\build.ps1 first."
}

$source = Join-Path $repo 'build\site-source'
if (Test-Path $source) { Remove-Item $source -Recurse -Force }
New-Item -ItemType Directory -Path (Join-Path $source 'plugins') -Force | Out-Null
New-Item -ItemType Directory -Path (Join-Path $source 'features') -Force | Out-Null
Copy-Item $pluginJar.FullName (Join-Path $source 'plugins')
Copy-Item $featureJar.FullName (Join-Path $source 'features')

if (Test-Path $RepositoryDir) { Remove-Item $RepositoryDir -Recurse -Force }
New-Item -ItemType Directory -Path $RepositoryDir -Force | Out-Null

# The publisher is an Equinox application: it needs a configuration area. Use a copy
# of the DBeaver configuration so nothing is written into the installation itself.
$config = Join-Path $repo 'build\publisher-config'
if (Test-Path $config) { Remove-Item $config -Recurse -Force }
Copy-Item (Join-Path $DBeaverHome 'configuration') $config -Recurse
$workspace = Join-Path $repo 'build\publisher-ws'
if (Test-Path $workspace) { Remove-Item $workspace -Recurse -Force }

$launcher = Get-ChildItem -Path (Join-Path $DBeaverHome 'plugins') -Filter 'org.eclipse.equinox.launcher_*.jar' |
    Sort-Object Name -Descending | Select-Object -First 1
if (-not $launcher) { throw "Equinox launcher not found in $DBeaverHome\plugins" }

# p2 wants a URI for the repositories and for the category definition, and a plain
# filesystem path for -source.
$repoUri = 'file:/' + ($RepositoryDir -replace '\\', '/')
$categoryPath = 'file:/' + (((Join-Path $repo 'releng\io.github.suheng1921.keycrate.site\category.xml')) -replace '\\', '/')

# --- 1. publish bundles + features ----------------------------------------
Write-Host "== FeaturesAndBundlesPublisher ==" -ForegroundColor Cyan
& $java -jar $launcher.FullName -nosplash -configuration $config -data $workspace `
    -application org.eclipse.equinox.p2.publisher.FeaturesAndBundlesPublisher `
    -metadataRepository $repoUri `
    -artifactRepository $repoUri `
    -source $source `
    -compress `
    -publishArtifacts
if ($LASTEXITCODE -ne 0) { throw "FeaturesAndBundlesPublisher failed with exit code $LASTEXITCODE" }

# --- 2. attach the category definition ------------------------------------
Write-Host "== CategoryPublisher ==" -ForegroundColor Cyan
& $java -jar $launcher.FullName -nosplash -configuration $config -data $workspace `
    -application org.eclipse.equinox.p2.publisher.CategoryPublisher `
    -metadataRepository $repoUri `
    -categoryDefinition $categoryPath `
    -compress
if ($LASTEXITCODE -ne 0) { throw "CategoryPublisher failed with exit code $LASTEXITCODE" }

# --- 3. repair the generated metadata -------------------------------------
# The bundled p2 publisher writes the build machine's path into the repository name and uses the
# category.xml URI as the category unit id (and derives a random qualifier from it). Neither
# `CategoryPublisher -id` nor `FeaturesAndBundlesPublisher -name` overrides that, so the XML is
# patched afterwards: a published site must not leak local paths.
Add-Type -AssemblyName System.IO.Compression.FileSystem | Out-Null

function Read-RepositoryXml {
    param([string] $JarPath, [string] $EntryName)
    $zip = [System.IO.Compression.ZipFile]::OpenRead($JarPath)
    try {
        $entry = $zip.Entries | Where-Object { $_.FullName -eq $EntryName }
        if (-not $entry) { throw "$EntryName not found in $JarPath" }
        $reader = New-Object System.IO.StreamReader($entry.Open(), (New-Object System.Text.UTF8Encoding($false)))
        try { return $reader.ReadToEnd() } finally { $reader.Close() }
    }
    finally { $zip.Dispose() }
}

function Write-RepositoryXml {
    param([string] $JarPath, [string] $EntryName, [string] $Text)
    $temp = "$JarPath.tmp"
    if (Test-Path $temp) { Remove-Item $temp -Force }
    $zip = [System.IO.Compression.ZipFile]::Open($temp, [System.IO.Compression.ZipArchiveMode]::Create)
    try {
        $entry = $zip.CreateEntry($EntryName, [System.IO.Compression.CompressionLevel]::Optimal)
        $stream = $entry.Open()
        try {
            $bytes = (New-Object System.Text.UTF8Encoding($false)).GetBytes($Text)
            $stream.Write($bytes, 0, $bytes.Length)
        }
        finally { $stream.Close() }
    }
    finally { $zip.Dispose() }
    Move-Item $temp $JarPath -Force
}

Write-Host "== repair metadata ==" -ForegroundColor Cyan
$categoryId = 'io.github.suheng1921.keycrate.category'
$contentJar = Join-Path $RepositoryDir 'content.jar'
$content = Read-RepositoryXml $contentJar 'content.xml'
$content = $content -replace "(<repository name=')[^']*(' type='org\.eclipse\.equinox\.internal\.p2\.metadata\.repository)", '${1}KeyCrate${2}'
$content = $content -replace 'file:[^'']*category\.xml\.keycrate', $categoryId
$content = $content -replace "(id='$([regex]::Escape($categoryId))' version=')[^']+'", ('${1}' + $Version + "'")
$content = $content -replace "(name='$([regex]::Escape($categoryId))' version=')[^']+'", ('${1}' + $Version + "'")
Write-RepositoryXml $contentJar 'content.xml' $content

$artifactsJar = Join-Path $RepositoryDir 'artifacts.jar'
$artifacts = Read-RepositoryXml $artifactsJar 'artifacts.xml'
$artifacts = $artifacts -replace "(<repository name=')[^']*(' type='org\.eclipse\.equinox\.p2\.artifact\.repository\.simpleRepository)", '${1}KeyCrate${2}'
Write-RepositoryXml $artifactsJar 'artifacts.xml' $artifacts

Write-Host "  repository name : KeyCrate"
Write-Host "  category unit   : $categoryId ($Version)"

# --- 4. sanity check ------------------------------------------------------
Write-Host "== verify ==" -ForegroundColor Cyan
foreach ($name in @('content.jar', 'artifacts.jar')) {
    $file = Join-Path $RepositoryDir $name
    if (-not (Test-Path $file)) { throw "Missing $name in $RepositoryDir" }
    Write-Host ("  {0,-14} {1,10} bytes" -f $name, (Get-Item $file).Length)
}

foreach ($pair in @(@($contentJar, 'content.xml'), @($artifactsJar, 'artifacts.xml'))) {
    $xml = Read-RepositoryXml $pair[0] $pair[1]
    foreach ($needle in @('file:/', 'file:\', 'category.xml.keycrate')) {
        if ($xml.Contains($needle)) { throw "$($pair[1]) still contains '$needle' - metadata repair failed" }
    }
    # A Windows drive path must not be confused with the "s://" inside https://.
    if ($xml -match '(?<![A-Za-z])[A-Za-z]:[\\/]') { throw "$($pair[1]) still contains an absolute drive path - metadata repair failed" }
}
Write-Host '  no absolute paths in the metadata'

# --- 5. optional distribution archive -------------------------------------
$archive = $null
if ($Zip) {
    Write-Host "== archive ==" -ForegroundColor Cyan
    $distDir = Join-Path $repo 'dist'
    New-Item -ItemType Directory -Force -Path $distDir | Out-Null
    $archive = Join-Path $distDir "KeyCrate-$Version-p2repo.zip"
    if (Test-Path $archive) { Remove-Item $archive -Force }
    # The archive root must hold content.jar/artifacts.jar: p2 only looks there
    # when the zip is added with "Add > Archive...".
    Compress-Archive -Path (Join-Path $RepositoryDir '*') -DestinationPath $archive -Force
    Write-Host ("  {0} ({1:N0} bytes)" -f $archive, (Get-Item $archive).Length)
}

Write-Host ''
Write-Host "Update site ready: $RepositoryDir" -ForegroundColor Green
Write-Host '  Install from a running DBeaver:'
Write-Host '    Help > Install New Software... > Add > Local... > select that folder'
if ($archive) {
    Write-Host '    Help > Install New Software... > Add > Archive... > select:'
    Write-Host "      $archive"
}
Write-Host '  Then check "KeyCrate" > Next > accept the unsigned-content prompt > restart.'
