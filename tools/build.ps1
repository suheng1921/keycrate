# SPDX-License-Identifier: Apache-2.0
# Copyright (c) 2026 suheng1921
#
# Builds the KeyCrate bundle and feature with plain javac + jar so the project can
# be built on a machine without network access (no Maven Central, no Tycho).
#
# Parameters:
#   -JdkBin      directory that contains javac.exe/jar.exe (default: JAVA_HOME\bin or PATH)
#   -DBeaverHome DBeaver installation that provides the compile classpath
#   -Output      directory that receives the jars (default: <repo>\dist)
# ---------------------------------------------------------------------------
[CmdletBinding()]
param(
    [string] $JdkBin,
    [string] $DBeaverHome,
    [string] $Output
)

$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
if (-not $Output) { $Output = Join-Path $repo 'dist' }
. (Join-Path $PSScriptRoot '_dbeaver.ps1')
. (Join-Path $PSScriptRoot '_version.ps1')
$DBeaverHome = Resolve-DBeaverHome $DBeaverHome
$pluginVersion = Get-KeyCrateVersion $repo
Write-Host "== inputs ==" -ForegroundColor Cyan
Write-Host "  DBeaver : $DBeaverHome"
Write-Host "  version : $pluginVersion"

if (-not $JdkBin) {
    if ($env:JAVA_HOME) { $JdkBin = Join-Path $env:JAVA_HOME 'bin' } else { $JdkBin = $null }
}

$javac = Resolve-JavaTool -Tool 'javac' -JdkBin $JdkBin
$jar = Resolve-JavaTool -Tool 'jar' -JdkBin $JdkBin
$bundle = Join-Path $repo 'bundles\io.github.suheng1921.keycrate'
$feature = Join-Path $repo 'features\io.github.suheng1921.keycrate.feature'
$classes = Join-Path $repo 'build\classes'
$featureOut = Join-Path $repo 'build\feature'

Write-Host "== javac (release 25) ==" -ForegroundColor Cyan
if (Test-Path $classes) { Remove-Item $classes -Recurse -Force }
New-Item -ItemType Directory -Path $classes -Force | Out-Null
$sources = @(Get-ChildItem -Path (Join-Path $bundle 'src') -Recurse -Filter *.java | ForEach-Object { $_.FullName })
if ($sources.Count -eq 0) { throw 'No Java sources found.' }
$cp = (Join-Path $DBeaverHome 'plugins') + '\*'
& $javac -encoding UTF-8 --release 25 -nowarn -cp $cp -d $classes @sources
if ($LASTEXITCODE -ne 0) { throw "javac failed with exit code $LASTEXITCODE" }

Write-Host "== jar ==" -ForegroundColor Cyan
New-Item -ItemType Directory -Path $Output -Force | Out-Null
$pluginJar = Join-Path $Output "io.github.suheng1921.keycrate_$pluginVersion.jar"
if (Test-Path $pluginJar) { Remove-Item $pluginJar -Force }
# Stamp the literal version into the manifest so the p2 publisher does not keep the
# ".qualifier" placeholder that Tycho would normally replace at build time.
$stampedManifest = Join-Path $repo 'build\MANIFEST.MF'
$manifestText = Get-Content -Path (Join-Path $bundle 'META-INF\MANIFEST.MF') -Raw
$manifestText = $manifestText -replace 'Bundle-Version:\s*\d+\.\d+\.\d+\.qualifier', "Bundle-Version: $pluginVersion"
if ($manifestText -match '\.qualifier') { throw "MANIFEST.MF still contains a .qualifier version: $pluginVersion is not a release version." }
$utf8NoBom = New-Object System.Text.UTF8Encoding($false)
[System.IO.File]::WriteAllText($stampedManifest, $manifestText, $utf8NoBom)
& $jar --create --file $pluginJar --manifest $stampedManifest -C $classes .
if ($LASTEXITCODE -ne 0) { throw "jar failed with exit code $LASTEXITCODE" }
Push-Location $bundle
try {
    & $jar --update --file $pluginJar plugin.xml plugin.properties plugin_zh.properties messages.properties messages_zh.properties icons OSGI-INF
    if ($LASTEXITCODE -ne 0) { throw "jar update failed with exit code $LASTEXITCODE" }
} finally {
    Pop-Location
}

Write-Host "== feature ==" -ForegroundColor Cyan
if (Test-Path $featureOut) { Remove-Item $featureOut -Recurse -Force }
New-Item -ItemType Directory -Path $featureOut -Force | Out-Null
$featureText = (Get-Content -Path (Join-Path $feature 'feature.xml') -Raw) -replace 'version="\d+\.\d+\.\d+\.qualifier"', "version=`"$pluginVersion`""
if ($featureText -match '\.qualifier') { throw "feature.xml still contains a .qualifier version: $pluginVersion is not a release version." }
[System.IO.File]::WriteAllText((Join-Path $featureOut 'feature.xml'), $featureText, $utf8NoBom)
Copy-Item (Join-Path $feature 'feature.properties') $featureOut
if (Test-Path (Join-Path $feature 'keycrate.png')) { Copy-Item (Join-Path $feature 'keycrate.png') $featureOut }
$featureJar = Join-Path $Output "io.github.suheng1921.keycrate.feature_$pluginVersion.jar"
if (Test-Path $featureJar) { Remove-Item $featureJar -Force }
& $jar --create --file $featureJar -C $featureOut .
if ($LASTEXITCODE -ne 0) { throw "feature jar failed with exit code $LASTEXITCODE" }

Write-Host ''
Write-Host ('plugin : ' + $pluginJar + ' (' + (Get-Item $pluginJar).Length + ' bytes)')
Write-Host ('feature: ' + $featureJar + ' (' + (Get-Item $featureJar).Length + ' bytes)')
Write-Host 'BUILD OK' -ForegroundColor Green
